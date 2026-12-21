package com.durako.comandas.pago;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;

/** Conserva la respuesta de una operación para reintentar sin duplicar dinero ni pedidos. */
@Service
@RequiredArgsConstructor
public class OperacionService {
    private final JdbcTemplate jdbc;

    @Transactional
    public ResponseEntity<String> ejecutar(String clave, String contenido, Supplier<ResponseEntity<String>> accion) {
        if (clave == null || !clave.matches("[0-9a-fA-F-]{36}")) {
            throw new IllegalArgumentException("Actualiza la pantalla y vuelve a intentar la operación.");
        }
        try { UUID.fromString(clave); } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("La clave de la operación no es válida.");
        }
        String huella = huella(contenido);
        jdbc.update("insert ignore into operacion (clave, huella) values (?, ?)", clave, huella);
        var fila = jdbc.queryForMap("select huella, respuesta from operacion where clave = ? for update", clave);
        if (!huella.equals(fila.get("huella"))) {
            throw new IllegalArgumentException("La operación cambió. Recarga la pantalla antes de continuar.");
        }
        if (fila.get("respuesta") != null) {
            return ResponseEntity.ok().contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .header("Cache-Control", "no-store").body((String) fila.get("respuesta"));
        }
        ResponseEntity<String> respuesta = accion.get();
        if (respuesta.getStatusCode().is2xxSuccessful()) {
            jdbc.update("update operacion set respuesta = ? where clave = ?", respuesta.getBody(), clave);
        }
        return respuesta;
    }

    static String huella(String contenido) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenido.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("No se pudo identificar la operación.", e);
        }
    }
}
