-- Las bebidas existentes esperan un conteo inicial; no se inventan existencias históricas.
ALTER TABLE producto ADD COLUMN stock INT NULL,
 ADD COLUMN stock_minimo INT NOT NULL DEFAULT 5,
 ADD COLUMN stock_revision BIGINT NOT NULL DEFAULT 0,
 ADD CONSTRAINT ck_producto_stock CHECK (stock IS NULL OR stock >= 0),
 ADD CONSTRAINT ck_producto_minimo CHECK (stock_minimo >= 0);
ALTER TABLE pedido_detalle ADD COLUMN stock_descontado INT NOT NULL DEFAULT 0,
 ADD CONSTRAINT ck_detalle_stock CHECK (stock_descontado >= 0 AND stock_descontado <= cantidad);
CREATE TABLE movimiento_stock (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 producto_id INT NOT NULL,
 pedido_id INT NULL,
 variacion INT NOT NULL,
 saldo INT NOT NULL,
 motivo VARCHAR(200) NOT NULL,
 usuario VARCHAR(40) NOT NULL,
 creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (producto_id) REFERENCES producto(id),
 FOREIGN KEY (pedido_id) REFERENCES pedido(id)
);
CREATE INDEX idx_stock_producto ON movimiento_stock(producto_id, id);
