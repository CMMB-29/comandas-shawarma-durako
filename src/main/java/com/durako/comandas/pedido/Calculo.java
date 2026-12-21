package com.durako.comandas.pedido;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;

/** Las cuentas del pedido, en un solo lugar (y con pruebas automáticas). */
public final class Calculo {

    private Calculo() {
    }

    /** Precio de una unidad: el producto + lo que se le agregue (adicionales o salsas con costo). */
    public static BigDecimal precioUnitario(BigDecimal base, Collection<BigDecimal> extras) {
        BigDecimal p = base == null ? BigDecimal.ZERO : base;
        if (extras != null) {
            for (BigDecimal e : extras) {
                if (e != null) p = p.add(e);
            }
        }
        return p.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal subtotal(BigDecimal precioUnitario, int cantidad) {
        return precioUnitario.multiply(BigDecimal.valueOf(cantidad)).setScale(2, RoundingMode.HALF_UP);
    }

    /** Total a cobrar: lo pedido + delivery (solo si es delivery). */
    public static BigDecimal total(BigDecimal subtotal, BigDecimal costoDelivery, TipoPedido tipo) {
        return total(subtotal, costoDelivery, tipo, BigDecimal.ZERO);
    }

    /** Total a cobrar con descuento: el descuento solo rebaja lo pedido, nunca el delivery. */
    public static BigDecimal total(BigDecimal subtotal, BigDecimal costoDelivery, TipoPedido tipo, BigDecimal descuento) {
        BigDecimal t = subtotal == null ? BigDecimal.ZERO : subtotal;
        t = t.subtract(descuentoAplicable(t, descuento));
        if (tipo == TipoPedido.DELIVERY && costoDelivery != null) {
            t = t.add(costoDelivery);
        }
        return t.setScale(2, RoundingMode.HALF_UP);
    }

    /** El descuento que realmente se aplica: entre cero y el subtotal. */
    public static BigDecimal descuentoAplicable(BigDecimal subtotal, BigDecimal descuento) {
        BigDecimal s = subtotal == null ? BigDecimal.ZERO : subtotal.max(BigDecimal.ZERO);
        if (descuento == null || descuento.signum() <= 0) return BigDecimal.ZERO.setScale(2);
        return descuento.min(s).setScale(2, RoundingMode.HALF_UP);
    }

    /** Descuento por porcentaje: 10 % de S/ 35.00 = S/ 3.50. */
    public static BigDecimal porcentaje(BigDecimal subtotal, BigDecimal porcentaje) {
        if (subtotal == null || porcentaje == null) return BigDecimal.ZERO.setScale(2);
        return subtotal.multiply(porcentaje).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    /** Vuelto del efectivo: lo que el cliente entrega menos lo que se cobra (nunca negativo). */
    public static BigDecimal vuelto(BigDecimal recibido, BigDecimal cobrado) {
        if (recibido == null || cobrado == null) return BigDecimal.ZERO.setScale(2);
        return recibido.subtract(cobrado).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}
