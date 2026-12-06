-- V21: ciudad y departamento en cuentas (cliente y proveedor) + catálogo de Colombia. SEGURO DE REPETIR.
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

CALL evx_agregar_columna('usuario', 'id_ciudad', 'INT NULL');
CALL evx_agregar_columna('solicitud_proveedor', 'id_ciudad', 'INT NULL');
CALL evx_agregar_columna('perfil_proveedor', 'id_ciudad', 'INT NULL');
DROP PROCEDURE IF EXISTS evx_agregar_columna;

-- Departamentos de Colombia
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Amazonas', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Antioquia', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Arauca', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Atlántico', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Bogotá D.C.', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Bolívar', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Boyacá', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Caldas', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Caquetá', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Casanare', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Cauca', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Cesar', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Chocó', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Córdoba', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Cundinamarca', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Guainía', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Guaviare', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Huila', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('La Guajira', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Magdalena', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Meta', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Nariño', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Norte de Santander', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Putumayo', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Quindío', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Risaralda', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('San Andrés y Providencia', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Santander', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Sucre', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Tolima', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Valle del Cauca', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Vaupés', 'Colombia');
INSERT IGNORE INTO departamento (nombre_departamento, pais) VALUES ('Vichada', 'Colombia');

-- Ciudades principales
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Leticia', id_departamento FROM departamento WHERE nombre_departamento = 'Amazonas' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Medellín', id_departamento FROM departamento WHERE nombre_departamento = 'Antioquia' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Envigado', id_departamento FROM departamento WHERE nombre_departamento = 'Antioquia' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Bello', id_departamento FROM departamento WHERE nombre_departamento = 'Antioquia' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Itagüí', id_departamento FROM departamento WHERE nombre_departamento = 'Antioquia' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Rionegro', id_departamento FROM departamento WHERE nombre_departamento = 'Antioquia' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Sabaneta', id_departamento FROM departamento WHERE nombre_departamento = 'Antioquia' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Arauca', id_departamento FROM departamento WHERE nombre_departamento = 'Arauca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Barranquilla', id_departamento FROM departamento WHERE nombre_departamento = 'Atlántico' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Soledad', id_departamento FROM departamento WHERE nombre_departamento = 'Atlántico' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Puerto Colombia', id_departamento FROM departamento WHERE nombre_departamento = 'Atlántico' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Bogotá', id_departamento FROM departamento WHERE nombre_departamento = 'Bogotá D.C.' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Cartagena', id_departamento FROM departamento WHERE nombre_departamento = 'Bolívar' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Magangué', id_departamento FROM departamento WHERE nombre_departamento = 'Bolívar' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Tunja', id_departamento FROM departamento WHERE nombre_departamento = 'Boyacá' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Duitama', id_departamento FROM departamento WHERE nombre_departamento = 'Boyacá' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Sogamoso', id_departamento FROM departamento WHERE nombre_departamento = 'Boyacá' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Paipa', id_departamento FROM departamento WHERE nombre_departamento = 'Boyacá' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Manizales', id_departamento FROM departamento WHERE nombre_departamento = 'Caldas' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Florencia', id_departamento FROM departamento WHERE nombre_departamento = 'Caquetá' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Yopal', id_departamento FROM departamento WHERE nombre_departamento = 'Casanare' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Popayán', id_departamento FROM departamento WHERE nombre_departamento = 'Cauca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Valledupar', id_departamento FROM departamento WHERE nombre_departamento = 'Cesar' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Quibdó', id_departamento FROM departamento WHERE nombre_departamento = 'Chocó' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Montería', id_departamento FROM departamento WHERE nombre_departamento = 'Córdoba' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Soacha', id_departamento FROM departamento WHERE nombre_departamento = 'Cundinamarca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Chía', id_departamento FROM departamento WHERE nombre_departamento = 'Cundinamarca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Zipaquirá', id_departamento FROM departamento WHERE nombre_departamento = 'Cundinamarca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Girardot', id_departamento FROM departamento WHERE nombre_departamento = 'Cundinamarca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Fusagasugá', id_departamento FROM departamento WHERE nombre_departamento = 'Cundinamarca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Cajicá', id_departamento FROM departamento WHERE nombre_departamento = 'Cundinamarca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Inírida', id_departamento FROM departamento WHERE nombre_departamento = 'Guainía' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'San José del Guaviare', id_departamento FROM departamento WHERE nombre_departamento = 'Guaviare' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Neiva', id_departamento FROM departamento WHERE nombre_departamento = 'Huila' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Riohacha', id_departamento FROM departamento WHERE nombre_departamento = 'La Guajira' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Maicao', id_departamento FROM departamento WHERE nombre_departamento = 'La Guajira' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Santa Marta', id_departamento FROM departamento WHERE nombre_departamento = 'Magdalena' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Villavicencio', id_departamento FROM departamento WHERE nombre_departamento = 'Meta' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Pasto', id_departamento FROM departamento WHERE nombre_departamento = 'Nariño' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Tumaco', id_departamento FROM departamento WHERE nombre_departamento = 'Nariño' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Cúcuta', id_departamento FROM departamento WHERE nombre_departamento = 'Norte de Santander' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Mocoa', id_departamento FROM departamento WHERE nombre_departamento = 'Putumayo' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Armenia', id_departamento FROM departamento WHERE nombre_departamento = 'Quindío' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Pereira', id_departamento FROM departamento WHERE nombre_departamento = 'Risaralda' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Dosquebradas', id_departamento FROM departamento WHERE nombre_departamento = 'Risaralda' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'San Andrés', id_departamento FROM departamento WHERE nombre_departamento = 'San Andrés y Providencia' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Bucaramanga', id_departamento FROM departamento WHERE nombre_departamento = 'Santander' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Floridablanca', id_departamento FROM departamento WHERE nombre_departamento = 'Santander' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Barrancabermeja', id_departamento FROM departamento WHERE nombre_departamento = 'Santander' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Sincelejo', id_departamento FROM departamento WHERE nombre_departamento = 'Sucre' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Ibagué', id_departamento FROM departamento WHERE nombre_departamento = 'Tolima' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Cali', id_departamento FROM departamento WHERE nombre_departamento = 'Valle del Cauca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Palmira', id_departamento FROM departamento WHERE nombre_departamento = 'Valle del Cauca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Buenaventura', id_departamento FROM departamento WHERE nombre_departamento = 'Valle del Cauca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Tuluá', id_departamento FROM departamento WHERE nombre_departamento = 'Valle del Cauca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Buga', id_departamento FROM departamento WHERE nombre_departamento = 'Valle del Cauca' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Mitú', id_departamento FROM departamento WHERE nombre_departamento = 'Vaupés' LIMIT 1;
INSERT IGNORE INTO ciudad (nombre_ciudad, id_departamento) SELECT 'Puerto Carreño', id_departamento FROM departamento WHERE nombre_departamento = 'Vichada' LIMIT 1;
