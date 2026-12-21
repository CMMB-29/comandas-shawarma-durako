-- Operaciones repetibles y trazabilidad de caja.
CREATE TABLE operacion (
 clave VARCHAR(36) PRIMARY KEY, huella CHAR(64) NOT NULL,
 respuesta TEXT NULL, creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE movimiento_pedido (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, pedido_id INT NOT NULL,
 accion VARCHAR(40) NOT NULL, usuario VARCHAR(40) NOT NULL,
 detalle VARCHAR(255) NOT NULL, creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (pedido_id) REFERENCES pedido(id)
);
CREATE INDEX idx_movimiento_pedido ON movimiento_pedido(pedido_id, id);
CREATE TABLE devolucion (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, pago_id INT NOT NULL UNIQUE,
 pedido_id INT NOT NULL, monto DECIMAL(10,2) NOT NULL, metodo VARCHAR(10) NOT NULL,
 creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, confirmado_en DATETIME NULL,
 usuario VARCHAR(40) NULL,
 FOREIGN KEY (pedido_id) REFERENCES pedido(id), FOREIGN KEY (pago_id) REFERENCES pago(id),
 CONSTRAINT ck_devolucion_monto CHECK (monto > 0)
);
CREATE INDEX idx_pago_creado ON pago(creado_en);
CREATE INDEX idx_devolucion_confirmado ON devolucion(confirmado_en);
