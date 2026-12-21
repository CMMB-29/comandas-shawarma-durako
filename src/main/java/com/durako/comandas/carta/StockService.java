package com.durako.comandas.carta;

import com.durako.comandas.pago.HistorialService;
import com.durako.comandas.pedido.Pedido;
import com.durako.comandas.pedido.ItemConStock;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Existencias de la carta: reserva transaccional, reposición y conteos auditados. */
@Service
@RequiredArgsConstructor
@Transactional
public class StockService {
    private static final int MAXIMO_ENTRADA = 1_000_000;
    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher eventos;

    public record Reserva(ItemConStock linea, int cantidad, int descontado) {}
    private record Ajuste(ItemConStock linea, int cantidad, int descontado) {}
    private record Existencia(String nombre, String tipo, boolean activo, boolean disponible,
                              BigDecimal precio, Integer stock, int minimo, long revision) {}

    public List<Reserva> capturar(Pedido p) {
        List<Reserva> reservas = new ArrayList<>();
        for (var detalle : p.getDetalles()) {
            reservas.add(new Reserva(detalle, detalle.getCantidad(), detalle.getStockDescontado()));
            for (var extra : detalle.getExtras()) {
                reservas.add(new Reserva(extra, detalle.getCantidad(), extra.getStockDescontado()));
            }
        }
        return reservas;
    }

    public void sincronizar(Pedido p, List<Reserva> antes, String motivo) {
        aplicar(p, antes, capturar(p), motivo);
    }

    public void liberar(Pedido p, String motivo) {
        aplicar(p, capturar(p), List.of(), motivo);
    }

    private void aplicar(Pedido p, List<Reserva> antes, List<Reserva> despues, String motivo) {
        Map<ItemConStock, Reserva> originales = new IdentityHashMap<>();
        antes.forEach(r -> originales.put(r.linea(), r));
        // Todas las ventas bloquean los productos en el mismo orden.
        Map<Integer, List<Ajuste>> porProducto = new TreeMap<>();
        for (Reserva actual : despues) {
            Reserva anterior = originales.remove(actual.linea());
            int diferencia = actual.cantidad() - (anterior == null ? 0 : anterior.cantidad());
            if (diferencia != 0) {
                porProducto.computeIfAbsent(actual.linea().getProducto().getId(), k -> new ArrayList<>())
                    .add(new Ajuste(actual.linea(), diferencia, anterior == null ? 0 : anterior.descontado()));
            }
        }
        for (Reserva retirada : originales.values()) {
            if (retirada.descontado() > 0) {
                porProducto.computeIfAbsent(retirada.linea().getProducto().getId(), k -> new ArrayList<>())
                    .add(new Ajuste(retirada.linea(), -retirada.cantidad(), retirada.descontado()));
            }
        }
        boolean cambio = false;
        for (var entrada : porProducto.entrySet()) {
            int id = entrada.getKey(); Existencia x = bloquear(id);
            int solicitar = entrada.getValue().stream().mapToInt(a -> Math.max(0, a.cantidad())).sum();
            int devolver = entrada.getValue().stream().mapToInt(a -> Math.min(Math.max(0, -a.cantidad()), a.descontado())).sum();
            if (solicitar > 0 && (!x.activo() || !x.disponible() || !precioValido(x))) {
                throw new IllegalArgumentException(x.nombre() + " ya no está disponible. Revisa el pedido.");
            }
            if (x.stock() == null) continue;
            long nuevo = (long) x.stock() + devolver - solicitar;
            if (nuevo < 0) throw new IllegalArgumentException("Solo quedan " + x.stock() + " unidades de " + x.nombre() + ". Reduce la cantidad.");
            if (nuevo > Integer.MAX_VALUE) throw new IllegalArgumentException("Revisa el conteo de " + x.nombre() + ".");
            int saldo = (int) nuevo;
            if (saldo != x.stock()) {
                jdbc.update("update producto set stock = ?, stock_revision = stock_revision + 1 where id = ?", saldo, id);
                registrar(id, p.getId(), saldo - x.stock(), saldo, motivo); cambio = true;
            }
            for (Ajuste a : entrada.getValue()) {
                a.linea().setStockDescontado(a.descontado() + (a.cantidad() > 0 ? a.cantidad() : -Math.min(-a.cantidad(), a.descontado())));
                a.linea().getProducto().setStock(saldo);
            }
        }
        if (cambio) eventos.publishEvent(new CambioStockEvent());
    }

