package com.durako.comandas.pedido;

public enum EstadoPedido {
    PENDIENTE("En cola"),
    PREPARANDO("Preparando"),
    LISTO("Listo"),
    ENTREGADO("Entregado"),
    ANULADO("Anulado");

    private final String etiqueta;

    EstadoPedido(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    /** Todavía lo tiene la cocina. */
    public boolean isEnCocina() {
        return this == PENDIENTE || this == PREPARANDO;
    }

    /** Sigue abierto: no se entregó ni se anuló. */
    public boolean isActivo() {
        return this != ENTREGADO && this != ANULADO;
    }
}
