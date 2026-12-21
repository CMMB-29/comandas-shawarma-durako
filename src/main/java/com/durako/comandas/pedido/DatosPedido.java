package com.durako.comandas.pedido;

import java.math.BigDecimal;
import java.util.List;

/** Un pedido nuevo tal como llega desde la caja (descuento puede ser null). */
public record DatosPedido(TipoPedido tipo, String cliente, String telefono, String direccion, String nota,
                          BigDecimal costoDelivery, List<LineaNueva> lineas, Descuento descuento) {

    public DatosPedido(TipoPedido tipo, String cliente, String telefono, String direccion, String nota,
                       BigDecimal costoDelivery, List<LineaNueva> lineas) {
        this(tipo, cliente, telefono, direccion, nota, costoDelivery, lineas, null);
    }
}
