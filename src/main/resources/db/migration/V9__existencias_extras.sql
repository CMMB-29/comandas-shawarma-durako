-- Los extras de pedidos previos nunca descontaron porciones.
ALTER TABLE detalle_extra ADD COLUMN stock_descontado INT NOT NULL DEFAULT 0,
 ADD CONSTRAINT ck_extra_stock CHECK (stock_descontado >= 0);
