-- V28: pago grupal. El cliente paga de una vez varios servicios (de varios proveedores) de un mismo evento;
-- la plataforma cobra una sola vez y luego transfiere a cada proveedor su parte menos la comision. SEGURO DE REPETIR.
SET NAMES utf8mb4;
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

CREATE TABLE IF NOT EXISTS pago_grupo (
  id_grupo              INT NOT NULL AUTO_INCREMENT,
  id_cliente            INT NOT NULL,
  monto_total           DECIMAL(12,2) NOT NULL,
  moneda                CHAR(3) NOT NULL,
  monto_pasarela        BIGINT NOT NULL,
  medio_pago            VARCHAR(20) NOT NULL DEFAULT 'TARJETA',
  estado                VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
  stripe_session_id     VARCHAR(120) DEFAULT NULL,
  stripe_payment_intent VARCHAR(120) DEFAULT NULL,
  stripe_charge         VARCHAR(120) DEFAULT NULL,
  expira_en             DATETIME DEFAULT NULL,
  creado_en             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  confirmado_en         DATETIME DEFAULT NULL,
  PRIMARY KEY (id_grupo),
  UNIQUE KEY uq_pago_grupo_session (stripe_session_id),
  KEY idx_pago_grupo_cliente (id_cliente, estado)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CALL evx_agregar_columna('pago_servicio', 'id_grupo',           'INT DEFAULT NULL');
CALL evx_agregar_columna('pago_servicio', 'stripe_transfer_id', 'VARCHAR(80) DEFAULT NULL');
SET @existe := (SELECT COUNT(*) FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pago_servicio' AND INDEX_NAME = 'idx_pago_servicio_grupo');
SET @sql := IF(@existe = 0, 'ALTER TABLE pago_servicio ADD KEY idx_pago_servicio_grupo (id_grupo)', 'SELECT 1');
PREPARE st FROM @sql; EXECUTE st; DEALLOCATE PREPARE st;
DROP PROCEDURE IF EXISTS evx_agregar_columna;
