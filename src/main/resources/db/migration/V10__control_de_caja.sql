-- =====================================================
-- V10: control del dinero y del delivery
--  - Cada pago guarda quién lo cobró, con cuánto pagó el cliente y el
--    número de operación de Yape, Plin o tarjeta.
--  - Descuentos y cortesías con su motivo.
--  - Quién anuló un pedido y quién lo autorizó.
--  - Delivery "en camino" con el nombre del repartidor.
--  - Apertura de caja con fondo inicial (el cierre vuelve a contar el efectivo).
-- =====================================================

ALTER TABLE pago
 ADD COLUMN usuario_id INT NULL,
 ADD COLUMN referencia VARCHAR(40) NULL,
 ADD COLUMN recibido DECIMAL(10,2) NULL,
 ADD CONSTRAINT fk_pago_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id);

-- Los pagos anteriores no guardaban quién cobró: se atribuyen a quien tomó el pedido.
UPDATE pago pg JOIN pedido p ON p.id = pg.pedido_id SET pg.usuario_id = p.usuario_id WHERE pg.usuario_id IS NULL;

CREATE INDEX idx_pago_usuario ON pago (usuario_id, creado_en);

ALTER TABLE pedido
 ADD COLUMN descuento DECIMAL(10,2) NOT NULL DEFAULT 0,
 ADD COLUMN descuento_motivo VARCHAR(120) NULL,
 ADD COLUMN descuento_por VARCHAR(40) NULL,
 ADD COLUMN repartidor VARCHAR(60) NULL,
 ADD COLUMN en_camino_en DATETIME NULL,
 ADD COLUMN anulado_por VARCHAR(40) NULL,
 ADD COLUMN autorizado_por VARCHAR(40) NULL,
 ADD COLUMN anulado_en DATETIME NULL,
 ADD CONSTRAINT ck_pedido_descuento CHECK (descuento >= 0);

-- Los teléfonos se guardan solo con números para encontrar al cliente frecuente.
UPDATE pedido SET telefono = REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(telefono, ' ', ''), '-', ''), '(', ''), ')', ''), '.', '')
 WHERE telefono IS NOT NULL;

-- Pedidos sin cobrar de días anteriores y búsqueda de clientes por teléfono.
CREATE INDEX idx_pedido_pagado ON pedido (pagado, estado, fecha);
CREATE INDEX idx_pedido_telefono ON pedido (telefono, id);

CREATE TABLE apertura_caja (
 fecha      DATE          PRIMARY KEY,
 fondo      DECIMAL(10,2) NOT NULL,
 usuario_id INT           NOT NULL,
 creado_en  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CONSTRAINT fk_apertura_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id),
 CONSTRAINT ck_apertura_fondo CHECK (fondo >= 0)
);

ALTER TABLE cierre_caja
 ADD COLUMN cobros_anteriores DECIMAL(10,2) NULL,
 ADD COLUMN descuentos DECIMAL(10,2) NULL,
 ADD COLUMN anulaciones BIGINT NULL;

-- Montos rápidos de delivery editables desde Ajustes.
INSERT IGNORE INTO ajuste (clave, valor) VALUES ('montos_delivery', '0,2,3,5');
