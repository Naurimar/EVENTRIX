-- EVENTRIX: 10 categorías de servicios + paquetes de proveedores + paquetes elegidos en un evento
-- Las categorías 01 a 04 son una propuesta: puedes cambiar los nombres con un UPDATE.

CREATE TABLE IF NOT EXISTS categoria_servicio (
  id_categoria INT NOT NULL AUTO_INCREMENT,
  codigo       CHAR(2)      NOT NULL,
  nombre       VARCHAR(80)  NOT NULL,
  descripcion  VARCHAR(255) DEFAULT NULL,
  activa       TINYINT(1)   NOT NULL DEFAULT 1,
  PRIMARY KEY (id_categoria),
  UNIQUE KEY uk_categoria_codigo (codigo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO categoria_servicio (codigo, nombre, descripcion) VALUES
('01','Espacios y salones','Salones, fincas, terrazas, hoteles y lugares para realizar el evento.'),
('02','Catering y banquetes','Comida, bebidas, estaciones de alimentos y servicio de banquete.'),
('03','Decoración y ambientación','Montajes, flores, globos, iluminación decorativa y temáticas.'),
('04','Música y artistas','DJ, orquestas, bandas, solistas y presentaciones en vivo.'),
('05','Fotografía y video','Fotografía profesional, videos, cobertura de eventos y cabinas fotográficas.'),
('06','Sonido e iluminación','Parlantes, micrófonos, luces, pantallas y equipos audiovisuales.'),
('07','Repostería y mesas dulces','Tortas, cupcakes, postres, dulces y mesas de postres.'),
('08','Animación y entretenimiento','Recreadores, animadores, maestros de ceremonia y actividades.'),
('09','Personal y logística','Meseros, auxiliares, personal de montaje, coordinación y apoyo logístico.'),
('10','Mobiliario y alquiler de equipos','Mesas, sillas, carpas, mantelería y mobiliario para eventos.');

CREATE TABLE IF NOT EXISTS paquete (
  id_paquete     INT NOT NULL AUTO_INCREMENT,
  id_usuario     INT NOT NULL,                 -- proveedor dueño del paquete
  id_categoria   INT NOT NULL,
  nombre         VARCHAR(120) NOT NULL,
  descripcion    VARCHAR(1000) DEFAULT NULL,
  incluye        VARCHAR(1000) DEFAULT NULL,   -- qué incluye, separado por saltos de línea
  precio         DECIMAL(12,2) NOT NULL,
  tipo_cobro     VARCHAR(20)  NOT NULL DEFAULT 'EVENTO',   -- EVENTO | PERSONA | HORA
  estado         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVO',   -- ACTIVO | INACTIVO
  fecha_creacion TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_paquete),
  KEY idx_paquete_categoria (id_categoria, estado),
  KEY idx_paquete_usuario (id_usuario),
  CONSTRAINT fk_paquete_usuario   FOREIGN KEY (id_usuario)   REFERENCES usuario (id_usuario),
  CONSTRAINT fk_paquete_categoria FOREIGN KEY (id_categoria) REFERENCES categoria_servicio (id_categoria),
  CONSTRAINT chk_paquete_precio CHECK (precio >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS evento_paquete (
  id_evento_paquete INT NOT NULL AUTO_INCREMENT,
  id_evento      INT NOT NULL,
  id_paquete     INT NOT NULL,
  cantidad       INT NOT NULL DEFAULT 1,
  precio_unitario DECIMAL(12,2) NOT NULL,      -- precio guardado al momento de elegir
  estado         VARCHAR(20) NOT NULL DEFAULT 'SOLICITADO',  -- SOLICITADO | CONFIRMADO | RECHAZADO
  fecha_creacion TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_evento_paquete),
  UNIQUE KEY uk_evento_paquete (id_evento, id_paquete),
  CONSTRAINT fk_evpaq_evento  FOREIGN KEY (id_evento)  REFERENCES evento (id_evento),
  CONSTRAINT fk_evpaq_paquete FOREIGN KEY (id_paquete) REFERENCES paquete (id_paquete),
  CONSTRAINT chk_evpaq_cantidad CHECK (cantidad >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
