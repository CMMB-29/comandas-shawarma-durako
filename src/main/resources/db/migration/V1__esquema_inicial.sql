-- =====================================================
-- BD_DURAKO - Esquema completo
-- Ubicación: src/main/resources/db/migration/V1__esquema_inicial.sql
--
-- Flyway lo ejecuta solo la primera vez que arranca la app con la base vacía.
-- IMPORTANTE: una vez que el sistema esté en uso real, NO se edita este archivo.
-- Cualquier cambio futuro va en un archivo nuevo: V3__..., V4__..., etc.
-- =====================================================

-- Personas que usan el sistema
CREATE TABLE usuario (
    id             INT AUTO_INCREMENT PRIMARY KEY,
    nombre         VARCHAR(80)  NOT NULL,
    username       VARCHAR(40)  NOT NULL UNIQUE,
    password_hash  VARCHAR(100) NOT NULL,
    rol            VARCHAR(10)  NOT NULL,          -- ADMIN, CAJA, COCINA
    activo         BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Ajustes del negocio (clave = valor): teléfono, costo de delivery, tiempos de cocina...
CREATE TABLE ajuste (
    clave  VARCHAR(40)  PRIMARY KEY,
    valor  VARCHAR(255) NOT NULL
);

-- Todo lo que se vende o se elige: shawarmas, bebidas, adicionales y cremas/salsas
CREATE TABLE producto (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    tipo         VARCHAR(10)   NOT NULL,           -- SHAWARMA, BEBIDA, ADICIONAL, SALSA
    nombre       VARCHAR(60)   NOT NULL,
    descripcion  VARCHAR(255)  NULL,               -- lo que lleva, separado por comas
    precio       DECIMAL(8,2)  NOT NULL DEFAULT 0, -- en salsas: 0 = gratis
    disponible   BOOLEAN       NOT NULL DEFAULT TRUE,   -- FALSE = agotado por hoy
    activo       BOOLEAN       NOT NULL DEFAULT TRUE,   -- FALSE = ya no está en la carta
    orden        INT           NOT NULL DEFAULT 0,
    CONSTRAINT ck_producto_precio CHECK (precio >= 0)
);

CREATE INDEX idx_producto_tipo ON producto (tipo, activo, orden);

-- Un pedido (comanda). numero = número del día (#1, #2...), se reinicia cada día
CREATE TABLE pedido (
    id              INT AUTO_INCREMENT PRIMARY KEY,
    fecha           DATE          NOT NULL,
    numero          INT           NOT NULL,
    tipo            VARCHAR(10)   NOT NULL,        -- AQUI, LLEVAR, DELIVERY
    cliente         VARCHAR(80)   NULL,
    telefono        VARCHAR(20)   NULL,
    direccion       VARCHAR(200)  NULL,
    nota            VARCHAR(200)  NULL,
    costo_delivery  DECIMAL(8,2)  NOT NULL DEFAULT 0,
    subtotal        DECIMAL(10,2) NOT NULL DEFAULT 0,
    total           DECIMAL(10,2) NOT NULL DEFAULT 0,
    estado          VARCHAR(12)   NOT NULL,        -- PENDIENTE, PREPARANDO, LISTO, ENTREGADO, ANULADO
    pagado          BOOLEAN       NOT NULL DEFAULT FALSE,
    motivo_anulado  VARCHAR(200)  NULL,
    usuario_id      INT           NOT NULL,
    creado_en       DATETIME      NOT NULL,
    preparando_en   DATETIME      NULL,
    listo_en        DATETIME      NULL,
    entregado_en    DATETIME      NULL,
    CONSTRAINT fk_pedido_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    CONSTRAINT uq_pedido_numero UNIQUE (fecha, numero),
    CONSTRAINT ck_pedido_montos CHECK (costo_delivery >= 0 AND subtotal >= 0 AND total >= 0)
);

CREATE INDEX idx_pedido_estado ON pedido (estado, creado_en);

-- Cada línea del pedido: "2 × Clásico" o "1 × Maracuyá"
CREATE TABLE pedido_detalle (
    id               INT AUTO_INCREMENT PRIMARY KEY,
    pedido_id        INT           NOT NULL,
    producto_id      INT           NOT NULL,
    nombre           VARCHAR(60)   NOT NULL,       -- el nombre al momento de vender
    tipo             VARCHAR(10)   NOT NULL,       -- SHAWARMA o BEBIDA
    cantidad         INT           NOT NULL,
    precio_unitario  DECIMAL(8,2)  NOT NULL,       -- precio + adicionales, por unidad
    subtotal         DECIMAL(10,2) NOT NULL,
    sin              VARCHAR(255)  NULL,           -- lo que se quita: "lechuga, papas al hilo"
    nota             VARCHAR(150)  NULL,
    hecho            BOOLEAN       NOT NULL DEFAULT FALSE,  -- la cocina lo marcó como hecho
    CONSTRAINT fk_detalle_pedido   FOREIGN KEY (pedido_id)   REFERENCES pedido(id),
    CONSTRAINT fk_detalle_producto FOREIGN KEY (producto_id) REFERENCES producto(id),
    CONSTRAINT ck_detalle_cantidad CHECK (cantidad > 0)
);

-- Cremas/salsas y adicionales elegidos para una línea (por unidad)
CREATE TABLE detalle_extra (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    detalle_id   INT          NOT NULL,
    producto_id  INT          NOT NULL,
    tipo         VARCHAR(10)  NOT NULL,            -- ADICIONAL o SALSA
    nombre       VARCHAR(60)  NOT NULL,
    precio       DECIMAL(8,2) NOT NULL DEFAULT 0,
    CONSTRAINT fk_extra_detalle  FOREIGN KEY (detalle_id)  REFERENCES pedido_detalle(id),
    CONSTRAINT fk_extra_producto FOREIGN KEY (producto_id) REFERENCES producto(id)
);

-- Pagos de un pedido (puede pagarse en partes: mitad Yape, mitad efectivo)
CREATE TABLE pago (
    id         INT AUTO_INCREMENT PRIMARY KEY,
    pedido_id  INT           NOT NULL,
    monto      DECIMAL(10,2) NOT NULL,
    metodo     VARCHAR(10)   NOT NULL,             -- EFECTIVO, YAPE, PLIN, TARJETA
    creado_en  DATETIME      NOT NULL,
    CONSTRAINT fk_pago_pedido FOREIGN KEY (pedido_id) REFERENCES pedido(id),
    CONSTRAINT ck_pago_monto CHECK (monto > 0)
);

-- Gastos pagados con dinero de la caja (gas, insumos, movilidad...)
CREATE TABLE gasto (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    fecha        DATE          NOT NULL,
    descripcion  VARCHAR(120)  NOT NULL,
    monto        DECIMAL(10,2) NOT NULL,
    usuario_id   INT           NOT NULL,
    creado_en    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_gasto_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    CONSTRAINT ck_gasto_monto CHECK (monto > 0)
);

CREATE INDEX idx_gasto_fecha ON gasto (fecha);

-- Un cierre por día: lo que debería haber en efectivo vs. lo que se contó
CREATE TABLE cierre_caja (
    id               INT AUTO_INCREMENT PRIMARY KEY,
    fecha            DATE          NOT NULL UNIQUE,
    fondo_inicial    DECIMAL(10,2) NOT NULL DEFAULT 0,
    ventas_efectivo  DECIMAL(10,2) NOT NULL DEFAULT 0,
    ventas_digitales DECIMAL(10,2) NOT NULL DEFAULT 0,   -- Yape, Plin y tarjeta
    gastos           DECIMAL(10,2) NOT NULL DEFAULT 0,
    esperado         DECIMAL(10,2) NOT NULL,             -- fondo + efectivo - gastos
    contado          DECIMAL(10,2) NOT NULL,
    diferencia       DECIMAL(10,2) NOT NULL,             -- contado - esperado
    observacion      VARCHAR(255)  NULL,
    usuario_id       INT           NOT NULL,
    cerrado_en       DATETIME      NOT NULL,
    CONSTRAINT fk_cierre_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    CONSTRAINT ck_cierre_montos CHECK (fondo_inicial >= 0 AND contado >= 0)
);
