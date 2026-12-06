# Guía de despliegue de EVENTRIX

## 1. Requisitos del servidor
- Docker y Docker Compose (recomendado), **o** Java 25, Node.js 22, MySQL y MongoDB instalados a mano.
- Un dominio (o IP) para el frontend y otro para la API, idealmente con HTTPS (Caddy, Nginx Proxy Manager o el proxy de tu proveedor).

## 2. Preparar la base de datos (en el equipo donde ya existe)
La base de datos real es la fuente de verdad: refleja exactamente las tablas que el backend valida al arrancar.
1. `.\base-de-datos\aplicar-base-de-datos.ps1` deja la base al día con todas las migraciones pendientes.
2. `.\base-de-datos\exportar-base-de-datos.ps1` → crea `base-de-datos\eventrix_completo.sql` (estructura + datos) para llevarlo al servidor.

## 3. Configurar variables
1. Copia `.env.example` a `.env`.
2. Completa `APP_URL`, `API_URL`, `DB_PASSWORD`, `JWT_SECRET` (cadenas largas aleatorias) y las claves de Stripe.
3. `.env` nunca se sube a Git (ya está en `.gitignore`).

## 4. Levantar todo
```bash
docker compose up -d --build
docker compose logs -f backend      # espera la línea "Started EventrixApiApplication"
```
El frontend queda en el puerto 80 y el backend en el 8080. La base se importa automáticamente la primera vez desde `eventrix_completo.sql`.

## 5. Stripe (modo de prueba)
- Backend: `STRIPE_SECRET_KEY` (`sk_test_...`). Stripe Connect debe estar activado en el panel de Stripe.
- Webhook: en Stripe → Developers → Webhooks, crea un endpoint apuntando a `https://TU_API/api/stripe/webhook` con los eventos `checkout.session.completed`, `checkout.session.async_payment_succeeded`, `checkout.session.async_payment_failed`, `checkout.session.expired` y `account.updated`; copia el secreto `whsec_...` a `STRIPE_WEBHOOK_SECRET`.
  - En desarrollo local con Stripe CLI: `stripe listen --forward-to localhost:8080/api/stripe/webhook`.
- La comisión (10 %) y el anticipo (50 %) se cambian con `EVENTRIX_COMISION_PCT` y `EVENTRIX_ANTICIPO_PCT`.
- Limitación: Stripe no permite cuentas de negocio en Colombia; en modo de prueba funciona con país US (`STRIPE_CONNECT_COUNTRY=US`). Para cobros reales en Colombia habría que integrar otra pasarela mediante la interfaz `PasarelaPago`.

## 6. Instalación sin Docker
- Backend: `cd backend/eventrix-api && ./mvnw package -DskipTests` y `java -jar target/*.jar` con las variables del `.env` definidas en el entorno.
- Frontend: `cd frontend/eventrix-wed`, crea `.env.production` con `VITE_API_URL=https://TU_API` y `npm ci && npm run build`; sirve la carpeta `dist` con cualquier servidor web (con reescritura a `index.html`).

## 7. Después del despliegue
- Cambia las contraseñas de las cuentas de prueba y crea el usuario administrador real.
- Haz copias periódicas: `mysqldump` de la base y el volumen `documentos`.
