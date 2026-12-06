# EVENTRIX · Frontend

Aplicación web de una sola página (SPA) hecha con React y Vite. Consume la API del backend y ofrece una interfaz distinta para cada rol: cliente, proveedor y administrador.

## Tecnologías

- React 19 y Vite 8.
- lucide-react para los íconos.
- CSS propio, con tema claro y oscuro.
- ESLint y Prettier.
- Docker con Nginx para producción.

## Estructura

Todo el código está en `src`:

| Carpeta o archivo | Contenido |
|---|---|
| `App.jsx` | Página principal, registro, inicio de sesión, activación de proveedores y arranque del panel |
| `components/` | Piezas reutilizables: autenticación, recuperación de clave, selector, calendario de fechas, ubicación (departamento y ciudad), carga de documentos y política de privacidad |
| `components/layout/` | Panel principal con menú por rol, centro de notificaciones, ventana de bienvenida y guía paso a paso |
| `pages/` | Pantallas del panel: eventos, reservas, proveedores, servicios, combos, invitados, clientes, solicitudes de proveedores, reportes, tesorería, liquidaciones, reportes financieros, pagos y configuración |
| `pages/cliente/` | Portal del cliente: catálogo, selección, reservas, pagos y facturas |
| `context/` | Notificaciones y avisos en pantalla |
| `services/api.js` | Todas las llamadas HTTP al backend |
| `utils/` | Validaciones de campos y manejo de la selección del cliente |
| `styles/` | Hojas de estilo compartidas y tema del portal |
| `config.js` | Dirección del backend |

## Pantallas por rol

| Rol | Menú |
|---|---|
| Cliente | Inicio, Servicios, Mi selección, Mis eventos, Mis reservas, Mis pagos, Facturas, Invitados, Configuración |
| Proveedor | Inicio, Servicios (con sus combos), Reservas, Mis liquidaciones, Configuración |
| Administrador | Inicio, Eventos, Reservas, Proveedores, Servicios, Invitados, Clientes, Solicitudes, Reportes, Pagos y comisiones, Reportes financieros, Configuración |

## Validación de campos

Los formularios validan en el navegador (`utils/validaciones.js`) y el backend repite las mismas reglas. Los mensajes aparecen debajo de cada campo y los avisos se cierran solos.

## Variables de entorno

| Variable | Uso | Valor por defecto |
|---|---|---|
| `VITE_API_URL` | Dirección pública del backend | `http://localhost:8080` |
| `VITE_GOOGLE_CLIENT_ID` | Inicio de sesión con Google | Opcional |

En desarrollo se definen en `.env.local` (ignorado por Git, plantilla en `.env.example`). En producción se pasan al compilar con Docker.

## Comandos

```powershell
npm install        # instalar dependencias
npm run dev        # servidor de desarrollo en http://localhost:5173
npm run lint       # revisar el código con ESLint
npm run build      # compilación de producción en dist
npm run preview    # probar la compilación localmente
```

## Despliegue

El `Dockerfile` compila la aplicación y la sirve con Nginx en el puerto 80. El `docker-compose.yml` de la raíz lo levanta junto con el backend. Más detalles en la [guía de despliegue](../../docs/GUIA_DESPLIEGUE.md).
