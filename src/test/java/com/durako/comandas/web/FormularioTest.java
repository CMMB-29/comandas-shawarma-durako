package com.durako.comandas.web;

import com.durako.comandas.pedido.Descuento;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import static org.junit.jupiter.api.Assertions.*;

class FormularioTest {
    MockHttpServletRequest req() {
        var r = new MockHttpServletRequest();
        r.setUserPrincipal(new UsernamePasswordAuthenticationToken("caja", "", List.of(new SimpleGrantedAuthority("ROLE_CAJA"))));
        r.setRequestURI("/caja/pedido/1/anular");
        return r;
    }

    @Test void elPinNoFormaParteDeLaHuellaGuardada() {
        var a = req(); a.addParameter("motivo", "Se fue");
        var b = req(); b.addParameter("motivo", "Se fue"); b.addParameter("pin", "4321");
        assertEquals(Formulario.contenido(a), Formulario.contenido(b));
        assertFalse(Formulario.contenido(b).contains("4321"));
    }

    @Test void leeElDescuentoEnPorcentaje() {
        var r = req(); r.addParameter("descuentoTipo", "PORCENTAJE"); r.addParameter("descuentoValor", "10,5"); r.addParameter("descuentoMotivo", "Promo");
        Descuento d = Formulario.descuento(r);
        assertEquals(Descuento.Tipo.PORCENTAJE, d.tipo());
        assertEquals(new BigDecimal("10.5"), d.valor());
        assertNull(Formulario.descuento(req()));
    }

    @Test void laAutorizacionLlevaElRolYElPin() {
        var r = req(); r.addParameter("pin", "4321");
        var a = Formulario.autorizacion((UsernamePasswordAuthenticationToken) r.getUserPrincipal(), r);
        assertFalse(a.admin());
        assertEquals("4321", a.pin());
    }
}
