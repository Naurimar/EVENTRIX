-- V29: plazos de respuesta, respuesta a cancelaciones y cambio de fecha de una reserva. SEGURO DE REPETIR.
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

-- Plazo que tiene el proveedor para aceptar o rechazar una solicitud nueva.
CALL evx_agregar_columna('solicitud_servicio', 'limite_respuesta', 'DATETIME NULL');
CALL evx_agregar_columna('solicitud_servicio', 'aviso_limite', 'TINYINT(1) NOT NULL DEFAULT 0');

-- Cancelación: plazo para responder y razón cuando se rechaza.
CALL evx_agregar_columna('solicitud_servicio', 'cancelacion_limite', 'DATETIME NULL');
CALL evx_agregar_columna('solicitud_servicio', 'cancelacion_respuesta', 'VARCHAR(300) NULL');

-- Cambio de fecha pedido por el cliente.
CALL evx_agregar_columna('solicitud_servicio', 'cambio_fecha_estado', 'VARCHAR(12) NULL');
CALL evx_agregar_columna('solicitud_servicio', 'cambio_fecha_nueva', 'DATE NULL');
CALL evx_agregar_columna('solicitud_servicio', 'cambio_fecha_motivo', 'VARCHAR(300) NULL');
CALL evx_agregar_columna('solicitud_servicio', 'cambio_fecha_respuesta', 'VARCHAR(300) NULL');
CALL evx_agregar_columna('solicitud_servicio', 'cambio_fecha_limite', 'DATETIME NULL');

DROP PROCEDURE IF EXISTS evx_agregar_columna;

-- Las solicitudes pendientes que ya existían reciben un plazo nuevo de 48 horas.
UPDATE solicitud_servicio SET limite_respuesta = DATE_ADD(NOW(), INTERVAL 48 HOUR)
WHERE estado = 'PENDIENTE' AND limite_respuesta IS NULL;
