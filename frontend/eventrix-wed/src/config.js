// Dirección del backend. En desarrollo usa localhost; en producción define VITE_API_URL
// (ejemplo: https://api.midominio.com) antes de compilar el frontend.
export const API_ORIGIN = (import.meta.env.VITE_API_URL || "http://localhost:8080").replace(/\/+$/, "");
