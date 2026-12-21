package com.durako.comandas.pedido;

/** Cómo se lleva el cliente su pedido. No hay mesas: es un puesto. */
public enum TipoPedido {
    AQUI("Comer aquí", "utensils"),
    LLEVAR("Para llevar", "shopping-bag"),
    DELIVERY("Delivery", "bike");

    private final String etiqueta;
    private final String icono;

    TipoPedido(String etiqueta, String icono) {
        this.etiqueta = etiqueta;
        this.icono = icono;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    public String getIcono() {
        return icono;
    }
}
