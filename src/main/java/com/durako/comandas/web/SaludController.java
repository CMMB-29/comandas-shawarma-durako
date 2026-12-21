package com.durako.comandas.web;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Página de salud: "ok" si el sistema y la base de datos responden.
 * Sirve para un monitor externo (por ejemplo, para que el servidor gratuito no se duerma).
 */
@RestController
@RequiredArgsConstructor
public class SaludController {

    private final EntityManager em;

    @GetMapping("/salud")
    public ResponseEntity<String> salud() {
        try {
            em.createNativeQuery("SELECT 1").getSingleResult();
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body("ok");
        } catch (Exception e) {
            return ResponseEntity.status(503).cacheControl(CacheControl.noStore()).body("sin base de datos");
        }
    }
}
