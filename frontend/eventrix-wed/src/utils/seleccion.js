export function leerSeleccion(clave) {
  try { const v = JSON.parse(localStorage.getItem(clave) || "[]"); return Array.isArray(v) ? v : []; }
  catch { return []; }
}
export function guardarSeleccion(clave, lista) {
  try { localStorage.setItem(clave, JSON.stringify(lista)); } catch { /* sin almacenamiento */ }
}
