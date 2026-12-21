package com.durako.comandas.usuario;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

/**
 * Cierra las sesiones abiertas de un usuario: al desactivarlo, cambiarle el rol o la contraseña,
 * deja de poder usar el sistema en ese mismo momento (no recién cuando vence su sesión de 12 horas).
 */
@Service
@RequiredArgsConstructor
public class SesionesService {

    private final SessionRegistry registro;

    /** Devuelve cuántas sesiones se cerraron. exceptoSesion = la sesión que no se toca (la propia). */
    public int cerrar(String username, String exceptoSesion) {
        int n = 0;
        for (Object principal : registro.getAllPrincipals()) {
            String nombre = principal instanceof UserDetails u ? u.getUsername() : String.valueOf(principal);
            if (!nombre.equals(username)) continue;
            for (SessionInformation s : registro.getAllSessions(principal, false)) {
                if (s.getSessionId().equals(exceptoSesion)) continue;
                s.expireNow();
                n++;
            }
        }
        return n;
    }

    public int cerrar(String username) {
        return cerrar(username, null);
    }
}
