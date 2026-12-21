package com.durako.comandas.pedido;

import java.math.BigDecimal;

/**
 * Descuento que pide la caja: en soles (MONTO) o en porcentaje (PORCENTAJE) de lo pedido.
 * Una cortesía es un descuento del 100 %. El servidor calcula el monto final.
 */
public record Descuento(Tipo tipo, BigDecimal valor, String motivo) {

    public enum Tipo { MONTO, PORCENTAJE }

    public boolean isVacio() {
        return valor == null || valor.signum() == 0;
    }
}
