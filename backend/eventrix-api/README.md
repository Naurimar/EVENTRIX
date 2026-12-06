# EVENTRIX · Backend

API REST de EVENTRIX construida con Spring Boot. Gestiona autenticación, usuarios, eventos, proveedores, servicios, reservas, pagos, liquidaciones, documentos PDF y reportes.

## Tecnologías

- Java 25 y Spring Boot 4.1.1.
- Spring Security con tokens JWT e inicio de sesión con Google.
- MySQL con `JdbcTemplate` y JPA (`ddl-auto=validate`: Hibernate solo valida que las tablas coincidan).
- MongoDB para guardar resúmenes de reportes.
- Apache PDFBox para comprobantes, facturas y reportes en PDF, y escritura propia de archivos XLSX.
- Stripe Connect (modo de prueba) detrás de la interfaz `PasarelaPago`.
- Correo con Gmail (SMTP) y formulario de contacto con Brevo.
- Maven Wrapper incluido.

## Organización del código

Todo está en `src/main/java/eventrix_api`:

| Paquete | Responsabilidad |
|---|---|
| `controller` | Recibe las peticiones HTTP y valida permisos por rol |
| `service` | Reglas de negocio, pagos, PDF, correos y reportes |
| `repository` | Acceso a datos (JDBC y Mongo) |
| `model` | Entidades |
| `dto` | Objetos de entrada y salida |
| `security` | Filtro y servicio de JWT |
| `config` | Seguridad, comisión (`Comision`) y anticipo (`Anticipo`) |
| `pasarela` | `PasarelaPago` (interfaz) y `StripePasarela` (implementación) |
| `exception` | Manejo central de errores |

## Módulos de la API

| Módulo | Ruta base | Quién lo usa |
|---|---|---|
| Autenticación y recuperación de clave | `/api/auth` | Público |
| Bienvenida por usuario | `/api/usuario/bienvenida` | Todos los roles |
| Contacto | `/api/contacto` | Público |
| Ubicaciones (departamentos y ciudades) | `/api/v1/ubicaciones`, `/api/v1/departamentos`, `/api/v1/ciudades` | Público (lectura) |
| Solicitudes para ser proveedor | `/api/solicitudes-proveedor` | Público y administrador |
| Perfil y administración de proveedores | `/api/proveedores` | Proveedor y administrador |
| Clientes | `/api/v1/clientes` | Administrador |
| Eventos | `/api/v1/eventos` | Cliente y administrador |
| Invitados y mesas | `/api/invitados` | Cliente y administrador |
| Catálogo y servicios | `/api/servicios` | Todos los roles |
| Combos de proveedor | `/api/combos` | Proveedor |
| Solicitudes de servicio (reservas) | `/api/solicitudes-servicio` | Cliente y proveedor |
| Reserva privada: chat, visitas y fotos | `/api/reservas-privadas` | Cliente y proveedor |
| Pagos con Stripe, incluido el pago grupal | `/api/pagos-stripe` | Cliente y proveedor |
| Webhook de Stripe | `/api/stripe/webhook` | Stripe (firmado) |
| Tesorería, pagos y comisiones | `/api/tesoreria` | Administrador |
| Documentos PDF | `/api/documentos` | Cliente, proveedor y administrador |
| Notificaciones | `/api/notificaciones` | Todos los roles |
| Reportes y reportes financieros | `/api/reportes`, `/api/reportes-financieros` | Administrador |

## Reglas de pago

- Cada servicio se paga en dos partes: **anticipo del 50 %** y **saldo** del 50 % restante.
- El cliente puede marcar varios servicios y pagarlos en **un solo cobro**. El sistema reparte el dinero entre los proveedores y genera **una sola factura** con todos los servicios.
- EVENTRIX descuenta al proveedor el **10 % de cada servicio**. Se cobra en los dos pagos: en el primero va la parte mayor y en el segundo el resto, de modo que el total sea exactamente el 10 %. El proveedor ve ese descuento solo como "Comisión EVENTRIX".
- Con el anticipo pagado se habilitan el chat y las visitas.
- Para espacios y lugares se bloquea también el día anterior y el posterior a la fecha reservada.

## Variables de entorno

| Variable | Uso | Valor por defecto |
|---|---|---|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | Conexión a MySQL | `localhost`, `3306`, `eventrix`, `root`, sin valor |
| `MONGO_URI`, `MONGO_DB` | Conexión a MongoDB | `mongodb://127.0.0.1:27017/eventrix_analytics` |
| `JWT_SECRET` | Firma de los tokens | Obligatoria |
| `GOOGLE_CLIENT_ID` | Inicio de sesión con Google | Opcional |
| `GMAIL_USERNAME`, `GMAIL_APP_PASSWORD` | Envío de correos | Opcional |
| `BREVO_API_KEY` | Correo del formulario de contacto | Opcional |
| `APP_URL`, `EVENTRIX_CORS_ORIGINS` | Dirección del frontend y orígenes permitidos | `http://localhost:5173` |
| `EVENTRIX_DOCUMENTOS_DIR` | Carpeta de documentos subidos | `./eventrix-documentos` |
| `STRIPE_SECRET_KEY` | Clave secreta de prueba (`sk_test_...`) | Obligatoria para pagos |
| `STRIPE_WEBHOOK_SECRET` | Secreto del webhook (`whsec_...`) | Opcional en local |
| `STRIPE_CONNECT_COUNTRY`, `STRIPE_CURRENCY`, `STRIPE_COP_POR_UNIDAD` | País de las cuentas, moneda y equivalencia COP por dólar | `US`, `usd`, `4000` |
| `EVENTRIX_COMISION_PCT`, `EVENTRIX_ANTICIPO_PCT` | Comisión y anticipo | `10` y `50` |
| `EVENTRIX_PASARELA_PCT`, `EVENTRIX_PASARELA_FIJO` | Costo estimado de la pasarela por cobro, usado para repartir la comisión | `2.9` y `1200` |

## Ejecución

Desde Windows, en la raíz del proyecto:

```powershell
.\iniciar-backend.ps1
```

El script pide las claves una sola vez y arranca el servidor en `http://localhost:8080`. También se puede ejecutar a mano con las variables ya definidas:

```powershell
cd backend\eventrix-api
.\mvnw.cmd spring-boot:run
```

Compilar sin pruebas:

```powershell
.\mvnw.cmd -DskipTests package
```

Ejecutar las pruebas unitarias:

```powershell
.\mvnw.cmd test
```

Comprobación rápida: `GET /api/auth/estado` responde con un mensaje de que el módulo de autenticación funciona.

## Pruebas

En `src/test/java` hay pruebas unitarias de la comisión y el reparto de pagos, las validaciones de campos, los tipos de evento y el servicio de eventos. Las pruebas de API y de restauración de la base están en la carpeta `pruebas` de la raíz.
