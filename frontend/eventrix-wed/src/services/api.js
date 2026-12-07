import { API_ORIGIN } from "../config";
const API_BASE = `${API_ORIGIN}/api/v1`;

// Peticiones para los módulos adicionales
export async function apiFetch(url, options = {}) {
  const token = sessionStorage.getItem("eventrix_token");
  const headers = new Headers(options.headers || {});

  if (token) {
    headers.set("Authorization", "Bearer " + token);
  }

  return fetch(url, { ...options, headers });
}

// ==========================================
// FUNCIÓN GENERAL PARA PETICIONES HTTP
// ==========================================

export async function apiRequest(ruta, opciones = {}) {
  const token = sessionStorage.getItem("eventrix_token");

  const headers = {
    "Content-Type": "application/json",
    ...opciones.headers,
  };

  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const respuesta = await fetch(`${API_BASE}${ruta}`, {
    ...opciones,
    headers,
  });

  if (respuesta.status === 401) {
    throw new Error("Tu sesión expiró. Inicia sesión nuevamente.");
  }

  if (respuesta.status === 204) {
    return null;
  }

  const texto = await respuesta.text();
  const datos = texto ? JSON.parse(texto) : null;

  if (!respuesta.ok) {
    throw new Error(
      datos?.message ||
        datos?.mensaje || datos?.error ||
        `Error del servidor (${respuesta.status})`,
    );
  }

  return datos;
}

// ==========================================
// MÓDULO DE CLIENTES
// ==========================================

export const clientesApi = {
  listar: () => apiRequest("/clientes"),
  buscar: (id) => apiRequest(`/clientes/${id}`),
  crear: (datos) =>
    apiRequest("/clientes", { method: "POST", body: JSON.stringify(datos) }),
  actualizar: (id, datos) =>
    apiRequest(`/clientes/${id}`, {
      method: "PUT",
      body: JSON.stringify(datos),
    }),
  eliminar: (id) => apiRequest(`/clientes/${id}`, { method: "DELETE" }),
  cambiarEstado: (id, activo, motivo = "") =>
    apiRequest(
      `/clientes/${id}/estado?activo=${activo}&motivo=${encodeURIComponent(motivo)}`,
      { method: "PATCH" },
    ),
};

// ==========================================
// MÓDULO DE EVENTOS
// ==========================================

export const eventosApi = {
  listar: () => apiRequest("/eventos"),
  imagenes: () => apiRequest("/eventos/imagenes"),
  buscar: (id) => apiRequest(`/eventos/${id}`),
  crear: (datos) =>
    apiRequest("/eventos", { method: "POST", body: JSON.stringify(datos) }),
  actualizar: (id, datos) =>
    apiRequest(`/eventos/${id}`, {
      method: "PUT",
      body: JSON.stringify(datos),
    }),
  eliminar: (id) => apiRequest(`/eventos/${id}`, { method: "DELETE" }),
};

// ==========================================
// MÓDULO DE UBICACIONES
// ==========================================

async function perfilesProveedorRequest() {
  const respuesta = await apiFetch(
    `${API_ORIGIN}/api/proveedores/perfiles-aprobados`,
  );
  if (respuesta.status === 401)
    throw new Error("Tu sesión expiró. Inicia sesión nuevamente.");
  const texto = await respuesta.text();
  const datos = texto ? JSON.parse(texto) : [];
  if (!respuesta.ok)
    throw new Error(
      datos?.message ||
        datos?.mensaje ||
        datos?.error ||
        `Error al consultar proveedores (${respuesta.status})`,
    );
  return datos;
}

export const perfilesProveedorApi = {
  listarAprobados: () => perfilesProveedorRequest(),
};

export const ubicacionesApi = {
  listarDepartamentos: () => apiRequest("/ubicaciones/departamentos"),
  listarCiudades: (idDepartamento = null) => {
    const filtro =
      idDepartamento !== null &&
      idDepartamento !== undefined &&
      idDepartamento !== "";
    const ruta = filtro
      ? `/ubicaciones/ciudades?idDepartamento=${encodeURIComponent(idDepartamento)}`
      : "/ubicaciones/ciudades";
    return apiRequest(ruta);
  },
};

// ==========================================
// NOTIFICACIONES EVENTRIX
// ==========================================

