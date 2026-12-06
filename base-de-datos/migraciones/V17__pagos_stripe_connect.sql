-- =====================================================================
-- EVENTRIX V17: pagos electronicos con Stripe Connect (modo de PRUEBA).
-- Reemplaza el flujo de transferencia manual con comprobante.
-- Ejecutar DESPUES de V16. Respaldar MySQL antes. SEGURO DE REPETIR.
-- NO elimina tablas antiguas (cuenta_receptora, transferencia_proveedor, pago, transaccion...):
-- quedan sin uso para conservar el historial; ver LEEME_ENTREGA_V4.md si deseas retirarlas.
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

-- 1) pago_servicio: los pagos con tarjeta ya no llevan comprobante
ALTER TABLE pago_servicio MODIFY comprobante_ruta   VARCHAR(500) NULL;
ALTER TABLE pago_servicio MODIFY comprobante_sha256 CHAR(64)     NULL;
CALL evx_agregar_columna('pago_servicio', 'pasarela',            'VARCHAR(20)  NOT NULL DEFAULT ''STRIPE''');
CALL evx_agregar_columna('pago_servicio', 'stripe_session_id',   'VARCHAR(120) DEFAULT NULL');
CALL evx_agregar_columna('pago_servicio', 'stripe_payment_intent','VARCHAR(120) DEFAULT NULL');
CALL evx_agregar_columna('pago_servicio', 'moneda',              'CHAR(3) DEFAULT NULL');
CALL evx_agregar_columna('pago_servicio', 'monto_pasarela',      'BIGINT DEFAULT NULL');
CALL evx_agregar_columna('pago_servicio', 'expira_en',           'DATETIME DEFAULT NULL');

-- indice unico: una sesion de pago = un solo registro (evita duplicados)
SET @existe := (SELECT COUNT(*) FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pago_servicio' AND INDEX_NAME = 'uq_pago_stripe_session');
SET @sql := IF(@existe = 0, 'ALTER TABLE pago_servicio ADD UNIQUE KEY uq_pago_stripe_session (stripe_session_id)', 'SELECT 1');
PREPARE st FROM @sql; EXECUTE st; DEALLOCATE PREPARE st;

-- 2) cuentas conectadas Express de los proveedores
CREATE TABLE IF NOT EXISTS proveedor_stripe (
  id_usuario          INT NOT NULL,
  stripe_account_id   VARCHAR(80) NOT NULL,
  cobros_habilitados  TINYINT(1) NOT NULL DEFAULT 0,
  pagos_habilitados   TINYINT(1) NOT NULL DEFAULT 0,
  datos_enviados      TINYINT(1) NOT NULL DEFAULT 0,
  creado_en           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_usuario),
  UNIQUE KEY uq_proveedor_stripe_cuenta (stripe_account_id),
  CONSTRAINT fk_proveedor_stripe_usuario FOREIGN KEY (id_usuario) REFERENCES usuario(id_usuario)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 3) eventos de webhook ya procesados (idempotencia)
CREATE TABLE IF NOT EXISTS stripe_evento (
  id_evento     VARCHAR(100) NOT NULL,
  tipo          VARCHAR(80)  NOT NULL,
  procesado_en  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_evento)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
