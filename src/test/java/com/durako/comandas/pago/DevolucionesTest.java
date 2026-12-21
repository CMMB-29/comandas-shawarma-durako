package com.durako.comandas.pago;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;

class DevolucionesTest {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    HistorialService historial = new HistorialService(jdbc);
    @Test void reparteSoloLaDiferenciaEntreLosMediosOriginales() {
        when(jdbc.queryForObject(anyString(), eq(BigDecimal.class), eq(1), eq(1))).thenReturn(new BigDecimal("100.00"));
        when(jdbc.queryForList(anyString(), eq(1))).thenReturn(List.of(
            Map.of("id", 2, "metodo", "YAPE", "disponible", new BigDecimal("20.00")),
            Map.of("id", 1, "metodo", "EFECTIVO", "disponible", new BigDecimal("80.00"))));
        historial.ajustarDevoluciones(1, new BigDecimal("60.00"));
        verify(jdbc).update("insert into devolucion (pago_id, pedido_id, monto, metodo) values (?, ?, ?, ?)", 2, 1, new BigDecimal("20.00"), "YAPE");
        verify(jdbc).update("insert into devolucion (pago_id, pedido_id, monto, metodo) values (?, ?, ?, ?)", 1, 1, new BigDecimal("20.00"), "EFECTIVO");
    }
    @Test void alAumentarElTotalRetiraLaDevolucionTodaviaNoConfirmada() {
        when(jdbc.queryForObject(anyString(), eq(BigDecimal.class), eq(1), eq(1))).thenReturn(new BigDecimal("10.00"));
        historial.ajustarDevoluciones(1, new BigDecimal("15.00"));
        verify(jdbc).update("delete from devolucion where pedido_id = ? and confirmado_en is null", 1);
        verify(jdbc, never()).queryForList(anyString(), eq(1));
    }
    @Test void unaDevolucionAnteriorNoSeVuelveAIncluir() {
        when(jdbc.queryForObject(anyString(), eq(BigDecimal.class), eq(1), eq(1))).thenReturn(new BigDecimal("30.00"));
        when(jdbc.queryForList(anyString(), eq(1))).thenReturn(List.of(
            Map.of("id", 1, "metodo", "EFECTIVO", "disponible", new BigDecimal("30.00"))));
        historial.ajustarDevoluciones(1, new BigDecimal("20.00"));
        verify(jdbc).update("insert into devolucion (pago_id, pedido_id, monto, metodo) values (?, ?, ?, ?)", 1, 1, new BigDecimal("10.00"), "EFECTIVO");
    }
}
