package com.durako.comandas.pago;

import com.durako.comandas.pedido.Calculo;
import com.durako.comandas.pedido.DatosPedido;
import com.durako.comandas.pedido.EstadoPedido;
import com.durako.comandas.pedido.Pedido;
import com.durako.comandas.pedido.PedidoService;
import com.durako.comandas.usuario.Usuario;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Cobros: al hacer el pedido o después (por ejemplo, el delivery que paga al recibir). */
@Service
@RequiredArgsConstructor
@Transactional
public class CajaService {

    private static final BigDecimal RECIBIDO_MAXIMO = new BigDecimal("9999.99");

    private final PedidoService pedidoService;
    private final PagoRepository pagoRepository;
    private final HistorialService historial;

    /** Crea el pedido y, si se pide, lo cobra en el mismo paso (o todo o nada). */
    public Resultado crearPedido(DatosPedido datos, Usuario usuario, MetodoPago cobrarCon, BigDecimal recibido, String referencia) {
        Pedido p = pedidoService.crear(datos, usuario);
        if (cobrarCon == null || p.getPagado()) {
            return new Resultado(p, BigDecimal.ZERO.setScale(2), p.getPagado());
        }
        Resultado r = cobrar(p.getId(), cobrarCon, null, recibido, referencia, usuario);
        return new Resultado(p, r.vuelto(), r.pagado());
    }

    public Resultado cobrar(Integer pedidoId, MetodoPago metodo, BigDecimal monto, BigDecimal recibido) {
        return cobrar(pedidoId, metodo, monto, recibido, null, null);
    }

    /**
     * Registra un pago. monto = cuánto se aplica a la cuenta (vacío = todo lo que falta).
     * recibido = con cuánto paga el cliente en efectivo (para calcular el vuelto).
     * referencia = número de operación de Yape/Plin o voucher de tarjeta (opcional).
     * cobrador = quién recibe el dinero (para la rendición del turno).
     */
    public Resultado cobrar(Integer pedidoId, MetodoPago metodo, BigDecimal monto, BigDecimal recibido,
                            String referencia, Usuario cobrador) {
        Pedido p = pedidoService.buscar(pedidoId);
        if (p.getEstado() == EstadoPedido.ANULADO) {
            throw new IllegalArgumentException("El pedido " + p.getEtiqueta() + " está anulado.");
        }
        if (metodo == null) {
            throw new IllegalArgumentException("Elige cómo paga.");
        }
        if (historial.pendiente(pedidoId).signum() > 0) {
            throw new IllegalArgumentException("Confirma primero la devolución pendiente de este pedido.");
        }
        BigDecimal saldo = saldo(p);
        if (saldo.signum() <= 0) {
            if (!p.getPagado()) pedidoService.marcarPagado(p, true);
            return new Resultado(p, BigDecimal.ZERO.setScale(2), true);
        }
        BigDecimal aplicar = monto == null ? saldo : monto.setScale(2, RoundingMode.HALF_UP);
        if (aplicar.signum() <= 0) {
            throw new IllegalArgumentException("El monto debe ser mayor a cero.");
        }
        if (aplicar.compareTo(saldo) > 0) {
            throw new IllegalArgumentException("Solo falta cobrar S/ " + saldo.toPlainString() + ".");
        }

        BigDecimal vuelto = BigDecimal.ZERO.setScale(2);
        if (recibido != null && metodo == MetodoPago.EFECTIVO) {
            if (recibido.compareTo(RECIBIDO_MAXIMO) > 0) {
                throw new IllegalArgumentException("Revisa el monto recibido.");
            }
            if (recibido.compareTo(aplicar) < 0) {
                throw new IllegalArgumentException("Con S/ " + recibido.setScale(2, RoundingMode.HALF_UP).toPlainString()
                        + " no alcanza: son S/ " + aplicar.toPlainString() + ".");
            }
            vuelto = Calculo.vuelto(recibido, aplicar);
        }

        Pago pago = new Pago();
        pago.setPedido(p);
        pago.setMonto(aplicar);
        pago.setMetodo(metodo);
        pago.setCreadoEn(LocalDateTime.now());
        pago.setUsuario(cobrador);
        pago.setReferencia(metodo == MetodoPago.EFECTIVO ? null : referencia(referencia));
        if (metodo == MetodoPago.EFECTIVO && recibido != null) pago.setRecibido(recibido.setScale(2, RoundingMode.HALF_UP));
        pagoRepository.saveAndFlush(pago);
        historial.registrar(pedidoId, "COBRO", metodo.name() + ": S/ " + aplicar.toPlainString()
                + (pago.getReferencia() == null ? "" : " · Op. " + pago.getReferencia())
                + (vuelto.signum() > 0 ? " · Vuelto S/ " + vuelto.toPlainString() : ""));

        boolean completo = aplicar.compareTo(saldo) >= 0;
        if (completo) {
            pedidoService.marcarPagado(p, true);
        }
        return new Resultado(p, vuelto, completo);
    }

    public Resultado cobrarPropio(Integer id, String username, MetodoPago metodo, BigDecimal monto, BigDecimal recibido,
                                  String referencia, Usuario cobrador) {
        Pedido p = pedidoService.buscar(id);
        pedidoService.comprobarPropietario(p, username);
        return cobrar(id, metodo, monto, recibido, referencia, cobrador);
    }

    /** "Op. 12345678": letras, números y guiones, hasta 40. */
    static String referencia(String r) {
        if (r == null) return null;
        String t = r.trim().replaceAll("\\s+", " ");
        if (t.isEmpty()) return null;
        if (t.length() > 40 || !t.matches("[\\p{L}0-9 #./-]+")) {
            throw new IllegalArgumentException("Revisa el número de operación: solo letras, números y guiones (máximo 40).");
        }
        return t;
    }

    @Transactional(readOnly = true)
    public List<Pago> pagos(Integer pedidoId) {
        List<Pago> lista = pagoRepository.findDelPedido(pedidoId);
        lista.forEach(pg -> { if (pg.getUsuario() != null) pg.getUsuario().getNombre(); });
        return lista;
    }

    @Transactional(readOnly = true)
    public BigDecimal saldo(Pedido p) {
        return p.getTotal().subtract(pagoRepository.sumarPagado(p.getId())).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /** Lo pagado de varios pedidos (para mostrar "falta S/ X" en la lista). */
    @Transactional(readOnly = true)
    public Map<Integer, BigDecimal> pagado(Collection<Integer> pedidoIds) {
        Map<Integer, BigDecimal> m = new HashMap<>();
        if (pedidoIds == null || pedidoIds.isEmpty()) return m;
        for (Object[] fila : pagoRepository.pagadoPorPedido(pedidoIds)) {
            m.put((Integer) fila[0], (BigDecimal) fila[1]);
        }
        return m;
    }

    /** Resultado de un cobro: el pedido, el vuelto a entregar y si quedó todo pagado. */
    public record Resultado(Pedido pedido, BigDecimal vuelto, boolean pagado) {
    }
}
