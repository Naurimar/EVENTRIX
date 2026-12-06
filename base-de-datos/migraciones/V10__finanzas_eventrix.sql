-- EVENTRIX - Modulo financiero adaptado a la estructura existente
-- No crea una segunda tabla de pagos.
-- Relaciona comprobantes y distribuciones con la tabla pago existente.

CREATE TABLE IF NOT EXISTS cuenta_receptora (
    id INT NOT NULL AUTO_INCREMENT,
    banco VARCHAR(60) NOT NULL DEFAULT 'Davivienda',
    tipo_cuenta VARCHAR(30) NOT NULL DEFAULT 'AHORROS',
    titular VARCHAR(150) NOT NULL,
    documento_titular_cifrado VARCHAR(512) NOT NULL,
    numero_cuenta_cifrado VARCHAR(512) NOT NULL,
    numero_cuenta_ultimos4 CHAR(4) NOT NULL,
    activa BOOLEAN NOT NULL DEFAULT TRUE,
    actualizado_por INT NOT NULL,
    actualizado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_cuenta_receptora_activa (activa),
    CONSTRAINT fk_cuenta_receptora_usuario
        FOREIGN KEY (actualizado_por) REFERENCES usuario(id_usuario)
        ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS datos_bancarios_proveedor (
    id INT NOT NULL AUTO_INCREMENT,
    proveedor_id INT NOT NULL,
    titular VARCHAR(150) NOT NULL,
    tipo_identificacion VARCHAR(10) NOT NULL,
    numero_identificacion_cifrado VARCHAR(512) NOT NULL,
    banco VARCHAR(80) NOT NULL,
    tipo_cuenta VARCHAR(30) NOT NULL,
    numero_cuenta_cifrado VARCHAR(512) NOT NULL,
    numero_cuenta_ultimos4 CHAR(4) NOT NULL,
    certificado_ruta VARCHAR(300),
    estado VARCHAR(25) NOT NULL DEFAULT 'PENDIENTE',
    observaciones VARCHAR(300),
    verificado_por INT,
    actualizado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_dbp_proveedor (proveedor_id),
    KEY idx_dbp_estado (estado),
    CONSTRAINT fk_dbp_proveedor
        FOREIGN KEY (proveedor_id) REFERENCES usuario(id_usuario)
        ON DELETE RESTRICT,
    CONSTRAINT fk_dbp_verificador
        FOREIGN KEY (verificado_por) REFERENCES usuario(id_usuario)
        ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS comprobante_pago (
    id INT NOT NULL AUTO_INCREMENT,
    id_pago INT NOT NULL,
    cliente_id INT NOT NULL,
    referencia_cliente VARCHAR(80),
    comprobante_ruta VARCHAR(300) NOT NULL,
    comprobante_sha256 CHAR(64) NOT NULL,
    motivo_rechazo VARCHAR(300),
    verificado_por INT,
    verificado_en DATETIME,
    creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_comprobante_pago (id_pago),
    UNIQUE KEY uq_comprobante_hash (comprobante_sha256),
    KEY idx_comprobante_cliente (cliente_id),
    CONSTRAINT fk_comprobante_pago
        FOREIGN KEY (id_pago) REFERENCES pago(id_pago)
        ON DELETE RESTRICT,
    CONSTRAINT fk_comprobante_cliente
        FOREIGN KEY (cliente_id) REFERENCES usuario(id_usuario)
        ON DELETE RESTRICT,
    CONSTRAINT fk_comprobante_verificador
        FOREIGN KEY (verificado_por) REFERENCES usuario(id_usuario)
        ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS distribucion_pago (
    id INT NOT NULL AUTO_INCREMENT,
    id_pago INT NOT NULL,
    comision DECIMAL(12,2) NOT NULL,
    valor_proveedor DECIMAL(12,2) NOT NULL,
    porcentaje_comision DECIMAL(5,2) NOT NULL DEFAULT 8.00,
    creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_distribucion_pago (id_pago),
    CONSTRAINT fk_distribucion_pago
        FOREIGN KEY (id_pago) REFERENCES pago(id_pago)
        ON DELETE RESTRICT,
    CONSTRAINT chk_distribucion_comision
        CHECK (comision >= 0),
    CONSTRAINT chk_distribucion_proveedor
        CHECK (valor_proveedor >= 0),
    CONSTRAINT chk_distribucion_porcentaje
        CHECK (porcentaje_comision >= 0 AND porcentaje_comision <= 100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS liquidacion (
    id INT NOT NULL AUTO_INCREMENT,
    reserva_id INT NOT NULL,
    proveedor_id INT NOT NULL,
    valor DECIMAL(12,2) NOT NULL,
    referencia VARCHAR(80) NOT NULL,
    banco_destino VARCHAR(80) NOT NULL,
    cuenta_destino_ultimos4 CHAR(4) NOT NULL,
    comprobante_ruta VARCHAR(300),
    estado VARCHAR(25) NOT NULL DEFAULT 'PAGADO',
    fecha_envio DATE NOT NULL,
    registrado_por INT NOT NULL,
    creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_liquidacion_referencia (referencia),
    KEY idx_liquidacion_reserva (reserva_id),
    KEY idx_liquidacion_proveedor (proveedor_id),
    KEY idx_liquidacion_estado (estado),
    CONSTRAINT fk_liquidacion_reserva
        FOREIGN KEY (reserva_id) REFERENCES reserva(id_reserva)
        ON DELETE RESTRICT,
    CONSTRAINT fk_liquidacion_proveedor
        FOREIGN KEY (proveedor_id) REFERENCES usuario(id_usuario)
        ON DELETE RESTRICT,
    CONSTRAINT fk_liquidacion_registrador
        FOREIGN KEY (registrado_por) REFERENCES usuario(id_usuario)
        ON DELETE RESTRICT,
    CONSTRAINT chk_liquidacion_valor
        CHECK (valor > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS factura (
    id INT NOT NULL AUTO_INCREMENT,
    tipo VARCHAR(20) NOT NULL,
    reserva_id INT NOT NULL,
    emisor_id VARCHAR(30) NOT NULL,
    adquirente_id VARCHAR(30) NOT NULL,
    numero VARCHAR(40) NOT NULL,
    fecha_expedicion DATE NOT NULL,
    concepto VARCHAR(200) NOT NULL,
    valor_base DECIMAL(12,2) NOT NULL,
    impuestos DECIMAL(12,2) NOT NULL DEFAULT 0,
    valor_total DECIMAL(12,2) NOT NULL,
    estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
    cufe VARCHAR(120),
    pdf_ruta VARCHAR(300),
    xml_ruta VARCHAR(300),
    registrado_por INT NOT NULL,
    creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_factura_emisor_numero (emisor_id, numero),
    KEY idx_factura_reserva (reserva_id),
    KEY idx_factura_estado (estado),
    CONSTRAINT fk_factura_reserva
        FOREIGN KEY (reserva_id) REFERENCES reserva(id_reserva)
        ON DELETE RESTRICT,
    CONSTRAINT fk_factura_registrador
        FOREIGN KEY (registrado_por) REFERENCES usuario(id_usuario)
        ON DELETE RESTRICT,
    CONSTRAINT chk_factura_valores
        CHECK (valor_base >= 0 AND impuestos >= 0 AND valor_total >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS evento_financiero (
    id INT NOT NULL AUTO_INCREMENT,
    usuario_id INT NOT NULL,
    accion VARCHAR(60) NOT NULL,
    entidad VARCHAR(40) NOT NULL,
    entidad_id INT,
    detalle VARCHAR(500),
    creado_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_evento_financiero_usuario (usuario_id),
    KEY idx_evento_financiero_entidad (entidad, entidad_id),
    KEY idx_evento_financiero_fecha (creado_en),
    CONSTRAINT fk_evento_financiero_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuario(id_usuario)
        ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;