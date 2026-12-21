-- Un contador por día evita bloqueos de rango al crear pedidos simultáneos.
CREATE TABLE contador_pedido (
 fecha DATE PRIMARY KEY,
 numero INT NOT NULL,
 CONSTRAINT ck_contador_numero CHECK (numero > 0)
);
INSERT INTO contador_pedido(fecha, numero) SELECT fecha, MAX(numero) FROM pedido GROUP BY fecha;
