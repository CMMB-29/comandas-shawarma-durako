package com.durako.comandas.reporte;

import com.durako.comandas.ajustes.AjustesService;
import com.durako.comandas.caja.Gasto;
import com.durako.comandas.caja.GastoRepository;
import com.durako.comandas.carta.TipoProducto;
import com.durako.comandas.pago.MetodoPago;
import com.durako.comandas.pago.PagoRepository;
import com.durako.comandas.pedido.EstadoPedido;
import com.durako.comandas.pedido.Pedido;
import com.durako.comandas.pedido.PedidoDetalle;
import com.durako.comandas.pedido.PedidoDetalleRepository;
import com.durako.comandas.pedido.PedidoRepository;
import com.durako.comandas.pedido.TipoPedido;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReporteService {

    /** Rango máximo de un reporte (un año). */
    public static final int MAXIMO_DIAS = 366;
    private static final Locale PERU = Locale.forLanguageTag("es-PE");

    private final PedidoRepository pedidoRepository;
    private final PedidoDetalleRepository detalleRepository;
    private final PagoRepository pagoRepository;
    private final GastoRepository gastoRepository;
    private final JdbcTemplate jdbc;
    private final AjustesService ajustes;

    public ResumenDia resumenDelDia(LocalDate fecha) {
        return resumen(fecha, fecha);
    }

    public List<ProductoVendido> masVendidos(LocalDate fecha, int maximo) {
        return vendidos(fecha, fecha).stream()
                .filter(p -> p.getTipo() == TipoProducto.SHAWARMA)
                .limit(maximo)
                .toList();
    }

    /** Hoy, Ayer, Esta semana, Semana pasada, Este mes, Mes pasado. */
    public List<RangoRapido> rangosRapidos() {
        LocalDate hoy = LocalDate.now();
        LocalDate lunes = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate primeroMes = hoy.withDayOfMonth(1);
        LocalDate primeroMesPasado = primeroMes.minusMonths(1);
        return List.of(
                new RangoRapido("Hoy", hoy, hoy),
                new RangoRapido("Ayer", hoy.minusDays(1), hoy.minusDays(1)),
                new RangoRapido("Esta semana", lunes, hoy),
                new RangoRapido("Semana pasada", lunes.minusWeeks(1), lunes.minusDays(1)),
                new RangoRapido("Este mes", primeroMes, hoy),
                new RangoRapido("Mes pasado", primeroMesPasado, primeroMes.minusDays(1)));
    }

    public ReporteRango reporte(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null) {
            throw new IllegalArgumentException("Elige desde qué día y hasta qué día.");
        }
        if (hasta.isBefore(desde)) {
            LocalDate t = desde;
            desde = hasta;
            hasta = t;
        }
        if (ChronoUnit.DAYS.between(desde, hasta) + 1 > MAXIMO_DIAS) {
            throw new IllegalArgumentException("El rango puede ser de hasta " + MAXIMO_DIAS + " días.");
        }

        // Un acumulado por cada día del rango (también los días sin ventas)
        TreeMap<LocalDate, long[]> pedidosDia = new TreeMap<>();
        TreeMap<LocalDate, BigDecimal[]> montosDia = new TreeMap<>();   // [total, efectivo, digital, gastos]
        for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1)) {
            pedidosDia.put(d, new long[]{0});
            montosDia.put(d, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
        }

        List<Pedido> vendidos = pedidoRepository.findVendidos(desde, hasta, EstadoPedido.ANULADO);
        Map<TipoPedido, long[]> cuentaTipo = new EnumMap<>(TipoPedido.class);
        Map<TipoPedido, BigDecimal> totalTipo = new EnumMap<>(TipoPedido.class);
        for (Pedido p : vendidos) {
            pedidosDia.get(p.getFecha())[0]++;
            BigDecimal[] m = montosDia.get(p.getFecha());
            m[0] = m[0].add(p.getTotal());
            cuentaTipo.computeIfAbsent(p.getTipo(), k -> new long[]{0})[0]++;
            totalTipo.merge(p.getTipo(), p.getTotal(), BigDecimal::add);
            // deja cargadas las líneas para el Excel y quién lo tomó
            for (PedidoDetalle d : p.getDetalles()) d.getExtras().size();
            p.getUsuario().getNombre();
        }
        for (Object[] fila : pagoRepository.porFechaYMetodo(desde, hasta, EstadoPedido.ANULADO)) {
            BigDecimal[] m = montosDia.get((LocalDate) fila[0]);
            if (m == null) continue;
            BigDecimal monto = (BigDecimal) fila[2];
            if (fila[1] == MetodoPago.EFECTIVO) m[1] = m[1].add(monto);
            else m[2] = m[2].add(monto);
        }
        List<Gasto> gastos = gastoRepository.findEntre(desde, hasta);
        BigDecimal totalGastos = BigDecimal.ZERO;
        for (Gasto g : gastos) {
            BigDecimal[] m = montosDia.get(g.getFecha());
            if (m != null) m[3] = m[3].add(g.getMonto());
            totalGastos = totalGastos.add(g.getMonto());
        }

        List<VentaDia> porDia = new ArrayList<>();
        pedidosDia.forEach((fecha, n) -> {
            BigDecimal[] m = montosDia.get(fecha);
            porDia.add(new VentaDia(fecha, nombreDia(fecha.getDayOfWeek()), n[0], m[0], m[1], m[2], m[3]));
        });
        List<VentaPorTipo> porTipo = new ArrayList<>();
        for (TipoPedido t : TipoPedido.values()) {
            long n = cuentaTipo.containsKey(t) ? cuentaTipo.get(t)[0] : 0;
            porTipo.add(new VentaPorTipo(t, n, totalTipo.getOrDefault(t, BigDecimal.ZERO)));
        }

        return new ReporteRango(desde, hasta, resumen(desde, hasta), porDia, porTipo,
                vendidos(desde, hasta), extras(desde, hasta), gastos, totalGastos, vendidos,
                indicadores(desde, hasta, vendidos));
    }

    /** Horas pico, ventas por persona, tiempos de cocina y control de anulaciones/descuentos/devoluciones. */
    public Indicadores indicadores(LocalDate desde, LocalDate hasta) {
        return indicadores(desde, hasta, pedidoRepository.findVendidos(desde, hasta, EstadoPedido.ANULADO));
    }

    private Indicadores indicadores(LocalDate desde, LocalDate hasta, List<Pedido> vendidos) {
        // Por hora (solo de la primera a la última hora con ventas)
        long[] pedidosHora = new long[24];
        BigDecimal[] totalHora = new BigDecimal[24];
        java.util.Arrays.fill(totalHora, BigDecimal.ZERO);
        Map<String, Object[]> porUsuario = new LinkedHashMap<>();
        int minDemora = ajustes.getMinutosDemora();
        long medidos = 0, sumaMinutos = 0, maximo = 0, demorados = 0;
        for (Pedido p : vendidos) {
            int h = p.getCreadoEn().getHour();
            pedidosHora[h]++;
            totalHora[h] = totalHora[h].add(p.getTotal());
            String nombre = p.getUsuario().getNombre();
            Object[] u = porUsuario.computeIfAbsent(nombre, k -> new Object[]{0L, BigDecimal.ZERO});
            u[0] = (Long) u[0] + 1;
            u[1] = ((BigDecimal) u[1]).add(p.getTotal());
            if (p.getListoEn() != null && p.getCantidadShawarmas() > 0) {
                long min = Math.max(0, Duration.between(p.getCreadoEn(), p.getListoEn()).toMinutes());
                medidos++;
                sumaMinutos += min;
                maximo = Math.max(maximo, min);
                if (min >= minDemora) demorados++;
            }
        }
        int primera = 0, ultima = -1;
        for (int h = 0; h < 24; h++) if (pedidosHora[h] > 0) { if (ultima < 0) primera = h; ultima = h; }
        List<Indicadores.VentaHora> horas = new ArrayList<>();
        for (int h = primera; h <= ultima; h++) horas.add(new Indicadores.VentaHora(h, pedidosHora[h], totalHora[h]));
        List<Indicadores.VentaUsuario> usuarios = new ArrayList<>();
        porUsuario.forEach((n, v) -> usuarios.add(new Indicadores.VentaUsuario(n, (Long) v[0], (BigDecimal) v[1])));
        usuarios.sort((a, b) -> b.getTotal().compareTo(a.getTotal()));
        Indicadores.Cocina cocina = new Indicadores.Cocina(medidos, medidos == 0 ? 0 : Math.round((double) sumaMinutos / medidos),
                maximo, demorados, minDemora);
        return new Indicadores(horas, usuarios, cocina, TiempoProducto.calcular(vendidos, minDemora), anulaciones(desde, hasta), descuentos(desde, hasta), devoluciones(desde, hasta));
    }

    private List<Indicadores.Anulacion> anulaciones(LocalDate desde, LocalDate hasta) {
        return jdbc.query("""
                select p.id, p.fecha, p.numero, p.total, p.motivo_anulado, coalesce(p.anulado_por, '') anulado_por,
                       p.autorizado_por, p.anulado_en,
                       coalesce((select sum(pg.monto) from pago pg where pg.pedido_id = p.id), 0) cobrado
                from pedido p where p.estado = 'ANULADO' and p.fecha between ? and ?
                order by p.fecha desc, p.numero desc""",
            (rs, i) -> new Indicadores.Anulacion(rs.getInt("id"), rs.getObject("fecha", LocalDate.class), rs.getInt("numero"),
                rs.getBigDecimal("total"), rs.getBigDecimal("cobrado"), rs.getString("motivo_anulado"), rs.getString("anulado_por"),
                rs.getString("autorizado_por"), rs.getObject("anulado_en", java.time.LocalDateTime.class)), desde, hasta);
    }

    private List<Indicadores.DescuentoAplicado> descuentos(LocalDate desde, LocalDate hasta) {
        return jdbc.query("""
                select p.id, p.fecha, p.numero, p.subtotal, p.descuento, p.descuento_motivo, coalesce(p.descuento_por, u.username) por
                from pedido p join usuario u on u.id = p.usuario_id
                where p.descuento > 0 and p.estado <> 'ANULADO' and p.fecha between ? and ?
                order by p.fecha desc, p.numero desc""",
            (rs, i) -> new Indicadores.DescuentoAplicado(rs.getInt("id"), rs.getObject("fecha", LocalDate.class), rs.getInt("numero"),
                rs.getBigDecimal("subtotal"), rs.getBigDecimal("descuento"), rs.getString("descuento_motivo"), rs.getString("por")), desde, hasta);
    }

    private List<Indicadores.DevolucionHecha> devoluciones(LocalDate desde, LocalDate hasta) {
        return jdbc.query("""
                select d.pedido_id, p.fecha, p.numero, d.monto, d.metodo, coalesce(d.usuario, '') usuario, d.confirmado_en
                from devolucion d join pedido p on p.id = d.pedido_id
                where d.confirmado_en >= ? and d.confirmado_en < ?
                order by d.confirmado_en desc""",
            (rs, i) -> new Indicadores.DevolucionHecha(rs.getInt("pedido_id"), rs.getObject("fecha", LocalDate.class), rs.getInt("numero"),
                rs.getBigDecimal("monto"), rs.getString("metodo"), rs.getString("usuario"),
                rs.getObject("confirmado_en", java.time.LocalDateTime.class)),
            desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay());
    }

    // ---------- Auxiliares ----------

    private ResumenDia resumen(LocalDate desde, LocalDate hasta) {
        Object[] r = pedidoRepository.resumen(desde, hasta, EstadoPedido.ANULADO).get(0);
        Map<MetodoPago, BigDecimal> porMetodo = new EnumMap<>(MetodoPago.class);
        for (Object[] fila : pagoRepository.porFechaYMetodo(desde, hasta, EstadoPedido.ANULADO)) {
            porMetodo.merge((MetodoPago) fila[1], (BigDecimal) fila[2], BigDecimal::add);
        }
        return new ResumenDia(
                ((Number) r[0]).longValue(),
                aBigDecimal(r[1]),
                porMetodo.getOrDefault(MetodoPago.EFECTIVO, BigDecimal.ZERO),
                porMetodo.getOrDefault(MetodoPago.YAPE, BigDecimal.ZERO),
                porMetodo.getOrDefault(MetodoPago.PLIN, BigDecimal.ZERO),
                porMetodo.getOrDefault(MetodoPago.TARJETA, BigDecimal.ZERO));
    }

    private List<ProductoVendido> vendidos(LocalDate desde, LocalDate hasta) {
        return detalleRepository.masVendidos(desde, hasta, EstadoPedido.ANULADO).stream()
                .map(f -> new ProductoVendido((String) f[0], (TipoProducto) f[1], ((Number) f[2]).longValue(), aBigDecimal(f[3])))
                .toList();
    }

    private List<ProductoVendido> extras(LocalDate desde, LocalDate hasta) {
        return detalleRepository.extrasVendidos(desde, hasta, EstadoPedido.ANULADO).stream()
                .map(f -> new ProductoVendido((String) f[0], (TipoProducto) f[1], ((Number) f[2]).longValue(), aBigDecimal(f[3])))
                .toList();
    }

    private static String nombreDia(DayOfWeek d) {
        String n = d.getDisplayName(TextStyle.FULL, PERU);
        return n.substring(0, 1).toUpperCase(PERU) + n.substring(1);
    }

    private static BigDecimal aBigDecimal(Object o) {
        if (o == null) return BigDecimal.ZERO;
        if (o instanceof BigDecimal b) return b;
        return new BigDecimal(o.toString());
    }
}
