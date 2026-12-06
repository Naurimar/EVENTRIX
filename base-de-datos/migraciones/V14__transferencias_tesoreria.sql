-- V14 EVENTRIX: pagos por transferencia, liquidaciones y tesoreria
-- Ejecutar despues de V13. No elimina ni altera datos existentes.
CREATE TABLE IF NOT EXISTS pago_servicio (
  id_pago_servicio INT NOT NULL AUTO_INCREMENT,
  id_solicitud INT NOT NULL,
  monto DECIMAL(12,2) NOT NULL,
  metodo_pago VARCHAR(20) NOT NULL DEFAULT 'TRANSFERENCIA',
  estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
  referencia VARCHAR(100) DEFAULT NULL,
  comprobante_ruta VARCHAR(500) NOT NULL,
  comprobante_sha256 CHAR(64) NOT NULL,
  comision DECIMAL(12,2) DEFAULT NULL,
  neto_proveedor DECIMAL(12,2) DEFAULT NULL,
  observacion VARCHAR(500) DEFAULT NULL,
  verificado_por INT DEFAULT NULL,
  fecha_creacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  fecha_confirmacion DATETIME DEFAULT NULL,
  PRIMARY KEY (id_pago_servicio),
  UNIQUE KEY uq_pago_servicio_hash (comprobante_sha256),
  KEY idx_pago_servicio_solicitud (id_solicitud),
  KEY idx_pago_servicio_estado (estado),
  CONSTRAINT fk_pago_servicio_solicitud FOREIGN KEY (id_solicitud) REFERENCES solicitud_servicio(id_solicitud) ON DELETE RESTRICT,
  CONSTRAINT fk_pago_servicio_verificador FOREIGN KEY (verificado_por) REFERENCES usuario(id_usuario) ON DELETE RESTRICT,
  CONSTRAINT chk_pago_servicio_monto CHECK (monto > 0),
  CONSTRAINT chk_pago_servicio_estado CHECK (estado IN ('PENDIENTE','CONFIRMADO','RECHAZADO'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS liquidacion_proveedor (
  id_liquidacion BIGINT NOT NULL AUTO_INCREMENT,
  id_proveedor INT NOT NULL,
  id_solicitud INT NOT NULL,
  total_recibido DECIMAL(12,2) NOT NULL,
  comision_eventrix DECIMAL(12,2) NOT NULL,
  valor_proveedor DECIMAL(12,2) NOT NULL,
  valor_transferido DECIMAL(12,2) NOT NULL DEFAULT 0,
  estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  actualizado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id_liquidacion),
  UNIQUE KEY uq_liquidacion_solicitud (id_solicitud),
  KEY idx_liquidacion_proveedor (id_proveedor, estado),
  CONSTRAINT fk_liquidacion_proveedor FOREIGN KEY (id_proveedor) REFERENCES usuario(id_usuario),
  CONSTRAINT fk_liquidacion_solicitud FOREIGN KEY (id_solicitud) REFERENCES solicitud_servicio(id_solicitud),
  CONSTRAINT chk_liquidacion_valores CHECK (total_recibido >= 0 AND comision_eventrix >= 0 AND valor_proveedor >= 0 AND valor_transferido >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS transferencia_proveedor (
  id_transferencia BIGINT NOT NULL AUTO_INCREMENT,
  id_liquidacion BIGINT NOT NULL,
  valor DECIMAL(12,2) NOT NULL,
  banco_destino VARCHAR(80) NOT NULL,
  cuenta_destino_ultimos4 CHAR(4) NOT NULL,
  referencia VARCHAR(100) NOT NULL,
  comprobante_ruta VARCHAR(500) DEFAULT NULL,
  registrado_por INT NOT NULL,
  fecha_transferencia DATETIME NOT NULL,
  creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_transferencia),
  UNIQUE KEY uq_transferencia_referencia (referencia),
  KEY idx_transferencia_liquidacion (id_liquidacion),
  CONSTRAINT fk_transferencia_liquidacion FOREIGN KEY (id_liquidacion) REFERENCES liquidacion_proveedor(id_liquidacion),
  CONSTRAINT fk_transferencia_admin FOREIGN KEY (registrado_por) REFERENCES usuario(id_usuario),
  CONSTRAINT chk_transferencia_valor CHECK (valor > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
