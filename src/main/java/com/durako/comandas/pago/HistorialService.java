package com.durako.comandas.pago;

import java.util.List;
import java.math.BigDecimal;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/** Historial de las acciones y devoluciones pendientes de cada pedido. */
@Service
@RequiredArgsConstructor
public class HistorialService {
    private final JdbcTemplate jdbc;

    public static String usuario() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? "sistema" : auth.getName();
    }
    public void registrar(Integer pedidoId, String accion, String detalle) {
        jdbc.update("insert into movimiento_pedido (pedido_id, accion, usuario, detalle) values (?, ?, ?, ?)",
            pedidoId, accion, usuario(), detalle.length() > 255 ? detalle.substring(0, 255) : detalle);
    }
    public List<Map<String, Object>> movimientos(Integer pedidoId) {
        return jdbc.queryForList("select accion, usuario, detalle, creado_en from movimiento_pedido where pedido_id = ? order by id desc", pedidoId);
    }
    public List<Map<String, Object>> devoluciones(Integer pedidoId) {
        return jdbc.queryForList("select id, monto, metodo, confirmado_en from devolucion where pedido_id = ? order by id", pedidoId);
    }
    public Map<Integer, BigDecimal> pendientesPorPedido(java.util.Collection<Integer> ids) {
        Map<Integer, BigDecimal> resultado = new java.util.HashMap<>();
        if (ids.isEmpty()) return resultado;
        String parametros = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        for (var fila : jdbc.queryForList("select pedido_id, sum(monto) monto from devolucion where confirmado_en is null and pedido_id in (" + parametros + ") group by pedido_id", ids.toArray())) {
            resultado.put(((Number) fila.get("pedido_id")).intValue(), (BigDecimal) fila.get("monto"));
        }
        return resultado;
    }

    public BigDecimal netoPagado(Integer pedidoId) {
        return jdbc.queryForObject("select coalesce((select sum(monto) from pago where pedido_id = ?), 0) - coalesce((select sum(monto) from devolucion where pedido_id = ? and confirmado_en is not null), 0)", BigDecimal.class, pedidoId, pedidoId);
    }
    public BigDecimal pendiente(Integer pedidoId) {
        return jdbc.queryForObject("select coalesce(sum(monto), 0) from devolucion where pedido_id = ? and confirmado_en is null", BigDecimal.class, pedidoId);
    }
    public void prepararDevoluciones(Integer pedidoId) { ajustarDevoluciones(pedidoId, BigDecimal.ZERO); }

    /** Reparte la diferencia entre los últimos pagos, respetando devoluciones ya confirmadas. */
    public void ajustarDevoluciones(Integer pedidoId, BigDecimal total) {
        jdbc.update("delete from devolucion where pedido_id = ? and confirmado_en is null", pedidoId);
        BigDecimal falta = netoPagado(pedidoId).subtract(total).max(BigDecimal.ZERO);
        if (falta.signum() <= 0) return;
        var pagos = jdbc.queryForList("select p.id, p.metodo, p.monto - coalesce((select sum(d.monto) from devolucion d where d.pago_id = p.id and d.confirmado_en is not null), 0) disponible from pago p where p.pedido_id = ? order by p.id desc", pedidoId);
        for (var pago : pagos) {
            if (falta.signum() <= 0) break;
            BigDecimal monto = ((BigDecimal) pago.get("disponible")).min(falta);
            if (monto.signum() <= 0) continue;
            jdbc.update("insert into devolucion (pago_id, pedido_id, monto, metodo) values (?, ?, ?, ?)", pago.get("id"), pedidoId, monto, pago.get("metodo"));
            falta = falta.subtract(monto);
        }
    }
    public void confirmarDevoluciones(Integer pedidoId) {
        int n = jdbc.update("update devolucion set confirmado_en = current_timestamp, usuario = ? where pedido_id = ? and confirmado_en is null", usuario(), pedidoId);
        if (n == 0) throw new IllegalArgumentException("No hay devoluciones pendientes.");
        registrar(pedidoId, "DEVOLUCIÓN", "Devolución confirmada por los medios de pago originales.");
    }
}