async function notificacionRequest(ruta, opciones = {}) {
  const respuesta = await apiFetch(
    `${API_ORIGIN}/api/notificaciones${ruta}`,
    {
      ...opciones,
      headers: { "Content-Type": "application/json", ...opciones.headers },
    },
  );
  if (respuesta.status === 401)
    throw new Error("Tu sesión expiró. Inicia sesión nuevamente.");
  if (respuesta.status === 204) return null;
  const texto = await respuesta.text();
  const datos = texto ? JSON.parse(texto) : null;
  if (!respuesta.ok)
    throw new Error(
      datos?.message ||
        datos?.mensaje || datos?.error ||
        `Error de notificaciones (${respuesta.status})`,
    );
  return datos;
}

export const notificacionesApi = {
  listar: () => notificacionRequest(""),
  contarNoLeidas: () => notificacionRequest("/no-leidas"),
  marcarLeida: (id) => notificacionRequest(`/${id}/leer`, { method: "PATCH" }),
  marcarTodasLeidas: () =>
    notificacionRequest("/leer-todas", { method: "PATCH" }),
};

// ==========================================
// SERVICIOS, PAQUETES Y SOLICITUDES POR SERVICIO
// ==========================================

async function servicioRequest(ruta, opciones = {}) {
  const respuesta = await apiFetch(`${API_ORIGIN}/api${ruta}`, {
    ...opciones,
    headers: { "Content-Type": "application/json", ...opciones.headers },
  });

  if (respuesta.status === 401)
    throw new Error("Tu sesión expiró. Inicia sesión nuevamente.");

  const datos = await respuesta.json().catch(() => null);

  if (!respuesta.ok) {
    throw new Error(
      datos?.mensaje || datos?.error || "No fue posible completar la acción.",
    );
  }

  return datos;
}

const cuerpo = (d) => JSON.stringify(d);

export const serviciosApi = {
  categorias: () => servicioRequest("/servicios/categorias"),
  misCategorias: () => servicioRequest("/servicios/mis-categorias"),
  guardarCategorias: (categorias) =>
    servicioRequest("/servicios/mis-categorias", {
      method: "PUT",
      body: cuerpo({ categorias }),
    }),
  mios: () => servicioRequest("/servicios/mios"),
  disponibilidad: (id) => servicioRequest(`/servicios/${id}/disponibilidad`),
  crear: (d) =>
    servicioRequest("/servicios", { method: "POST", body: cuerpo(d) }),
  actualizar: (id, d) =>
    servicioRequest(`/servicios/${id}`, { method: "PUT", body: cuerpo(d) }),
  desactivar: (id) => servicioRequest(`/servicios/${id}`, { method: "DELETE" }),
  eliminar: (id) =>
    servicioRequest(`/servicios/${id}/definitivo`, { method: "DELETE" }),
  subirImagen: async (archivo) => {
    const datos = new FormData();
    datos.append("archivo", archivo);
    const respuesta = await apiFetch(
      `${API_ORIGIN}/api/servicios/imagen`,
      { method: "POST", body: datos },
    );
    const json = await respuesta.json().catch(() => null);
    if (!respuesta.ok)
      throw new Error(
        json?.mensaje || json?.error || "No fue posible subir la imagen.",
      );
    return json;
  },
  subirMedia: async (archivo) => {
    const datos = new FormData();
    datos.append("archivo", archivo);
    const respuesta = await apiFetch(`${API_ORIGIN}/api/servicios/media`, {
      method: "POST",
      body: datos,
    });
    const json = await respuesta.json().catch(() => null);
    if (!respuesta.ok)
      throw new Error(
        json?.mensaje || json?.error || "No fue posible subir el archivo.",
      );
    return json;
  },
  catalogo: () => servicioRequest("/servicios/catalogo"),
  plantillas: (soloActivas = true) =>
    servicioRequest(`/servicios/plantillas?soloActivas=${soloActivas}`),
  crearPlantilla: (d) =>
    servicioRequest("/servicios/plantillas", {
      method: "POST",
      body: cuerpo(d),
    }),
  actualizarPlantilla: (id, d) =>
    servicioRequest(`/servicios/plantillas/${id}`, {
      method: "PUT",
      body: cuerpo(d),
    }),
  eliminarPlantilla: (id) =>
    servicioRequest(`/servicios/plantillas/${id}`, { method: "DELETE" }),
};

