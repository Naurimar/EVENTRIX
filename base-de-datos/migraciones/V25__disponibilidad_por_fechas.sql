-- V25: fechas en las que cada servicio está activo (las define el proveedor) y anticipo fijo 50 %. SEGURO DE REPETIR.
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS servicio_disponibilidad (
  id_servicio INT NOT NULL,
  fecha       DATE NOT NULL,
  PRIMARY KEY (id_servicio, fecha),
  CONSTRAINT fk_disp_servicio FOREIGN KEY (id_servicio) REFERENCES servicio(id_servicio) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

UPDATE servicio SET anticipo_tipo = 'PORCENTAJE', anticipo_valor = 50.00;
