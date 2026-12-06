-- =====================================================================
-- EVENTRIX V16: cuenta bancaria del administrador, historial de movimientos
-- financieros y campo "Incluye" de los servicios.
-- Ejecutar DESPUES de V15. Respaldar MySQL antes. SEGURO DE REPETIR.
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

-- 1) "Incluye": una caracteristica por linea (la escribe el proveedor)
CALL evx_agregar_columna('servicio', 'incluye', 'VARCHAR(1000) DEFAULT NULL');

-- 2) Cuenta bancaria receptora de EVENTRIX (la registra el administrador).
--    Si no hay ninguna activa, el sistema usa las variables de entorno como respaldo.
CREATE TABLE IF NOT EXISTS cuenta_receptora (
  id_cuenta        INT NOT NULL AUTO_INCREMENT,
  banco            VARCHAR(80)  NOT NULL,
  titular          VARCHAR(120) NOT NULL,
  tipo_cuenta      VARCHAR(20)  NOT NULL DEFAULT 'AHORROS',
  numero_cuenta    VARCHAR(30)  NOT NULL,
  identificacion   VARCHAR(20)  NOT NULL,
  activa           TINYINT(1)   NOT NULL DEFAULT 1,
  actualizado_por  INT DEFAULT NULL,
  actualizado_en   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_cuenta),
  KEY idx_cuenta_activa (activa),
  CONSTRAINT fk_cuenta_admin FOREIGN KEY (actualizado_por) REFERENCES usuario(id_usuario)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 3) Historial de movimientos financieros (auditoria). Solo se agregan filas, nunca se editan.
CREATE TABLE IF NOT EXISTS movimiento_financiero (
  id_movimiento     BIGINT NOT NULL AUTO_INCREMENT,
  tipo              VARCHAR(30) NOT NULL,
  -- COMPROBANTE_CARGADO | PAGO_APROBADO | PAGO_RECHAZADO | TRANSFERENCIA_PROVEEDOR | CUENTA_ACTUALIZADA
  id_solicitud      INT DEFAULT NULL,
  id_pago_servicio  INT DEFAULT NULL,
  id_transferencia  BIGINT DEFAULT NULL,
  id_proveedor      INT DEFAULT NULL,
  id_cliente        INT DEFAULT NULL,
  monto             DECIMAL(12,2) DEFAULT NULL,
  detalle           VARCHAR(500) DEFAULT NULL,
  id_usuario        INT DEFAULT NULL,
  creado_en         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_movimiento),
  KEY idx_mov_fecha (creado_en),
  KEY idx_mov_tipo (tipo),
  KEY idx_mov_solicitud (id_solicitud),
  KEY idx_mov_proveedor (id_proveedor)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 4) Historial inicial a partir de lo que ya existe (solo si la tabla esta vacia)
INSERT INTO movimiento_financiero (tipo, id_solicitud, id_pago_servicio, id_proveedor, id_cliente, monto, detalle, id_usuario, creado_en)
SELECT 'COMPROBANTE_CARGADO', p.id_solicitud, p.id_pago_servicio, s.id_usuario, e.id_usuario, p.monto,
       'Historial inicial: comprobante cargado', NULL, p.fecha_creacion
FROM pago_servicio p
JOIN solicitud_servicio sl ON sl.id_solicitud = p.id_solicitud
JOIN servicio s ON s.id_servicio = sl.id_servicio
JOIN evento e ON e.id_evento = sl.id_evento
WHERE (SELECT COUNT(*) FROM movimiento_financiero) = 0;

INSERT INTO movimiento_financiero (tipo, id_solicitud, id_pago_servicio, id_proveedor, id_cliente, monto, detalle, id_usuario, creado_en)
SELECT IF(p.estado = 'CONFIRMADO', 'PAGO_APROBADO', 'PAGO_RECHAZADO'), p.id_solicitud, p.id_pago_servicio, s.id_usuario, e.id_usuario,
       p.monto, CONCAT('Historial inicial: ', LOWER(p.estado)), p.verificado_por, COALESCE(p.fecha_confirmacion, p.fecha_creacion)
FROM pago_servicio p
JOIN solicitud_servicio sl ON sl.id_solicitud = p.id_solicitud
JOIN servicio s ON s.id_servicio = sl.id_servicio
JOIN evento e ON e.id_evento = sl.id_evento
WHERE p.estado IN ('CONFIRMADO', 'RECHAZADO')
  AND NOT EXISTS (SELECT 1 FROM movimiento_financiero m WHERE m.id_pago_servicio = p.id_pago_servicio AND m.tipo IN ('PAGO_APROBADO','PAGO_RECHAZADO'));

INSERT INTO movimiento_financiero (tipo, id_solicitud, id_transferencia, id_proveedor, monto, detalle, id_usuario, creado_en)
SELECT 'TRANSFERENCIA_PROVEEDOR', l.id_solicitud, t.id_transferencia, l.id_proveedor, t.valor,
       CONCAT('Historial inicial: ', t.banco_destino, ' ref. ', t.referencia), t.registrado_por, t.fecha_transferencia
FROM transferencia_proveedor t JOIN liquidacion_proveedor l ON l.id_liquidacion = t.id_liquidacion
WHERE NOT EXISTS (SELECT 1 FROM movimiento_financiero m WHERE m.id_transferencia = t.id_transferencia);

DROP PROCEDURE IF EXISTS evx_agregar_columna;
