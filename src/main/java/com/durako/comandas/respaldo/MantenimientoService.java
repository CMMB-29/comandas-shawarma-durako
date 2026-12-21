package com.durako.comandas.respaldo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Limpieza de cada madrugada: las respuestas guardadas para reintentos (tabla operacion)
 * solo sirven unos minutos; se borran las de más de 7 días para que la tabla no crezca sin fin.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MantenimientoService {

    static final int DIAS_OPERACIONES = 7;

    private final JdbcTemplate jdbc;

    @Scheduled(cron = "${mantenimiento.cron:0 15 4 * * *}", zone = "${respaldo.zona:America/Lima}")
    public void limpiar() {
        try {
            int n = limpiarOperaciones();
            if (n > 0) log.info("Mantenimiento: {} operaciones antiguas borradas", n);
        } catch (Exception e) {
            log.warn("No se pudo hacer la limpieza nocturna", e);
        }
    }

    public int limpiarOperaciones() {
        return jdbc.update("delete from operacion where creado_en < (now() - interval " + DIAS_OPERACIONES + " day)");
    }
}
