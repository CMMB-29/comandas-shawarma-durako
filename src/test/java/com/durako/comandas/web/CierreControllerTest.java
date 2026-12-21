package com.durako.comandas.web;

import com.durako.comandas.caja.*;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CierreControllerTest {
    CierreCajaService servicio = mock(CierreCajaService.class);
    CierreController controlador = new CierreController(servicio);
    @Test void guardaElCierreSinPedirImportesNiObservacion() {
        var auth = mock(Authentication.class); when(auth.getName()).thenReturn("caja");
        var flash = new RedirectAttributesModelMap();

        assertEquals("redirect:/caja/cierre", controlador.cerrar(null, null, auth, flash));

        verify(servicio).cerrar(null, null, "caja");
        assertTrue(flash.getFlashAttributes().containsKey("ok"));
        assertFalse(flash.getFlashAttributes().containsKey("error"));
    }
    @Test void elFormatoPdfUsaLaMismaInstantaneaGuardada() {
        var dia = LocalDate.now(); var c = new CierreCaja(); when(servicio.cierreGuardado(dia)).thenReturn(c);
        var model = new ExtendedModelMap();
        assertEquals("caja/cierre-ticket", controlador.comprobante(dia, "pdf", model));
        assertSame(c, model.get("cierre")); assertEquals("pdf", model.get("formato"));
        verify(servicio, never()).resumen(any());
    }
    @Test void unDiaSinCerrarRespondeConComprobanteInexistente() {
        when(servicio.cierreGuardado(any())).thenThrow(new IllegalArgumentException("Guarda primero el cierre."));
        var e = assertThrows(ResponseStatusException.class, () -> controlador.comprobante(LocalDate.now(), "ticket", new ExtendedModelMap()));
        assertEquals(404, e.getStatusCode().value());
    }
}
