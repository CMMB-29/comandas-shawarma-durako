package com.durako.comandas.config;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Freno a quien intenta adivinar contraseñas: después de 5 intentos fallidos seguidos,
 * ese usuario queda bloqueado 5 minutos (aunque luego ponga la contraseña correcta).
 */
@Component
public class IntentosLogin {

    static final int MAXIMO_FALLOS = 5;
    static final Duration BLOQUEO = Duration.ofMinutes(5);

    private record Registro(int fallos, Instant bloqueadoHasta) { }

    private final Map<String, Registro> registros = new ConcurrentHashMap<>();

    /** Suma un fallo. Devuelve true si con este fallo el usuario quedó bloqueado. */
    public boolean fallo(String username) {
        String clave = clave(username);
        if (clave.isEmpty()) return false;
        if (registros.size() > 5000) registros.clear();   // nunca crece sin límite
        Registro r = registros.merge(clave, new Registro(1, null), (viejo, x) -> {
            int fallos = viejo.fallos() + 1;
            return new Registro(fallos, fallos >= MAXIMO_FALLOS ? Instant.now().plus(BLOQUEO) : null);
        });
        return r.bloqueadoHasta() != null;
    }

    public void exito(String username) {
        registros.remove(clave(username));
    }

    public boolean estaBloqueado(String username) {
        Registro r = registros.get(clave(username));
        if (r == null || r.bloqueadoHasta() == null) return false;
        if (Instant.now().isAfter(r.bloqueadoHasta())) {
            registros.remove(clave(username));
            return false;
        }
        return true;
    }

    private static String clave(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }
}
