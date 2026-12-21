package com.durako.comandas.pago;

public enum MetodoPago {
    EFECTIVO("Efectivo", "banknote"),
    YAPE("Yape", "smartphone"),
    PLIN("Plin", "smartphone"),
    TARJETA("Tarjeta", "credit-card");

    private final String etiqueta;
    private final String icono;

    MetodoPago(String etiqueta, String icono) {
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
