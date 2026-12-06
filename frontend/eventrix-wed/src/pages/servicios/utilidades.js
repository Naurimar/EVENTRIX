import { API_ORIGIN } from "../../config";
export const moneda = (v) =>
  new Intl.NumberFormat("es-CO", {
    style: "currency",
    currency: "COP",
    maximumFractionDigits: 0,
  }).format(Number(v || 0));

export const COBROS = {
  EVENTO: "por evento",
  PERSONA: "por persona",
  HORA: "por hora",
};

export const ESTADOS = {
  PENDIENTE: "Pendiente",
  CONFIRMADA: "Confirmada",
  RECHAZADA: "Rechazada",
  CANCELADA: "Cancelada",
  EN_EJECUCION: "En ejecución",
  FINALIZADA: "Finalizada",
};

export const urlImagen = (u) =>
  u && u.startsWith("/") ? `${API_ORIGIN}${u}` : u;

export const fechaCorta = (v) => String(v || "").slice(0, 10);