    public void gestionar(Integer id, String accion, Integer cantidad, Integer minimo, Long revision, String motivo) {
        if (cantidad == null || cantidad < 0 || cantidad > MAXIMO_ENTRADA) throw new IllegalArgumentException("La cantidad debe estar entre 0 y 1000000.");
        if (minimo == null || minimo < 0 || minimo > MAXIMO_ENTRADA) throw new IllegalArgumentException("El mínimo debe estar entre 0 y 1000000.");
        String razon = motivo == null ? "" : motivo.trim();
        if (razon.length() < 3 || razon.length() > 200) throw new IllegalArgumentException("Escribe un motivo de entre 3 y 200 caracteres.");
        Existencia x = bloquear(id);
        if (!x.activo()) throw new IllegalArgumentException("El producto ya no está en la carta.");
        int anterior = x.stock() == null ? 0 : x.stock();
        int saldo;
        if ("REPONER".equals(accion)) {
            if (x.stock() == null) throw new IllegalArgumentException("Registra primero el conteo inicial.");
            if (cantidad == 0 || (long) anterior + cantidad > MAXIMO_ENTRADA) throw new IllegalArgumentException("La reposición debe ser positiva y el saldo no puede superar 1000000.");
            saldo = anterior + cantidad; minimo = x.minimo();
        } else if ("INICIAL".equals(accion) || "AJUSTAR".equals(accion)) {
            if (revision == null || revision != x.revision()) throw new IllegalArgumentException("Las existencias cambiaron. Recarga y vuelve a contar las unidades disponibles.");
            if ("INICIAL".equals(accion) && x.stock() != null) throw new IllegalArgumentException("Revisa si corresponde un conteo inicial o un ajuste.");
            saldo = cantidad;
        } else throw new IllegalArgumentException("Elige conteo inicial, reposición o ajuste.");
        jdbc.update("update producto set stock = ?, stock_minimo = ?, stock_revision = stock_revision + 1, disponible = ? where id = ?", saldo, minimo, precioValido(x), id);
        registrar(id, null, saldo - anterior, saldo, accion + ": " + razon);
        eventos.publishEvent(new CambioStockEvent());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> movimientos(TipoProducto tipo) {
        return jdbc.queryForList("select m.creado_en, p.nombre, m.variacion, m.saldo, m.motivo, m.usuario, m.pedido_id from movimiento_stock m join producto p on p.id = m.producto_id where p.tipo = ? order by m.id desc limit 50", tipo.name());
    }

    private boolean precioValido(Existencia x) {
        return "SALSA".equals(x.tipo()) || x.precio().signum() > 0;
    }

    private Existencia bloquear(int id) {
        var filas = jdbc.query("select nombre, tipo, activo, disponible, precio, stock, stock_minimo, stock_revision from producto where id = ? for update",
            (rs, i) -> new Existencia(rs.getString("nombre"), rs.getString("tipo"), rs.getBoolean("activo"), rs.getBoolean("disponible"), rs.getBigDecimal("precio"), rs.getObject("stock", Integer.class), rs.getInt("stock_minimo"), rs.getLong("stock_revision")), id);
        if (filas.isEmpty()) throw new IllegalArgumentException("El producto no existe.");
        return filas.getFirst();
    }
    private void registrar(int producto, Integer pedido, int variacion, int saldo, String motivo) {
        String texto = motivo.length() > 200 ? motivo.substring(0, 200) : motivo;
        jdbc.update("insert into movimiento_stock (producto_id, pedido_id, variacion, saldo, motivo, usuario) values (?, ?, ?, ?, ?, ?)", producto, pedido, variacion, saldo, texto, HistorialService.usuario());
    }
}