export const combosApi = {
  mios: () => servicioRequest("/combos/mios"),
  catalogo: () => servicioRequest("/combos/catalogo"),
  crear: (d) => servicioRequest("/combos", { method: "POST", body: cuerpo(d) }),
  actualizar: (id, d) =>
    servicioRequest(`/combos/${id}`, { method: "PUT", body: cuerpo(d) }),
  eliminar: (id) => servicioRequest(`/combos/${id}`, { method: "DELETE" }),
};

export const solicitudesServicioApi = {
  crear: (d) =>
    servicioRequest("/solicitudes-servicio", {
      method: "POST",
      body: cuerpo(d),
    }),
  misEventos: () => servicioRequest("/solicitudes-servicio/mis-eventos"),
  deEvento: (idEvento) =>
    servicioRequest(`/solicitudes-servicio/evento/${idEvento}`),
  recibidas: () => servicioRequest("/solicitudes-servicio/recibidas"),
  resumen: () => servicioRequest("/solicitudes-servicio/resumen"),
  responder: (id, estado, motivo) =>
    servicioRequest(`/solicitudes-servicio/${id}/responder`, {
      method: "PATCH",
      body: cuerpo({ estado, motivo }),
    }),
  avance: (id, estado) =>
    servicioRequest(`/solicitudes-servicio/${id}/avance`, {
      method: "PATCH",
      body: cuerpo({ estado }),
    }),
  solicitarCancelacion: (id, motivo) =>
    servicioRequest(`/solicitudes-servicio/${id}/cancelacion`, {
      method: "POST",
      body: cuerpo({ motivo }),
    }),
  resolverCancelacion: (id, accion, motivo = null) =>
    servicioRequest(`/solicitudes-servicio/${id}/cancelacion`, {
      method: "PATCH",
      body: cuerpo({ accion, motivo }),
    }),
  pedirCambioFecha: (id, fecha, motivo) =>
    servicioRequest(`/solicitudes-servicio/${id}/cambio-fecha`, {
      method: "POST",
      body: cuerpo({ fecha, motivo }),
    }),
  resolverCambioFecha: (id, accion, motivo = null) =>
    servicioRequest(`/solicitudes-servicio/${id}/cambio-fecha`, {
      method: "PATCH",
      body: cuerpo({ accion, motivo }),
    }),
  cancelar: (id, motivo) =>
    servicioRequest(`/solicitudes-servicio/${id}/cancelar`, {
      method: "PATCH",
      body: cuerpo({ motivo }),
    }),
  calificar: (id, calificacion, comentario) =>
    servicioRequest(`/solicitudes-servicio/${id}/calificar`, {
      method: "POST",
      body: cuerpo({ calificacion, comentario }),
    }),
};

// ==========================================
// COORDINACIÓN PRIVADA DE RESERVAS
// ==========================================
export const reservasPrivadasApi = {
  anticipo: (id) => servicioRequest(`/reservas-privadas/${id}/anticipo`),
  mensajes: (id) => servicioRequest(`/reservas-privadas/${id}/mensajes`),
  enviarMensaje: (id, texto) =>
    servicioRequest(`/reservas-privadas/${id}/mensajes`, {
      method: "POST",
      body: cuerpo({ texto }),
    }),
  visitas: (id) => servicioRequest(`/reservas-privadas/${id}/visitas`),
  solicitarVisita: (id, fechaHora, nota) =>
    servicioRequest(`/reservas-privadas/${id}/visitas`, {
      method: "POST",
      body: cuerpo({ fechaHora, nota }),
    }),
  responderVisita: (idVisita, estado, motivo) =>
    servicioRequest(`/reservas-privadas/visitas/${idVisita}`, {
      method: "PUT",
      body: cuerpo({ estado, motivo }),
    }),
  reprogramarVisita: (idVisita, fechaHora, nota) =>
    servicioRequest(`/reservas-privadas/visitas/${idVisita}/reprogramar`, {
      method: "PUT",
      body: cuerpo({ fechaHora, nota }),
    }),
  media: (idServicio) =>
    servicioRequest(`/reservas-privadas/servicio/${idServicio}/media`),
  agregarMedia: (idServicio, datos) =>
    servicioRequest(`/reservas-privadas/servicio/${idServicio}/media`, {
      method: "POST",
      body: cuerpo(datos),
    }),
  eliminarMedia: (idMedia) =>
    servicioRequest(`/reservas-privadas/media/${idMedia}`, {
      method: "DELETE",
    }),
};

