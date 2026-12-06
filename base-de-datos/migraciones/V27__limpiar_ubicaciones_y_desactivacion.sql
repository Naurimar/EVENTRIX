-- V27: limpia departamentos/ciudades con letras dañadas (p. ej. "Atl?ntico") y agrega la desactivación de cuentas por el administrador. SEGURO DE REPETIR.
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS evx_v27;
DELIMITER $$
CREATE PROCEDURE evx_v27()
BEGIN
    -- 1) Columnas de desactivación
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'usuario' AND COLUMN_NAME = 'desactivado_en') THEN
        ALTER TABLE usuario ADD COLUMN desactivado_en DATETIME NULL;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'usuario' AND COLUMN_NAME = 'motivo_desactivacion') THEN
        ALTER TABLE usuario ADD COLUMN motivo_desactivacion VARCHAR(300) NULL;
    END IF;
END$$
DELIMITER ;
CALL evx_v27();
DROP PROCEDURE evx_v27;

-- 2) Ciudades con nombre dañado: se reasignan a la ciudad correcta (misma ciudad con letras bien) o al departamento correcto.
-- 2a) Departamentos dañados -> departamento bueno equivalente (mismo nombre con acentos)
UPDATE ciudad c
  JOIN departamento malo ON malo.id_departamento = c.id_departamento AND malo.nombre_departamento LIKE '%?%'
  JOIN departamento bueno ON bueno.nombre_departamento NOT LIKE '%?%'
                         AND bueno.nombre_departamento LIKE REPLACE(malo.nombre_departamento, '?', '_')
   SET c.id_departamento = bueno.id_departamento;

-- 2b) Ciudades dañadas -> ciudad buena equivalente en cuentas y solicitudes
UPDATE usuario u
  JOIN ciudad malo ON malo.id_ciudad = u.id_ciudad AND malo.nombre_ciudad LIKE '%?%'
  JOIN ciudad bueno ON bueno.nombre_ciudad NOT LIKE '%?%'
                   AND bueno.nombre_ciudad LIKE REPLACE(malo.nombre_ciudad, '?', '_')
   SET u.id_ciudad = bueno.id_ciudad;
UPDATE solicitud_proveedor s
  JOIN ciudad malo ON malo.id_ciudad = s.id_ciudad AND malo.nombre_ciudad LIKE '%?%'
  JOIN ciudad bueno ON bueno.nombre_ciudad NOT LIKE '%?%'
                   AND bueno.nombre_ciudad LIKE REPLACE(malo.nombre_ciudad, '?', '_')
   SET s.id_ciudad = bueno.id_ciudad;
UPDATE perfil_proveedor p
  JOIN ciudad malo ON malo.id_ciudad = p.id_ciudad AND malo.nombre_ciudad LIKE '%?%'
  JOIN ciudad bueno ON bueno.nombre_ciudad NOT LIKE '%?%'
                   AND bueno.nombre_ciudad LIKE REPLACE(malo.nombre_ciudad, '?', '_')
   SET p.id_ciudad = bueno.id_ciudad;
UPDATE cliente c
  JOIN ciudad malo ON malo.id_ciudad = c.id_ciudad AND malo.nombre_ciudad LIKE '%?%'
  JOIN ciudad bueno ON bueno.nombre_ciudad NOT LIKE '%?%'
                   AND bueno.nombre_ciudad LIKE REPLACE(malo.nombre_ciudad, '?', '_')
   SET c.id_ciudad = bueno.id_ciudad;
-- espacio (solo si esa tabla existe en esta base de datos)
SET @hay_espacio = (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'espacio');
SET @sql = IF(@hay_espacio > 0,
  'UPDATE espacio e JOIN ciudad malo ON malo.id_ciudad = e.id_ciudad AND malo.nombre_ciudad LIKE ''%?%'' JOIN ciudad bueno ON bueno.nombre_ciudad NOT LIKE ''%?%'' AND bueno.nombre_ciudad LIKE REPLACE(malo.nombre_ciudad, ''?'', ''_'') SET e.id_ciudad = bueno.id_ciudad',
  'SELECT 1');
PREPARE q FROM @sql; EXECUTE q; DEALLOCATE PREPARE q;

-- 2c) Se borran las filas dañadas que ya no se usan (si alguna sigue en uso, se conserva sin romper nada)
DELETE c FROM ciudad c
 WHERE c.nombre_ciudad LIKE '%?%'
   AND NOT EXISTS (SELECT 1 FROM usuario x WHERE x.id_ciudad = c.id_ciudad)
   AND NOT EXISTS (SELECT 1 FROM solicitud_proveedor x WHERE x.id_ciudad = c.id_ciudad)
   AND NOT EXISTS (SELECT 1 FROM perfil_proveedor x WHERE x.id_ciudad = c.id_ciudad)
   AND NOT EXISTS (SELECT 1 FROM cliente x WHERE x.id_ciudad = c.id_ciudad);

DELETE d FROM departamento d
 WHERE d.nombre_departamento LIKE '%?%'
   AND NOT EXISTS (SELECT 1 FROM ciudad c WHERE c.id_departamento = d.id_departamento);

