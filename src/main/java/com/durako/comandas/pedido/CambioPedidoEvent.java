package com.durako.comandas.pedido;

/**
 * Se publica cada vez que un pedido cambia.
 * NUEVO: entra a la cocina (suena la campana). LISTO: la caja avisa para entregar.
 */
public record CambioPedidoEvent(Integer pedidoId, Integer numero, Tipo tipo, String username) {

    public enum Tipo { NUEVO, EDICION, CAMBIO, LISTO }
}
