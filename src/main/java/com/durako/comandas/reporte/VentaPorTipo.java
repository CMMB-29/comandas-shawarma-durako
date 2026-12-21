package com.durako.comandas.reporte;

import com.durako.comandas.pedido.TipoPedido;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;

/** Cuántos pedidos fueron para comer aquí, para llevar o delivery. */
@Getter
@AllArgsConstructor
public class VentaPorTipo {

    private TipoPedido tipo;
    private long pedidos;
    private BigDecimal total;
}
