package com.durako.comandas.ajustes;

import com.durako.comandas.config.IntentosLogin;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * PIN de supervisor: lo define el administrador en Ajustes. La caja lo necesita para
 * anular, descontar o corregir un pedido cuando eso obliga a devolver dinero ya cobrado.
 * Después de 5 PIN equivocados seguidos se bloquea 5 minutos.
 */
@Service
@RequiredArgsConstructor
public class AutorizacionService {

    /** Clave del contador de intentos (no puede chocar con un usuario: los usuarios no llevan "#"). */
    static final String INTENTOS = "#pin-autorizacion";

    private final AjustesService ajustes;
    private final PasswordEncoder encoder;
    private final IntentosLogin intentos;

    /**
     * Devuelve quién autoriza ("admin" o "PIN de supervisor") o lanza AutorizacionRequerida
     * para que la pantalla pida el PIN.
     */
    public String autorizar(Autorizacion a, String motivo) {
        if (a != null && a.admin()) return "administrador";
        String hash = ajustes.getPinHash();
        if (hash == null) {
            throw new IllegalArgumentException(motivo + " Solo el administrador puede hacerlo"
                    + " (o configura un PIN de supervisor en Ajustes).");
        }
        String pin = a == null || a.pin() == null ? "" : a.pin().trim();
        if (pin.isEmpty()) {
            throw new AutorizacionRequerida(motivo + " Pide al administrador que escriba su PIN.");
        }
        if (intentos.estaBloqueado(INTENTOS)) {
            throw new IllegalArgumentException("Demasiados PIN equivocados. Espera 5 minutos.");
        }
        if (!encoder.matches(pin, hash)) {
            intentos.fallo(INTENTOS);
            throw new AutorizacionRequerida("PIN incorrecto. " + motivo);
        }
        intentos.exito(INTENTOS);
        return "PIN de supervisor";
    }

    /** Guarda un PIN nuevo de 4 a 8 dígitos (vacío = quitarlo). */
    public void cambiarPin(String pin) {
        String p = pin == null ? "" : pin.trim();
        if (p.isEmpty()) {
            ajustes.guardarPinHash(null);
            return;
        }
        if (!p.matches("\\d{4,8}")) {
            throw new IllegalArgumentException("El PIN debe tener de 4 a 8 números.");
        }
        ajustes.guardarPinHash(encoder.encode(p));
    }

    public boolean hayPin() {
        return ajustes.getPinHash() != null;
    }
}
