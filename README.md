# EVENTRIX

Plataforma web para planificar y gestionar bodas, cumpleaños y quinceañeros. Conecta a los **clientes** que organizan un evento con los **proveedores** de servicios (lugares, decoración, catering, música, fotografía), bajo la supervisión de un **administrador**.

Proyecto del programa Tecnología en Análisis y Desarrollo de Software (ADSO) del SENA, ficha 3223875.

**Equipo:** Lucciana Vergara Martínez, Naurimar González Herrera y Sofía Solórzano Pacheco.
**Instructor:** Juan Pablo Saldarriaga Garzón.

## Qué permite hacer

| Rol | Funciones principales |
|---|---|
| Cliente | Explorar el catálogo, armar su selección de servicios, crear y gestionar eventos, reservar, chatear con el proveedor y coordinar visitas, pagar uno o varios servicios en un solo cobro, descargar facturas y administrar invitados y mesas |
| Proveedor | Publicar servicios y combos, aceptar o rechazar reservas, dar avance a cada reserva, subir fotos y videos, consultar sus liquidaciones y vincular su cuenta de cobro con Stripe |
| Administrador | Aprobar proveedores, supervisar eventos, reservas, clientes y servicios, ver pagos y comisiones, generar reportes y reportes financieros |

## Estructura del repositorio

| Carpeta o archivo | Contenido |
|---|---|
| `backend/eventrix-api` | API REST con Spring Boot. Ver [su README](backend/eventrix-api/README.md) |
| `frontend/eventrix-wed` | Aplicación web con React y Vite. Ver [su README](frontend/eventrix-wed/README.md) |
| `base-de-datos` | Esquema base, migraciones SQL y scripts para aplicar y exportar la base |
| `docs` | [Documentación técnica](docs/DOCUMENTACION_TECNICA.md) y [guía de despliegue](docs/GUIA_DESPLIEGUE.md) |
| `pruebas` | Scripts de pruebas de API, restauración de la base y lista de pruebas manuales |
| `evidencias` | Resultados guardados de la ejecución de las pruebas |
| `docker-compose.yml` | Despliegue completo con Docker (MySQL, MongoDB, backend y frontend) |
| `iniciar-backend.ps1` | Arranque del backend en Windows pidiendo las claves necesarias |
| `.env.example` | Plantilla de variables de entorno |

## Tecnologías

- **Frontend:** React 19, Vite 8, lucide-react.
- **Backend:** Java 25, Spring Boot 4.1.1, Spring Security con JWT, JdbcTemplate y JPA, PDFBox, Maven.
- **Datos:** MySQL (datos transaccionales) y MongoDB (solo resúmenes de reportes).
- **Pagos:** Stripe Connect en modo de prueba.
- **Correo:** Gmail por SMTP y Brevo para el formulario de contacto.
- **Despliegue:** Docker Compose con Nginx para el frontend.

## Puesta en marcha en Windows

Requisitos: Java 25, Node.js 22, MySQL, MongoDB y una cuenta de Stripe en modo de prueba.

1. Copia `.env.example` a `.env` y completa los valores (ver la [guía de despliegue](docs/GUIA_DESPLIEGUE.md)).
2. Base de datos. Si ya tienes la base `eventrix`, ejecuta `.\base-de-datos\aplicar-base-de-datos.ps1`. Si es un equipo nuevo, importa `eventrix_completo.sql`, que se genera con `exportar-base-de-datos.ps1` en el equipo donde la base ya existe.
3. Backend: `.\iniciar-backend.ps1`
4. Frontend: `cd frontend\eventrix-wed`, luego `npm install` y `npm run dev`
5. Abre `http://localhost:5173`.

## Pruebas

- Unitarias del backend: `cd backend\eventrix-api` y `.\mvnw.cmd test`.
- API: `pruebas\Ejecutar_pruebas_API.ps1` y `pruebas\Ejecutar_pruebas_CIC02.ps1`, con el backend en marcha.
- Restauración de la base: `pruebas\Probar_restauracion_BD.ps1`.
- Manuales: `pruebas\Lista_pruebas_manuales.md`.
- Los resultados guardados están en `evidencias`.

## Alcance y limitaciones

- Los pagos funcionan solo en modo de prueba. Stripe no ofrece cuentas de negocio en Colombia, por eso las cuentas de proveedor de prueba se crean con país EE. UU.
- Las facturas son comprobantes de pago. No son facturas electrónicas ante la DIAN.
- Los datos personales de los proveedores y los documentos subidos no deben compartirse fuera de la plataforma.

## Seguridad

Ninguna clave va dentro del código. Todas se leen de variables de entorno. El archivo `.env` está en `.gitignore` y nunca se sube a Git.
