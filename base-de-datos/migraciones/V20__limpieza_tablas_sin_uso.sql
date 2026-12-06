-- V20: elimina las tablas que el sistema ya no usa.
-- Es repetible: puedes ejecutarla varias veces sin problema.
--
--  * Modulos retirados: espacios y reservas de espacios, recursos, actividades, presupuesto
--    (las reservas reales son las solicitudes de servicio, tabla solicitud_servicio).
--  * Facturas y liquidaciones se generan a partir de pago_servicio y liquidacion_proveedor.
--  * Se conservan ciudad y departamento (los usa la pantalla de Clientes), cliente y proveedor
--    (los crea el administrador desde su panel) y todo el modulo de pagos con Stripe.

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS evento_recurso;
DROP TABLE IF EXISTS recurso;
DROP TABLE IF EXISTS categoria_recurso;
DROP TABLE IF EXISTS actividad;
DROP TABLE IF EXISTS partida_presupuesto;
DROP TABLE IF EXISTS reserva;
DROP TABLE IF EXISTS espacio;
DROP TABLE IF EXISTS documento_factura;
DROP TABLE IF EXISTS factura;
DROP TABLE IF EXISTS liquidacion;
DROP TABLE IF EXISTS documento_proveedor;

-- Copias de seguridad de tablas y tablas del sistema de pagos anterior (zz_obsoleta_*).
DROP TABLE IF EXISTS ciudad_respaldo_20261202;
DROP TABLE IF EXISTS departamento_respaldo_20261202;

SET SESSION group_concat_max_len = 1000000;
SELECT GROUP_CONCAT(CONCAT('`', table_name, '`')) INTO @tablas
  FROM information_schema.tables
 WHERE table_schema = DATABASE() AND table_name LIKE 'zz\_obsoleta\_%';
SET @sql = IF(@tablas IS NULL, 'SELECT 1', CONCAT('DROP TABLE ', @tablas));
PREPARE st FROM @sql; EXECUTE st; DEALLOCATE PREPARE st;

SET FOREIGN_KEY_CHECKS = 1;
