# EVENTRIX · Documentación técnica

## 1. Visión general

EVENTRIX conecta a **clientes** que organizan eventos con **proveedores** de servicios, bajo la supervisión de un **administrador**. Se limita a tres tipos de evento: bodas, cumpleaños y quinceañeros.

## 2. Arquitectura

- **Frontend:** aplicación de una sola página con React y Vite. Detalles en el [README del frontend](../frontend/eventrix-wed/README.md).
- **Backend:** API REST con Spring Boot, JWT y autorización por rol. Detalles en el [README del backend](../backend/eventrix-api/README.md).
- **MySQL:** datos transaccionales (usuarios, eventos, servicios, reservas, pagos, liquidaciones). **MongoDB:** solo resúmenes de reportes.
- **Pagos:** Stripe Connect en modo de prueba, detrás de la interfaz `PasarelaPago`, que permite cambiar de pasarela.
- **Correo:** Gmail por SMTP para comprobantes y notificaciones, y Brevo para el formulario de contacto. **Google Sign-In** es opcional.
- **Documentos:** facturas, liquidaciones y reportes se generan en PDF con PDFBox. Los reportes también salen en XLSX.

## 3. Roles

| Rol | Alcance |
|---|---|
| Cliente | Catálogo, selección de servicios, eventos, reservas con chat y visitas, pagos, facturas e invitados |
| Proveedor | Servicios y combos, reservas, liquidaciones y vinculación con Stripe |
| Administrador | Supervisión de toda la plataforma, aprobación de proveedores, pagos, comisiones y reportes |

## 4. Flujo de reserva y pago

1. El cliente elige servicios y los asigna a un evento. Se crea una solicitud de servicio por cada uno.
2. El proveedor confirma la reserva.
3. Cada servicio se paga en dos partes exactas: **anticipo del 50 %** y **saldo** del 50 %. No hay montos libres.
4. En **Mis pagos** el cliente marca los servicios que quiere pagar y hace **un solo cobro** con tarjeta o transferencia ACH mediante Stripe Checkout. El cobro queda agrupado y no se divide al cliente.
5. Con el cobro confirmado, EVENTRIX **transfiere a cada proveedor** su parte, descontando la comisión. Es el esquema de Stripe de cobros y transferencias separados.
6. El webhook `/api/stripe/webhook` (firmado e idempotente) confirma los pagos. Si una transferencia falla, se puede reintentar sin duplicarla.
7. Se genera **una sola factura** para el cliente con todos los servicios pagados, y una liquidación por proveedor.
8. Con el anticipo completo se habilitan el chat y las visitas. Las fotos y videos del servicio son siempre públicos.

### Comisión

EVENTRIX descuenta al proveedor el **10 % del valor de cada servicio**. Ese 10 % ya incluye el costo de los dos cobros de la pasarela. Se descuenta repartido entre los dos pagos:

- En el primer pago se descuenta el 10 % menos el costo estimado del segundo cobro.
- En el segundo pago se descuenta el resto, que cubre ese costo.

Ejemplo con un servicio de 1.000.000: el proveedor recibe 415.700 en el primer pago y 484.300 en el segundo. Se le descuentan 84.300 y 15.700, en total 100.000. Al proveedor se le muestra el descuento solo como "Comisión EVENTRIX", con su porcentaje. El cliente nunca ve la comisión.

### Reglas técnicas

- Monto mínimo de Stripe: 0,50 USD. La conversión de pesos a dólares se configura con `STRIPE_COP_POR_UNIDAD`.
- ACH solo aplica a cuentas bancarias de EE. UU. en USD y es asíncrono (de 1 a 4 días hábiles).
- Los espacios y lugares bloquean también el día anterior y el posterior a la fecha reservada. Los demás servicios solo bloquean la fecha reservada.

## 5. Base de datos

El esquema base está en `base-de-datos/00_esquema_base.sql` y los cambios posteriores en `base-de-datos/migraciones`, numerados en orden. El script `aplicar-base-de-datos.ps1` ejecuta solo las migraciones pendientes y las registra en la tabla `schema_migraciones`.

Tablas principales:

- **Núcleo:** `usuario`, `rol`, `cliente`, `proveedor`, `evento`, `invitado`, `evento_invitado`, `mesa`, `ciudad`, `departamento`.
- **Catálogo:** `tipo_servicio`, `proveedor_categoria`, `servicio`, `servicio_media`, `servicio_disponibilidad`, `paquete_plantilla`, `paquete_plantilla_item`, `combo_proveedor`, `combo_servicio`.
- **Proveedores:** `perfil_proveedor`, `solicitud_proveedor`, `documento_solicitud_proveedor`.
- **Reservas:** `solicitud_servicio`, `mensaje_reserva`, `visita_reserva`.
- **Pagos:** `pago_grupo`, `pago_servicio`, `proveedor_stripe`, `stripe_evento`, `liquidacion_proveedor`, `transferencia_proveedor`, `movimiento_financiero`.

Para llevar la base a otro equipo, `exportar-base-de-datos.ps1` genera `eventrix_completo.sql` con estructura y datos. Ese archivo no se sube a Git porque contiene datos reales.

## 6. Configuración

Todas las variables están en `.env.example`. Se leen en `application.properties`. Ninguna clave va dentro del código.

## 7. Seguridad

- JWT con expiración y autorización por rol con `@PreAuthorize`.
- CORS restringido a la dirección del frontend.
- Contraseñas con BCrypt.
- Secretos de la pasarela solo en el servidor y firma HMAC en los webhooks.
- Idempotencia en pagos y transferencias.
- Validación de campos en el frontend y en el backend.

## 8. Limitaciones

- Stripe no ofrece cuentas de negocio en Colombia: el modo de prueba usa país EE. UU.
- Las facturas son comprobantes de pago, no facturas electrónicas ante la DIAN. Eso requiere un proveedor tecnológico autorizado.
