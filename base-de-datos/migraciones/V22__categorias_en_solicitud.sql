-- V22: categorías que el proveedor elige al registrarse. SEGURO DE REPETIR.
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
CALL evx_agregar_columna('solicitud_proveedor', 'categorias_solicitadas', 'VARCHAR(200) NULL');
DROP PROCEDURE IF EXISTS evx_agregar_columna;
