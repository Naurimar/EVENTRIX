-- V23: combos de servicios del proveedor (varios servicios propios con descuento). SEGURO DE REPETIR.
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS combo_proveedor (
  id_combo INT NOT NULL AUTO_INCREMENT,
  id_usuario INT NOT NULL,
  nombre VARCHAR(120) NOT NULL,
  descripcion VARCHAR(500) NULL,
  descuento_pct DECIMAL(5,2) NOT NULL DEFAULT 0,
  activo TINYINT(1) NOT NULL DEFAULT 1,
  fecha_creacion TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_combo),
  KEY idx_combo_usuario (id_usuario)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS combo_servicio (
  id_combo INT NOT NULL,
  id_servicio INT NOT NULL,
  PRIMARY KEY (id_combo, id_servicio),
  KEY idx_cs_servicio (id_servicio),
  CONSTRAINT fk_cs_combo FOREIGN KEY (id_combo) REFERENCES combo_proveedor (id_combo) ON DELETE CASCADE,
  CONSTRAINT fk_cs_servicio FOREIGN KEY (id_servicio) REFERENCES servicio (id_servicio) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
