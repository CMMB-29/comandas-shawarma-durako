-- =====================================================
-- BD_DURAKO - V2: carta inicial (tal como está en la carta impresa)
-- Todo se puede cambiar después desde el sistema: Admin > Carta.
-- En "descripcion" va lo que lleva cada shawarma, separado por comas:
-- la caja lo usa para marcar "sin lechuga", "sin papas al hilo", etc.
-- =====================================================

INSERT INTO producto (tipo, nombre, descripcion, precio, orden) VALUES
('SHAWARMA', 'Clásico',    'Tortilla árabe, lechuga, papas al hilo, porción de pollo', 15.00, 1),
('SHAWARMA', 'Hawaiano',   'Tortilla árabe, lechuga, papas al hilo, porción de pollo, piña', 16.00, 2),
('SHAWARMA', 'Choriwarma', 'Tortilla árabe, lechuga, papas al hilo, porción de pollo, chorizo parrillero, queso', 18.00, 3),
('SHAWARMA', 'Carne',      'Tortilla árabe, lechuga, papas al hilo, porción de carne', 19.00, 4),
('SHAWARMA', 'A lo Pobre', 'Tortilla árabe, lechuga, papas al hilo, porción de pollo, huevo frito, plátano frito', 18.00, 5),
('SHAWARMA', 'Royal',      'Tortilla árabe, lechuga, papas al hilo, porción de pollo, huevo frito, queso', 17.00, 6),
('SHAWARMA', 'Mixto',      'Tortilla árabe, lechuga, papas al hilo, porción de pollo, porción de carne', 18.00, 7),
('SHAWARMA', 'Perucho',    'Tortilla árabe, lechuga, papas al hilo, porción de pollo, tocino ahumado, queso', 17.00, 8),
('SHAWARMA', 'El Durako',  'Tortilla árabe, lechuga, papas al hilo, porción de pollo, porción de carne, piña, queso, tocino', 20.00, 9);

-- Cremas y salsas: gratis (precio 0). Si alguna se cobra, se le pone precio desde el sistema.
INSERT INTO producto (tipo, nombre, precio, orden) VALUES
('SALSA', 'Mayonesa',             0, 1),
('SALSA', 'Ketchup',              0, 2),
('SALSA', 'Mostaza',              0, 3),
('SALSA', 'Crema de ajo',         0, 4),
('SALSA', 'BBQ',                  0, 5),
('SALSA', 'Limón',                0, 6),
('SALSA', 'Ahumada poco picante', 0, 7);

INSERT INTO producto (tipo, nombre, precio, orden) VALUES
('ADICIONAL', 'Chorizo parrillero', 3.00, 1),
('ADICIONAL', 'Carne',              5.00, 2),
('ADICIONAL', 'Tocino ahumado',     2.50, 3),
('ADICIONAL', 'Huevo frito',        2.50, 4),
('ADICIONAL', 'Queso',              2.50, 5),
('ADICIONAL', 'Piña',               2.00, 6),
('ADICIONAL', 'Plátano frito',      3.00, 7);

-- La carta impresa no tiene el precio del maracuyá: queda como "agotado"
-- hasta que se le ponga precio en Admin > Carta > Bebidas.
INSERT INTO producto (tipo, nombre, precio, disponible, orden) VALUES
('BEBIDA', 'Maracuyá', 0, FALSE, 1);

INSERT INTO ajuste (clave, valor) VALUES
('nombre_negocio',  'Shawarma Durako'),
('telefono',        '994 221 280'),
('costo_delivery',  '0.00'),
('minutos_atencion', '8'),
('minutos_demora',   '15'),
('mensaje_ticket',  '¡Gracias por elegir Durako! Clase en el sabor, calle en el origen.');
