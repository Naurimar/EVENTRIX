-- =====================================================================
-- EVENTRIX - Servicios, paquetes prediseñados y solicitudes por servicio
-- Se apoya en tablas que YA existen: usuario, perfil_proveedor, evento, tipo_servicio.
-- Solo AGREGA tablas nuevas. No modifica ni borra tus datos.
-- =====================================================================

-- (Solo si ya habías ejecutado el V12 anterior: borra SUS 3 tablas de prueba.
--  Si no lo ejecutaste, estas 3 líneas no hacen nada.)
DROP TABLE IF EXISTS evento_paquete;
DROP TABLE IF EXISTS paquete;
DROP TABLE IF EXISTS categoria_servicio;

-- 1) Las 10 categorías van en tu tabla existente tipo_servicio
INSERT IGNORE INTO tipo_servicio (nombre_tipo, descripcion) VALUES
('Lugares y espacios',          'Salones, fincas, jardines, terrazas y lugares para el evento.'),
('Decoración y ambientación',   'Montajes, flores, globos, iluminación decorativa y temáticas.'),
('Música y DJ',                 'DJ, orquestas, bandas, solistas y presentaciones en vivo.'),
('Catering y alimentación',     'Comida, bebidas, estaciones de alimentos y servicio de banquete.'),
('Fotografía y videografía',    'Fotografía profesional, videos, cobertura de eventos y cabinas fotográficas.'),
('Sonido e iluminación',        'Parlantes, micrófonos, luces, pantallas y equipos audiovisuales.'),
('Repostería y mesas dulces',   'Tortas, cupcakes, postres, dulces y mesas de postres.'),
('Animación y entretenimiento', 'Recreadores, animadores, maestros de ceremonia y actividades.'),
('Personal y logística',        'Meseros, auxiliares, personal de montaje, coordinación y apoyo logístico.'),
('Mobiliario y alquiler de equipos', 'Mesas, sillas, carpas, mantelería y mobiliario para eventos.');

-- 2) Categorías que atiende cada proveedor (uno o varias)
CREATE TABLE IF NOT EXISTS proveedor_categoria (
  id_usuario INT NOT NULL,
  id_tipo    INT NOT NULL,
  PRIMARY KEY (id_usuario, id_tipo),
  CONSTRAINT fk_provcat_usuario FOREIGN KEY (id_usuario) REFERENCES usuario (id_usuario),
  CONSTRAINT fk_provcat_tipo    FOREIGN KEY (id_tipo)    REFERENCES tipo_servicio (id_tipo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 3) Servicios que ofrece cada proveedor
CREATE TABLE IF NOT EXISTS servicio (
  id_servicio  INT NOT NULL AUTO_INCREMENT,
  id_usuario   INT NOT NULL,                      -- proveedor responsable
  id_tipo      INT NOT NULL,                      -- categoría
  nombre       VARCHAR(120)  NOT NULL,
  descripcion  VARCHAR(1000) DEFAULT NULL,
  precio       DECIMAL(12,2) NOT NULL,
  tipo_cobro   VARCHAR(20)   NOT NULL DEFAULT 'EVENTO',   -- EVENTO | PERSONA | HORA
  imagen_url   VARCHAR(500)  DEFAULT NULL,
  disponible   TINYINT(1)    NOT NULL DEFAULT 1,
  activo       TINYINT(1)    NOT NULL DEFAULT 1,
  fecha_creacion TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_servicio),
  KEY idx_servicio_tipo (id_tipo, activo, disponible),
  KEY idx_servicio_usuario (id_usuario),
  CONSTRAINT fk_servicio_usuario FOREIGN KEY (id_usuario) REFERENCES usuario (id_usuario),
  CONSTRAINT fk_servicio_tipo    FOREIGN KEY (id_tipo)    REFERENCES tipo_servicio (id_tipo),
  CONSTRAINT chk_servicio_precio CHECK (precio >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 4) Paquetes prediseñados (los crea el administrador)
CREATE TABLE IF NOT EXISTS paquete_plantilla (
  id_plantilla INT NOT NULL AUTO_INCREMENT,
  nombre       VARCHAR(120) NOT NULL,
  tipo_evento  VARCHAR(60)  DEFAULT NULL,         -- Boda, Cumpleaños, Grado...
  descripcion  VARCHAR(500) DEFAULT NULL,
  activo       TINYINT(1)   NOT NULL DEFAULT 1,
  PRIMARY KEY (id_plantilla)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS paquete_plantilla_item (
  id_item      INT NOT NULL AUTO_INCREMENT,
  id_plantilla INT NOT NULL,
  id_tipo      INT NOT NULL,                      -- categoría del servicio
  obligatorio  TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (id_item),
  UNIQUE KEY uk_plantilla_tipo (id_plantilla, id_tipo),
  CONSTRAINT fk_ppi_plantilla FOREIGN KEY (id_plantilla) REFERENCES paquete_plantilla (id_plantilla) ON DELETE CASCADE,
  CONSTRAINT fk_ppi_tipo      FOREIGN KEY (id_tipo)      REFERENCES tipo_servicio (id_tipo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 5) Solicitud INDEPENDIENTE por servicio (cada proveedor responde la suya)
CREATE TABLE IF NOT EXISTS solicitud_servicio (
  id_solicitud   INT NOT NULL AUTO_INCREMENT,
  id_evento      INT NOT NULL,
  id_servicio    INT NOT NULL,
  id_plantilla   INT DEFAULT NULL,                -- si vino de un paquete prediseñado
  cantidad       INT NOT NULL DEFAULT 1,
  fecha_servicio DATE NOT NULL,
  hora_inicio    TIME DEFAULT NULL,
  precio_unitario DECIMAL(12,2) NOT NULL,         -- precio al momento de solicitar
  estado         VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
                 -- PENDIENTE | CONFIRMADA | RECHAZADA | CANCELADA | EN_EJECUCION | FINALIZADA
  motivo         VARCHAR(300) DEFAULT NULL,       -- motivo de rechazo o cancelación
  calificacion   TINYINT DEFAULT NULL,
  comentario     VARCHAR(500) DEFAULT NULL,
  fecha_creacion TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  fecha_actualizacion TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_solicitud),
  KEY idx_sol_evento (id_evento),
  KEY idx_sol_servicio_fecha (id_servicio, fecha_servicio, estado),
  CONSTRAINT fk_sol_evento   FOREIGN KEY (id_evento)   REFERENCES evento (id_evento),
  CONSTRAINT fk_sol_servicio FOREIGN KEY (id_servicio) REFERENCES servicio (id_servicio),
  CONSTRAINT fk_sol_plantilla FOREIGN KEY (id_plantilla) REFERENCES paquete_plantilla (id_plantilla) ON DELETE SET NULL,
  CONSTRAINT chk_sol_cantidad CHECK (cantidad >= 1),
  CONSTRAINT chk_sol_calif CHECK (calificacion IS NULL OR (calificacion BETWEEN 1 AND 5))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
