package com.durako.comandas.caja;

import com.durako.comandas.reporte.ReporteService;
import com.durako.comandas.reporte.ResumenDia;
import com.durako.comandas.usuario.Usuario;
import com.durako.comandas.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Apertura (fondo inicial), gastos y cierre de la caja de cada día.
 * El cierre compara lo que debería haber en el cajón con lo que se contó.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CierreCajaService {

    private static final BigDecimal MAXIMO = new BigDecimal("99999.99");

    private final GastoRepository gastoRepository;
    private final CierreCajaRepository cierreRepository;
    private final UsuarioRepository usuarioRepository;
    private final ReporteService reporteService;
    private final JdbcTemplate jdbc;
    private final AperturaCajaRepository aperturaRepository;

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public ResumenCierre resumen(LocalDate fecha) {
        ResumenDia v = reporteService.resumenDelDia(fecha);
        LocalDateTime desde = fecha.atStartOfDay();
        LocalDateTime hasta = fecha.plusDays(1).atStartOfDay();
        Map<String, BigDecimal> netos = new HashMap<>();
        jdbc.query("select metodo, sum(monto) monto from pago where creado_en >= ? and creado_en < ? group by metodo",
            rs -> { netos.merge(rs.getString("metodo"), rs.getBigDecimal("monto"), BigDecimal::add); }, desde, hasta);
        jdbc.query("select metodo, sum(monto) monto from devolucion where confirmado_en >= ? and confirmado_en < ? group by metodo",
            rs -> { netos.merge(rs.getString("metodo"), rs.getBigDecimal("monto").negate(), BigDecimal::add); }, desde, hasta);
        List<Gasto> gastos = gastoRepository.findDelDia(fecha);
        BigDecimal totalGastos = gastos.stream().map(Gasto::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
        ResumenCierre r = new ResumenCierre(
                fecha,
                fecha.equals(LocalDate.now()),
                v.getPedidos(),
                v.getTotal(),
                netos.getOrDefault("EFECTIVO", BigDecimal.ZERO),
                netos.getOrDefault("YAPE", BigDecimal.ZERO),
                netos.getOrDefault("PLIN", BigDecimal.ZERO),
                netos.getOrDefault("TARJETA", BigDecimal.ZERO),
                gastos,
                totalGastos,
                jdbc.queryForObject("select coalesce(sum(monto), 0) from devolucion where creado_en < ? and (confirmado_en is null or confirmado_en >= ?)",
                    BigDecimal.class, hasta, hasta),
                cierreRepository.findDelDia(fecha).orElse(null));
        r.setApertura(aperturaRepository.findDelDia(fecha).orElse(null));
        r.setRendicion(rendicion(desde, hasta, gastos));
        r.setCobrosAnteriores(valor(jdbc.queryForObject(
            "select coalesce(sum(pg.monto), 0) from pago pg join pedido p on p.id = pg.pedido_id where pg.creado_en >= ? and pg.creado_en < ? and p.fecha < ?",
            BigDecimal.class, desde, hasta, fecha)));
        r.setDescuentos(valor(jdbc.queryForObject(
            "select coalesce(sum(descuento), 0) from pedido where fecha = ? and estado <> 'ANULADO'", BigDecimal.class, fecha)));
        Long anuladas = jdbc.queryForObject("select count(*) from pedido where fecha = ? and estado = 'ANULADO'", Long.class, fecha);
        r.setAnulaciones(anuladas == null ? 0 : anuladas);
        return r;
    }

    /** Cobros y devoluciones de cada persona en el día, más los gastos que registró. */
    private List<Rendicion> rendicion(LocalDateTime desde, LocalDateTime hasta, List<Gasto> gastos) {
        Map<String, String> nombres = new LinkedHashMap<>();
        Map<String, Map<String, BigDecimal>> montos = new HashMap<>();
        Map<String, Long> cobros = new HashMap<>();
        jdbc.query("""
                select coalesce(u.username, '?') username, coalesce(u.nombre, 'Sin registrar') nombre, pg.metodo,
                       sum(pg.monto) monto, count(*) cobros
                from pago pg left join usuario u on u.id = pg.usuario_id
                where pg.creado_en >= ? and pg.creado_en < ?
                group by u.username, u.nombre, pg.metodo""", rs -> {
            String u = rs.getString("username");
            nombres.putIfAbsent(u, rs.getString("nombre"));
            montos.computeIfAbsent(u, k -> new HashMap<>()).merge(rs.getString("metodo"), rs.getBigDecimal("monto"), BigDecimal::add);
            cobros.merge(u, rs.getLong("cobros"), Long::sum);
        }, desde, hasta);
        jdbc.query("""
                select coalesce(d.usuario, '?') username, coalesce(u.nombre, d.usuario, 'Sin registrar') nombre, d.metodo, sum(d.monto) monto
                from devolucion d left join usuario u on u.username = d.usuario
                where d.confirmado_en >= ? and d.confirmado_en < ?
                group by d.usuario, u.nombre, d.metodo""", rs -> {
            String u = rs.getString("username");
            nombres.putIfAbsent(u, rs.getString("nombre"));
            montos.computeIfAbsent(u, k -> new HashMap<>()).merge(rs.getString("metodo"), rs.getBigDecimal("monto").negate(), BigDecimal::add);
        }, desde, hasta);
        Map<String, BigDecimal> gastosPor = new HashMap<>();
        for (Gasto g : gastos) {
            String u = g.getUsuario().getUsername();
            nombres.putIfAbsent(u, g.getUsuario().getNombre());
            gastosPor.merge(u, g.getMonto(), BigDecimal::add);
        }
        List<Rendicion> lista = new ArrayList<>();
        nombres.forEach((u, nombre) -> {
            Map<String, BigDecimal> m = montos.getOrDefault(u, Map.of());
            lista.add(new Rendicion(u, nombre, cobros.getOrDefault(u, 0L),
                    m.getOrDefault("EFECTIVO", BigDecimal.ZERO), m.getOrDefault("YAPE", BigDecimal.ZERO),
                    m.getOrDefault("PLIN", BigDecimal.ZERO), m.getOrDefault("TARJETA", BigDecimal.ZERO),
                    gastosPor.getOrDefault(u, BigDecimal.ZERO)));
        });
        lista.sort(Comparator.comparing(Rendicion::getTotal).reversed());
        return lista;
    }

    /** El comprobante consulta el cierre guardado, sin recalcular movimientos actuales. */
    @Transactional(readOnly = true)
    public CierreCaja cierreGuardado(LocalDate fecha) {
        return cierreRepository.findDelDia(fecha)
            .orElseThrow(() -> new IllegalArgumentException("Guarda primero el cierre de caja de ese día para obtener su comprobante."));
    }

    /** Cierres de los últimos días, del más reciente al más antiguo. */
    @Transactional(readOnly = true)
    public List<CierreCaja> ultimosCierres(int dias) {
        LocalDate hoy = LocalDate.now();
        return cierreRepository.findEntre(hoy.minusDays(dias), hoy);
    }

    // ---------- Apertura ----------

    /** Registra (o corrige) con cuánto sencillo empezó la caja hoy. */
    public AperturaCaja abrir(BigDecimal fondo, String username) {
        LocalDate hoy = LocalDate.now();
        BigDecimal f = validarMonto(fondo, "El fondo inicial", true);
        if (cierreRepository.findDelDia(hoy).isPresent()) {
            throw new IllegalArgumentException("La caja de hoy ya se cerró. Para corregir el fondo, vuelve a guardar el cierre después.");
        }
        AperturaCaja a = aperturaRepository.findById(hoy).orElseGet(AperturaCaja::new);
        a.setFecha(hoy);
        a.setFondo(f);
        a.setUsuario(usuario(username));
        a.setCreadoEn(LocalDateTime.now());
        return aperturaRepository.save(a);
    }

    // ---------- Gastos ----------

    public void agregarGasto(String descripcion, BigDecimal monto, String username) {
        String desc = descripcion == null ? "" : descripcion.trim();
        if (desc.isEmpty() || desc.length() > 120) {
            throw new IllegalArgumentException("Escribe en qué se gastó (máximo 120 letras).");
        }
        Gasto g = new Gasto();
        g.setFecha(LocalDate.now());
        g.setDescripcion(desc);
        g.setMonto(validarMonto(monto, "El monto del gasto", false));
        g.setUsuario(usuario(username));
        gastoRepository.save(g);
    }

    /** Solo se pueden quitar gastos de hoy. */
    public void eliminarGasto(Integer id) {
        Gasto g = gastoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El gasto no existe."));
        if (!g.getFecha().equals(LocalDate.now())) {
            throw new IllegalArgumentException("Solo se pueden quitar gastos de hoy.");
        }
        gastoRepository.delete(g);
    }

    // ---------- Cierre ----------

    public CierreCaja cerrar(String observacion, String username) {
        return cerrar(observacion, null, username);
    }

    /**
     * Cierra la caja de hoy. contado = el efectivo que hay en el cajón (opcional pero recomendado):
     * con él se calcula si sobra o falta. Si ya estaba cerrada, se vuelve a cerrar con los datos nuevos.
     */
    public CierreCaja cerrar(String observacion, BigDecimal contado, String username) {
        LocalDate hoy = LocalDate.now();
        ResumenCierre r = resumen(hoy);

        CierreCaja c = cierreRepository.findDelDia(hoy).orElseGet(CierreCaja::new);
        c.setFecha(hoy);
        c.setFondoInicial(r.getFondo().setScale(2, RoundingMode.HALF_UP));
        c.setVentasEfectivo(r.getVentasEfectivo());
        c.setVentasDigitales(r.getVentasDigitales());
        c.setPedidosCobrados(r.getPedidos());
        c.setTotalVendido(r.getTotalVendido());
        c.setVentasYape(r.getVentasYape());
        c.setVentasPlin(r.getVentasPlin());
        c.setVentasTarjeta(r.getVentasTarjeta());
        c.setDevolucionesPendientes(r.getDevolucionesPendientes());
        c.setCobrosAnteriores(r.getCobrosAnteriores());
        c.setDescuentos(r.getDescuentos());
        c.setAnulaciones(r.getAnulaciones());
        c.setGastos(r.getTotalGastos());
        c.setEsperado(r.getEfectivoEsperado());
        if (contado == null) {
            c.setContado(null);
            c.setDiferencia(null);
        } else {
            BigDecimal cont = validarMonto(contado, "El efectivo contado", true);
            c.setContado(cont);
            c.setDiferencia(cont.subtract(c.getEsperado()).setScale(2, RoundingMode.HALF_UP));
        }
        String obs = observacion == null ? "" : observacion.trim();
        if (c.getDiferencia() != null && c.getDiferencia().signum() != 0 && obs.length() < 3) {
            throw new IllegalArgumentException((c.getDiferencia().signum() < 0 ? "Falta" : "Sobra") + " S/ "
                    + c.getDiferencia().abs().toPlainString() + ". Escribe en la observación qué pasó antes de cerrar.");
        }
        c.setObservacion(obs.isEmpty() ? null : (obs.length() > 255 ? obs.substring(0, 255) : obs));
        c.setUsuario(usuario(username));
        c.setCerradoEn(LocalDateTime.now());
        return cierreRepository.save(c);
    }

    // ---------- Auxiliares ----------

    private static BigDecimal valor(BigDecimal b) {
        return b == null ? BigDecimal.ZERO : b;
    }

    private Usuario usuario(String username) {
        return usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));
    }

    private BigDecimal validarMonto(BigDecimal monto, String que, boolean permiteCero) {
        if (monto == null) {
            throw new IllegalArgumentException(que + " es obligatorio.");
        }
        boolean invalido = permiteCero ? monto.signum() < 0 : monto.signum() <= 0;
        if (invalido || monto.compareTo(MAXIMO) > 0) {
            throw new IllegalArgumentException(que + (permiteCero ? " no puede ser negativo." : " debe ser mayor a cero."));
        }
        return monto.setScale(2, RoundingMode.HALF_UP);
    }
}
