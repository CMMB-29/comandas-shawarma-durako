package com.durako.comandas.web;

import com.durako.comandas.ajustes.AjustesService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Datos que usan todas las pantallas (el encabezado). */
@ControllerAdvice
@RequiredArgsConstructor
public class DatosComunes {

    private final AjustesService ajustes;

    @ModelAttribute("usuarioActual")
    public String usuarioActual(Authentication auth) {
        return auth != null ? auth.getName() : "";
    }

    /** ADMIN, CAJA, MOZO o COCINA (vacío si no inició sesión). */
    @ModelAttribute("rolActual")
    public String rolActual(Authentication auth) {
        return rol(auth);
    }

    @ModelAttribute("nombreNegocio")
    public String nombreNegocio() {
        return ajustes.getNombre();
    }

    public static String rol(Authentication auth) {
        if (auth == null) {
            return "";
        }
        return auth.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring("ROLE_".length()))
                .findFirst()
                .orElse("");
    }

    public static boolean esAdmin(Authentication auth) {
        return "ADMIN".equals(rol(auth));
    }
}
