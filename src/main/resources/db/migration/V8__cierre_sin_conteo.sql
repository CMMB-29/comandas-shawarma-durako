-- El cierre guarda los movimientos del día sin exigir un conteo físico del efectivo.
-- Los cierres anteriores conservan su conteo y su diferencia originales.
ALTER TABLE cierre_caja
 MODIFY COLUMN contado DECIMAL(10,2) NULL,
 MODIFY COLUMN diferencia DECIMAL(10,2) NULL;
