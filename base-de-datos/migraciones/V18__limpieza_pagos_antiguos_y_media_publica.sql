-- V18: (1) fotos y videos siempre publicos; (2) retira del uso las tablas de los metodos de pago anteriores.
-- Las tablas antiguas NO se borran: se renombran a zz_obsoleta_* (reversible). Puedes borrarlas cuando verifiques todo.
-- Idempotente: se puede ejecutar mas de una vez.

UPDATE servicio_media SET privado = 0 WHERE privado <> 0;

DROP PROCEDURE IF EXISTS evx_retirar_tabla;
DELIMITER $$
CREATE PROCEDURE evx_retirar_tabla(IN p_tabla VARCHAR(64))
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = p_tabla)
     AND NOT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = CONCAT('zz_obsoleta_', p_tabla)) THEN
    SET @evx_sql = CONCAT('RENAME TABLE `', p_tabla, '` TO `zz_obsoleta_', p_tabla, '`');
    PREPARE evx_st FROM @evx_sql; EXECUTE evx_st; DEALLOCATE PREPARE evx_st;
  END IF;
END$$
DELIMITER ;

CALL evx_retirar_tabla('comprobante_pago');
CALL evx_retirar_tabla('cuenta_receptora');
CALL evx_retirar_tabla('datos_bancarios_proveedor');
CALL evx_retirar_tabla('distribucion_pago');
CALL evx_retirar_tabla('evento_financiero');
CALL evx_retirar_tabla('transferencia_proveedor');
CALL evx_retirar_tabla('transaccion');
CALL evx_retirar_tabla('pago');

DROP PROCEDURE IF EXISTS evx_retirar_tabla;
