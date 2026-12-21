package com.durako.comandas.reporte;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TendenciaTest {
    LocalDate hoy = LocalDate.of(2026, 11, 20);

    @Test void laLineaVaDeAbajoAlMaximoYTerminaEnHoy() {
        var t = new Tendencia(List.of(hoy.minusDays(2), hoy.minusDays(1), hoy),
            List.of(BigDecimal.ZERO, new BigDecimal("50"), new BigDecimal("100")));
        assertEquals("5.0,27.0 60.0,16.0 115.0,5.0", t.getPuntos());
        assertEquals("115.0", t.getFinX());
        assertEquals("5.0", t.getFinY());
        assertTrue(t.isConDatos());
        assertTrue(t.getDescripcion().startsWith("Últimos 3 días: 18/11 0"));
    }

    @Test void unaSemanaSinVentasNoDibujaNada() {
        var t = new Tendencia(List.of(hoy), List.of(BigDecimal.ZERO));
        assertFalse(t.isConDatos());
        assertEquals("60.0,27.0", t.getPuntos());
    }
}
