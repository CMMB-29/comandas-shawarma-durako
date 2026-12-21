package com.durako.comandas.carta;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lo que lleva cada shawarma: de ahí salen los botones "sin lechuga", "sin papas"... */
class ProductoTest {

    @Test
    void separaPorComasYPorY() {
        assertEquals(List.of("Tortilla árabe", "lechuga", "papas al hilo", "porción de pollo", "piña"),
                Producto.separar("Tortilla árabe, lechuga, papas al hilo, porción de pollo y piña."));
    }

    @Test
    void ignoraVaciosYRepetidos() {
        assertEquals(List.of("queso", "tocino"), Producto.separar(" queso ,, Queso; tocino \n"));
        assertTrue(Producto.separar(null).isEmpty());
    }

    @Test
    void descripcionLegibleTerminaConY() {
        Producto p = new Producto();
        p.setDescripcion("Tortilla árabe, lechuga, papas al hilo, porción de carne");
        p.setPrecio(new BigDecimal("19.00"));
        assertEquals("Tortilla árabe, lechuga, papas al hilo y porción de carne.", p.getDescripcionLegible());
    }
}
