-- Las correcciones se controlan por revisión y admiten devoluciones parciales sucesivas.
ALTER TABLE pedido ADD COLUMN revision BIGINT NOT NULL DEFAULT 0,
 ADD COLUMN revision_cocina BIGINT NOT NULL DEFAULT 0,
 ADD COLUMN cambio_cocina VARCHAR(255) NULL,
 ADD COLUMN cambiado_en DATETIME NULL;
CREATE INDEX idx_devolucion_pago ON devolucion(pago_id);
ALTER TABLE devolucion DROP INDEX pago_id;
