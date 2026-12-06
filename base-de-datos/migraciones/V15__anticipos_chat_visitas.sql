-- =====================================================================
-- EVENTRIX V15: ubicacion del evento, anticipo por servicio, chat privado,
-- visitas y fotos/videos privados.
-- Ejecutar DESPUES de V13 y V14. Respaldar MySQL antes.
-- SEGURO DE REPETIR: cada columna/tabla se crea solo si no existe.
-- No elimina ni modifica datos existentes.
-- =====================================================================
DROP PROCEDURE IF EXISTS evx_agregar_columna;
DELIMITER $$
CREATE PROCEDURE evx_agregar_columna(IN p_tabla VARCHAR(64), IN p_columna VARCHAR(64), IN p_definicion VARCHAR(255))
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_tabla AND COLUMN_NAME = p_columna) THEN
    SET @sql = CONCAT('ALTER TABLE `', p_tabla, '` ADD COLUMN `', p_columna, '` ', p_definicion);
    PREPARE st FROM @sql; EXECUTE st; DEALLOCATE PREPARE st;
  END IF;
END$$
DELIMITER ;

-- 1) Ubicacion del evento (la escribe el cliente al crearlo)
CALL evx_agregar_columna('evento', 'ubicacion', 'VARCHAR(200) DEFAULT NULL');

-- 2) Anticipo que exige cada proveedor por servicio: PORCENTAJE (1-100) o VALOR (monto fijo)
CALL evx_agregar_columna('servicio', 'anticipo_tipo',  "VARCHAR(12) NOT NULL DEFAULT 'PORCENTAJE'");
CALL evx_agregar_columna('servicio', 'anticipo_valor', 'DECIMAL(12,2) NOT NULL DEFAULT 30.00');

-- 3) Anticipo calculado y estado de desbloqueo por reserva
CALL evx_agregar_columna('solicitud_servicio', 'anticipo_requerido',      'DECIMAL(12,2) DEFAULT NULL');
CALL evx_agregar_columna('solicitud_servicio', 'anticipo_completado',     'TINYINT(1) NOT NULL DEFAULT 0');
CALL evx_agregar_columna('solicitud_servicio', 'anticipo_completado_en',  'DATETIME DEFAULT NULL');

-- 4) Fotos y videos del servicio. privado=1 solo se ve con el anticipo completado
CREATE TABLE IF NOT EXISTS servicio_media (
  id_media    INT NOT NULL AUTO_INCREMENT,
  id_servicio INT NOT NULL,
  tipo        VARCHAR(10)  NOT NULL DEFAULT 'FOTO',
  url         VARCHAR(500) NOT NULL,
  descripcion VARCHAR(200) DEFAULT NULL,
  privado     TINYINT(1)   NOT NULL DEFAULT 0,
  creado_en   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_media),
  KEY idx_media_servicio (id_servicio, privado),
  CONSTRAINT fk_media_servicio FOREIGN KEY (id_servicio) REFERENCES servicio(id_servicio) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 5) Chat privado cliente <-> proveedor por reserva
CREATE TABLE IF NOT EXISTS mensaje_reserva (
  id_mensaje   BIGINT NOT NULL AUTO_INCREMENT,
  id_solicitud INT NOT NULL,
  id_emisor    INT NOT NULL,
  texto        VARCHAR(1000) NOT NULL,
  leido        TINYINT(1) NOT NULL DEFAULT 0,
  creado_en    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_mensaje),
  KEY idx_mensaje_solicitud (id_solicitud, creado_en),
  CONSTRAINT fk_mensaje_solicitud FOREIGN KEY (id_solicitud) REFERENCES solicitud_servicio(id_solicitud),
  CONSTRAINT fk_mensaje_emisor    FOREIGN KEY (id_emisor)    REFERENCES usuario(id_usuario)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 6) Visitas: las solicita o programa el cliente o el proveedor
CREATE TABLE IF NOT EXISTS visita_reserva (
  id_visita      BIGINT NOT NULL AUTO_INCREMENT,
  id_solicitud   INT NOT NULL,
  solicitada_por INT NOT NULL,
  fecha_hora     DATETIME NOT NULL,
  nota           VARCHAR(300) DEFAULT NULL,
  estado         VARCHAR(20) NOT NULL DEFAULT 'SOLICITADA',
  motivo         VARCHAR(300) DEFAULT NULL,
  creado_en      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_visita),
  KEY idx_visita_solicitud (id_solicitud, estado),
  CONSTRAINT fk_visita_solicitud FOREIGN KEY (id_solicitud) REFERENCES solicitud_servicio(id_solicitud),
  CONSTRAINT fk_visita_usuario   FOREIGN KEY (solicitada_por) REFERENCES usuario(id_usuario)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

DROP PROCEDURE IF EXISTS evx_agregar_columna;
