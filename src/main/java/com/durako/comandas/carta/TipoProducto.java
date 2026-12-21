package com.durako.comandas.carta;

public enum TipoProducto {
    SHAWARMA("Shawarmas", "Shawarma"),
    BEBIDA("Bebidas", "Bebida"),
    ADICIONAL("Adicionales", "Adicional"),
    SALSA("Cremas y salsas", "Crema o salsa");

    private final String plural;
    private final String singular;

    TipoProducto(String plural, String singular) {
        this.plural = plural;
        this.singular = singular;
    }

    public String getPlural() {
        return plural;
    }

    public String getSingular() {
        return singular;
    }

    /** Se pide como línea del pedido (shawarmas y bebidas). Adicionales y salsas van dentro de un shawarma. */
    public boolean isVendible() {
        return this == SHAWARMA || this == BEBIDA;
    }

    /** Pasa por la cocina (las bebidas solo se entregan). */
    public boolean isVaACocina() {
        return this == SHAWARMA;
    }
}
