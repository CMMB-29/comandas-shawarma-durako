package com.durako.comandas.pedido;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pruebas de las cuentas del pedido (no necesitan base de datos). Se corren con: ./mvnw test */
class CalculoTest {

    private static BigDecimal s(String v) {
        return new BigDecimal(v);
    }

    @Test
    void clasicoSinNadaCuestaLoDeLaCarta() {
        assertEquals(s("15.00"), Calculo.precioUnitario(s("15"), List.of()));
    }

    @Test
    void adicionalesYSalsasConPrecioSeSuman() {
        // Clásico 15 + queso 2.50 + tocino 2.50 + mayonesa gratis
        assertEquals(s("20.00"), Calculo.precioUnitario(s("15.00"), List.of(s("2.50"), s("2.50"), s("0"))));
    }

    @Test
    void elSubtotalMultiplicaPorLaCantidad() {
        assertEquals(s("52.50"), Calculo.subtotal(s("17.50"), 3));
    }

    @Test
    void elDeliverySoloSeCobraEnDelivery() {
        assertEquals(s("33.00"), Calculo.total(s("30.00"), s("3.00"), TipoPedido.DELIVERY));
        assertEquals(s("30.00"), Calculo.total(s("30.00"), s("3.00"), TipoPedido.LLEVAR));
        assertEquals(s("30.00"), Calculo.total(s("30.00"), s("3.00"), TipoPedido.AQUI));
    }

    @Test
    void elVueltoNuncaEsNegativo() {
        assertEquals(s("16.50"), Calculo.vuelto(s("50"), s("33.50")));
        assertEquals(s("0.00"), Calculo.vuelto(s("20"), s("33.50")));
        assertEquals(s("0.00"), Calculo.vuelto(null, s("33.50")));
    }
}
