-- El comprobante conserva los datos al cerrar; los cierres antiguos mantienen solo sus importes conocidos.
ALTER TABLE cierre_caja
 ADD COLUMN pedidos_cobrados BIGINT NULL,
 ADD COLUMN total_vendido DECIMAL(10,2) NULL,
 ADD COLUMN ventas_yape DECIMAL(10,2) NULL,
 ADD COLUMN ventas_plin DECIMAL(10,2) NULL,
 ADD COLUMN ventas_tarjeta DECIMAL(10,2) NULL,
 ADD COLUMN devoluciones_pendientes DECIMAL(10,2) NULL;
