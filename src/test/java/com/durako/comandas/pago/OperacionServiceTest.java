package com.durako.comandas.pago;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.ResponseEntity;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OperacionServiceTest {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    OperacionService operaciones = new OperacionService(jdbc);
    String clave = "12345678-1234-4234-8234-123456789abc";
    @Test void reintentoDevuelveLaRespuestaSinRepetirLaAccion() {
        when(jdbc.queryForMap(anyString(), eq(clave))).thenReturn(Map.of("huella", OperacionService.huella("pedido"), "respuesta", "respuesta guardada"));
        Supplier<ResponseEntity<String>> accion = mock(Supplier.class);
        assertEquals("respuesta guardada", operaciones.ejecutar(clave, "pedido", accion).getBody());
        verifyNoInteractions(accion);
    }
    @Test void noPermiteReutilizarLaClaveConOtroContenido() {
        when(jdbc.queryForMap(anyString(), eq(clave))).thenReturn(Map.of("huella", OperacionService.huella("original")));
        assertThrows(IllegalArgumentException.class, () -> operaciones.ejecutar(clave, "cambiado", () -> ResponseEntity.ok("nuevo")));
    }
    @Test void unaOperacionNuevaGuardaSuRespuesta() {
        var fila = new HashMap<String,Object>(); fila.put("huella", OperacionService.huella("nuevo")); fila.put("respuesta", null);
        when(jdbc.queryForMap(anyString(), eq(clave))).thenReturn(fila);
        assertEquals("guardado", operaciones.ejecutar(clave, "nuevo", () -> ResponseEntity.ok("guardado")).getBody());
        verify(jdbc).update("update operacion set respuesta = ? where clave = ?", "guardado", clave);
    }
    @Test void rechazaClavesInvalidasAntesDeAccederALaBase() {
        assertThrows(IllegalArgumentException.class, () -> operaciones.ejecutar("incorrecta", "", () -> ResponseEntity.ok("")));
        verifyNoInteractions(jdbc);
    }
}
