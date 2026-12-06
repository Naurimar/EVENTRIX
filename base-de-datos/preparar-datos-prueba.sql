-- Precios realistas para probar pagos (mínimo de Stripe ~ 2.000 COP por pago).
UPDATE solicitud_servicio SET precio_unitario = 400000 WHERE id_solicitud IN (1, 2);
SELECT id_solicitud, id_evento, estado, cantidad*precio_unitario AS subtotal FROM solicitud_servicio;