// ==========================================
// DOCUMENTOS DE FACTURACION (cliente / proveedor / administrador)
// ==========================================
export const documentosApi = {
  listar: (tipo) => servicioRequest(`/documentos${tipo ? `?tipo=${tipo}` : ""}`),
  descargar: async (idSolicitud, tipo, nombre, idGrupo) => {
    const token = sessionStorage.getItem("eventrix_token");
    const respuesta = await fetch(
      idGrupo ? `${API_ORIGIN}/api/documentos/grupo/${idGrupo}/pdf` : `${API_ORIGIN}/api/documentos/${idSolicitud}/pdf${tipo ? `?tipo=${tipo}` : ""}`,
      { headers: token ? { Authorization: `Bearer ${token}` } : {} },
    );
    if (!respuesta.ok) throw new Error("No fue posible descargar el documento.");
    const url = URL.createObjectURL(await respuesta.blob());
    const a = document.createElement("a");
    a.href = url;
    a.download = `${nombre || "documento"}.pdf`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  },
};

// ==========================================
// TESORERÍA Y REPORTES FINANCIEROS (ADMIN)
// ==========================================

const consulta = (filtros = {}) => {
  const p = new URLSearchParams();
  Object.entries(filtros).forEach(([k, v]) => {
    if (v !== undefined && v !== null && String(v).trim() !== "") p.append(k, String(v).trim());
  });
  const s = p.toString();
  return s ? `?${s}` : "";
};

export const tesoreriaApi = {
  movimientos: (f) => servicioRequest(`/tesoreria/movimientos${consulta(f)}`),
  comisiones: () => servicioRequest("/tesoreria/comisiones"),
  actores: () => servicioRequest("/tesoreria/actores"),
};

// ==========================================
// PAGOS ELECTRÓNICOS (STRIPE CONNECT, MODO DE PRUEBA)
// ==========================================

export const pagosApi = {
  estado: () => servicioRequest("/pagos-stripe/estado"),
  // cliente
  listar: (idSolicitud) => servicioRequest(`/pagos-stripe/solicitud/${idSolicitud}`),
  checkout: (idSolicitud, medio = "TARJETA") =>
    servicioRequest(`/pagos-stripe/solicitud/${idSolicitud}/checkout`, {
      method: "POST",
      body: cuerpo({ medio }),
    }),
  sincronizar: () => servicioRequest("/pagos-stripe/sincronizar", { method: "POST" }),
  pendientesDeEvento: (idEvento) => servicioRequest(`/pagos-stripe/evento/${idEvento}/pendientes`),
  checkoutGrupo: (idsSolicitud, medio = "TARJETA") =>
    servicioRequest("/pagos-stripe/checkout-grupo", { method: "POST", body: cuerpo({ idsSolicitud, medio }) }),
  // proveedor
  miCuenta: () => servicioRequest("/pagos-stripe/proveedor/cuenta"),
  vincularCuenta: () => servicioRequest("/pagos-stripe/proveedor/cuenta/vincular", { method: "POST" }),
  misLiquidaciones: () => servicioRequest("/pagos-stripe/proveedor/liquidaciones"),
  misPagos: () => servicioRequest("/pagos-stripe/proveedor/pagos"),
  // administrador
  resumen: () => servicioRequest("/pagos-stripe/admin/resumen"),
  pagos: (f) => servicioRequest(`/pagos-stripe/admin/pagos${consulta(f)}`),
  liquidaciones: () => servicioRequest("/pagos-stripe/admin/liquidaciones"),
  proveedores: () => servicioRequest("/pagos-stripe/admin/proveedores"),
};

export const reportesFinancierosApi = {
  ver: (tipo, f) => servicioRequest(`/reportes-financieros/${tipo}${consulta(f)}`),
  descargar: async (tipo, formato, f) => {
    const token = sessionStorage.getItem("eventrix_token");
    const respuesta = await fetch(
      `${API_ORIGIN}/api/reportes-financieros/${tipo}/${formato}${consulta(f)}`,
      { headers: token ? { Authorization: `Bearer ${token}` } : {} },
    );
    if (!respuesta.ok) {
      const datos = await respuesta.json().catch(() => null);
      throw new Error(datos?.mensaje || datos?.message || "No fue posible generar el reporte.");
    }
    const url = URL.createObjectURL(await respuesta.blob());
    const a = document.createElement("a");
    a.href = url;
    a.download = `reporte-${tipo}.${formato === "excel" ? "xlsx" : "pdf"}`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  },
};
