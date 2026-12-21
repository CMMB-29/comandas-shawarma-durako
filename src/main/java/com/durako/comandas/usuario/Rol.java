package com.durako.comandas.usuario;

/** ADMIN ve todo. CAJA toma pedidos y cobra. MOZO toma y cobra sus pedidos. COCINA ve el KDS. */
public enum Rol {
    ADMIN("Administrador"),
    CAJA("Caja"),
    MOZO("Mozo"),
    COCINA("Cocina");

    private final String etiqueta;

    Rol(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
