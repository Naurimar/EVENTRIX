import { useState, useEffect, useRef, useMemo } from "react";
import BienvenidaModal from "./BienvenidaModal";
import GuiaTour from "./GuiaTour";
import { ModalPolitica } from "../PoliticaPrivacidad";
import {
  Settings,
  House,
  Users,
  CalendarDays,
  UserPlus,
  ClipboardCheck,
  ChartNoAxesCombined,
  Bell,
  LogOut,
  CheckCheck,
  Search,
  Sun,
  Moon,
  Ticket,
  Store,
  PartyPopper,
  Heart,
  Flower2,
  GraduationCap,
  Sparkles,
  Ellipsis,
  ArrowUpRight,
  ArrowRight,
  CircleUserRound,
  Menu,
  X,
  Package,
  Wallet,
  ShoppingCart,
  FileText,
} from "lucide-react";

import ClientesPage from "../../pages/clientes/ClientesPage";
import EventosPage from "../../pages/eventos/EventosPage";
import ReservasPage from "../../pages/Reservas";
import InvitadosPage from "../../pages/Invitados";
import ProveedoresPage from "../../pages/Proveedores";
import SolicitudesProveedorAdmin from "../../pages/SolicitudesProveedorAdmin";
import ReportesPage from "../../pages/Reportes";
import ServiciosPage from "../../pages/Servicios";
import ConfiguracionPage from "../../pages/ConfiguracionPage";
import Tesoreria from "../../pages/Tesoreria";
import ReportesFinancieros from "../../pages/ReportesFinancieros";
import MisLiquidaciones from "../../pages/MisLiquidaciones";
import {
  Inicio,
  Catalogo,
  Seleccion,
  MisEventos,
  MisReservas,
  MisPagos,
  Facturas,
} from "../../pages/cliente/PortalCliente";
import { leerSeleccion, guardarSeleccion } from "../../utils/seleccion";

import {
  notificacionesApi,
  eventosApi,
  perfilesProveedorApi,
  solicitudesServicioApi,
} from "../../services/api";
import imagenInicio from "../../assets/images/hero-eventrix.jpg";
import logoEventrix from "../../assets/images/logo-eventrix.png";
import "./PanelAdmin.css";
import "./PanelAdmin.theme.css";
import "./PanelAdmin.eventrix.css";

const opciones = [
  { id: "resumen", nombre: "Inicio", icono: House },
  { id: "eventos", nombre: "Eventos", icono: CalendarDays },
  { id: "reservas", nombre: "Reservas", icono: Ticket },
  { id: "proveedores", nombre: "Proveedores", icono: Store },
  { id: "servicios", nombre: "Servicios", icono: Package },
  { id: "invitados", nombre: "Invitados", icono: UserPlus },
  { id: "clientes", nombre: "Clientes", icono: Users },
  { id: "solicitudes-proveedor", nombre: "Solicitudes", icono: ClipboardCheck },
  { id: "reportes", nombre: "Reportes", icono: ChartNoAxesCombined },
  { id: "tesoreria", nombre: "Pagos y comisiones", icono: Wallet },
  { id: "reportes-financieros", nombre: "Reportes financieros", icono: ChartNoAxesCombined },
  { id: "mis-liquidaciones", nombre: "Mis liquidaciones", icono: Wallet },
  { id: "catalogo", nombre: "Servicios", icono: Package },
  { id: "seleccion", nombre: "Mi selección", icono: ShoppingCart },
  { id: "pagos", nombre: "Mis pagos", icono: Wallet },
  { id: "facturas", nombre: "Facturas", icono: FileText },
  { id: "configuracion", nombre: "Configuración", icono: Settings },
];

const etiquetasCliente = {
  resumen: "Inicio",
  eventos: "Mis eventos",
  reservas: "Mis reservas",
};

const permisosPorRol = {
  ADMINISTRADOR: [
    "resumen",
    "eventos",
    "reservas",
    "proveedores",
    "servicios",
    "invitados",
    "clientes",
    "solicitudes-proveedor",
    "reportes",
    "tesoreria",
    "reportes-financieros",
    "configuracion",
  ],
  PROVEEDOR: [
    "resumen",
    "servicios",
    "reservas",
    "mis-liquidaciones",
    "configuracion",
  ],
  CLIENTE: [
    "resumen",
    "catalogo",
    "seleccion",
    "eventos",
    "reservas",
    "pagos",
    "facturas",
    "invitados",
    "configuracion",
  ],
};

const etiquetaRol = {
  ADMINISTRADOR: "Administrador",
  PROVEEDOR: "Proveedor",
  CLIENTE: "Cliente",
  ORGANIZADOR: "Organizador",
};

/* ---------- utilidades ---------- */
function variacionMensual(lista, campo) {
  const hoy = new Date();
  const mes = hoy.getMonth();
  const anio = hoy.getFullYear();
  let actual = 0;
  let anterior = 0;

  lista.forEach((item) => {
    const d = new Date(item?.[campo]);
    if (Number.isNaN(d.getTime())) return;
    const m = d.getMonth();
    const a = d.getFullYear();
    if (a === anio && m === mes) actual++;
    else if (
      (a === anio && m === mes - 1) ||
      (mes === 0 && a === anio - 1 && m === 11)
    )
      anterior++;
  });

  return {
    actual,
    pct:
      anterior > 0 ? Math.round(((actual - anterior) / anterior) * 100) : null,
  };
}

function hace(fecha) {
  const d = new Date(fecha);
  if (Number.isNaN(d.getTime())) return "";
  const min = Math.max(0, Math.round((Date.now() - d.getTime()) / 60000));
  if (min < 1) return "Hace un momento";
  if (min < 60) return `Hace ${min} minuto${min === 1 ? "" : "s"}`;
  const h = Math.round(min / 60);
  if (h < 24) return `Hace ${h} hora${h === 1 ? "" : "s"}`;
  const dias = Math.round(h / 24);
  return `Hace ${dias} día${dias === 1 ? "" : "s"}`;
}

function fechaCorta(valor) {
  if (!valor) return "—";
  const d = new Date(`${String(valor).slice(0, 10)}T00:00:00`);
  if (Number.isNaN(d.getTime())) return "—";
  return d
    .toLocaleDateString("es-CO", {
      day: "2-digit",
      month: "short",
      year: "numeric",
    })
    .replace(".", "");
}

function iconoEvento(tipo = "") {
  const t = tipo.toLowerCase();
  if (t.includes("boda") || t.includes("matrimonio")) return Heart;
  if (t.includes("grad")) return GraduationCap;
  if (t.includes("cumple") || t.includes("fiesta")) return PartyPopper;
  return Sparkles;
}

function claseEstado(estado = "") {
  const e = estado.toLowerCase();
  if (e.includes("confirm") || e.includes("aprob") || e.includes("complet"))
    return "ok";
  if (e.includes("cancel") || e.includes("rechaz")) return "mal";
  return "pend";
}

function textoEstado(estado = "") {
  const t = estado.replaceAll("_", " ").toLowerCase();
  return t.charAt(0).toUpperCase() + t.slice(1);
}

/* ---------- componente ---------- */
export default function PanelAdmin({ sesion, cerrarSesion }) {
  const rol = sesion?.rol || "";
  const [verPolitica, setVerPolitica] = useState(false);
  const opcionesVisibles = useMemo(() => {
    const permitidas = permisosPorRol[rol] || [];
    return permitidas
      .map((id) => opciones.find((o) => o.id === id))
      .filter(Boolean)
      .map((o) =>
        rol === "CLIENTE" && etiquetasCliente[o.id]
          ? { ...o, nombre: etiquetasCliente[o.id] }
          : o,
      );
  }, [rol]);
  const claveSeleccion = `eventrix_seleccion_${sesion?.correo ?? sesion?.id ?? sesion?.idUsuario ?? sesion?.email ?? "cliente"}`;
  const [seleccion, setSeleccion] = useState(() => leerSeleccion(claveSeleccion));
  function actualizarSeleccion(lista) {
    setSeleccion(lista);
    guardarSeleccion(claveSeleccion, lista);
  }
  const claveGuia = `${claveSeleccion}_paquete`;
  const [idPlantilla, setIdPlantillaEstado] = useState(() => {
    try { return sessionStorage.getItem(claveGuia) || ""; } catch { return ""; }
  });
  function setIdPlantilla(valor) {
    setIdPlantillaEstado(valor);
    try { sessionStorage.setItem(claveGuia, valor || ""); } catch { /* sin almacenamiento */ }
  }
  function itemDeServicio(s, extra = {}) {
    return {
      idServicio: s.idServicio,
      idTipo: s.idTipo,
      tipoCobro: s.tipoCobro,
      nombre: s.nombre,
      proveedor: s.proveedor,
      precio: s.precio,
      imagenUrl: s.imagenUrl,
      cantidad: 1,
      ...extra,
    };
  }
  function agregarASeleccion(s) {
    if (seleccion.some((x) => x.idServicio === s.idServicio)) return;
    actualizarSeleccion([...seleccion, itemDeServicio(s)]);
    // Con un paquete en curso se sigue eligiendo; sin paquete se va al carrito.
    if (!idPlantilla) setSeccion("seleccion");
  }
  function agregarCombo(c) {
    const nuevos = c.servicios
      .filter((sv) => !seleccion.some((x) => x.idServicio === sv.idServicio))
      .map((sv) => itemDeServicio({ ...sv, proveedor: c.proveedor }, {
        idCombo: c.idCombo,
        nombreCombo: c.nombre,
        descuentoPct: Number(c.descuentoPct),
      }));
    actualizarSeleccion([...seleccion, ...nuevos]);
    setSeccion("seleccion");
  }
  const [seccion, setSeccion] = useState(() => {
    // Al recargar (F5) se vuelve a la sección en la que se estaba.
    try {
      const guardada =
        window.history.state?.evxSeccion ||
        sessionStorage.getItem("eventrix_seccion");
      return guardada && opcionesVisibles.some((o) => o.id === guardada)
        ? guardada
        : "resumen";
    } catch {
      return "resumen";
    }
  });
  const seccionRef = useRef(seccion);
  const [busqueda, setBusqueda] = useState("");
  const [menuAbierto, setMenuAbierto] = useState(false);
  // Administrador: menú vertical. Cliente y proveedor: barra horizontal.
  const horizontal = rol !== "ADMINISTRADOR";
  const [tema, setTema] = useState(() => {
    try {
      return localStorage.getItem("eventrix_tema") === "oscuro"
        ? "oscuro"
        : "claro";
    } catch {
      return "claro";
    }
  });
  const [notificaciones, setNotificaciones] = useState([]);
  const [noLeidas, setNoLeidas] = useState(0);
  const [notificacionesAbiertas, setNotificacionesAbiertas] = useState(false);
  const [errorNotificaciones, setErrorNotificaciones] = useState("");
  const [datos, setDatos] = useState({
    eventos: [],
    reservas: [],
    proveedores: null,
  });
  const notificacionesRef = useRef(null);

  function navegar(id) {
    if (opcionesVisibles.some((opcion) => opcion.id === id)) {
      if (id !== seccionRef.current) {
        try {
          window.history.pushState({ evxSeccion: id }, "");
        } catch {
          /* sin historial */
        }
      }
      setSeccion(id);
    }
    setMenuAbierto(false);
  }

  // Recordar la sección y mantener el historial dentro del panel:
  // "atrás" recorre las secciones visitadas y nunca cierra la sesión.
  useEffect(() => {
    seccionRef.current = seccion;
    try {
      sessionStorage.setItem("eventrix_seccion", seccion);
    } catch {
      /* sin almacenamiento */
    }
  }, [seccion]);

  useEffect(() => {
    try {
      if (!window.history.state?.evxPanel && !window.history.state?.evxSeccion) {
        // Entrada base del panel + entrada de la sección actual.
        window.history.replaceState({ evxPanel: true, evxBase: true }, "");
        window.history.pushState({ evxSeccion: seccionRef.current }, "");
      }
    } catch {
      /* sin historial */
    }

    function alVolver(evento) {
      const estado = evento.state;
      if (estado?.evxSeccion) {
        setSeccion(estado.evxSeccion);
        setMenuAbierto(false);
      } else {
        // Se llegó al inicio del historial del panel: se queda en la sección actual.
        try {
          window.history.pushState({ evxSeccion: seccionRef.current }, "");
        } catch {
          /* sin historial */
        }
      }
    }
    window.addEventListener("popstate", alVolver);
    return () => window.removeEventListener("popstate", alVolver);
  }, []);

  // Regreso desde la pantalla de Stripe: ?pago=ok|cancelado (cliente) o ?stripe=listo|reintentar (proveedor)
  useEffect(() => {
    try {
      const q = new URLSearchParams(window.location.search);
      const destino = q.get("pago") && rol === "CLIENTE" ? "pagos" : q.get("stripe") && rol === "PROVEEDOR" ? "mis-liquidaciones" : null;
      if (destino) {
        setSeccion(destino);
        window.history.replaceState({}, "", window.location.pathname);
      }
    } catch { /* sin acceso a la URL */ }
  }, [rol]);

  function cambiarTema(nuevoTema) {
    if (nuevoTema !== "claro" && nuevoTema !== "oscuro") return;
    setTema(nuevoTema);
    try {
      localStorage.setItem("eventrix_tema", nuevoTema);
    } catch (error) {
      console.error("No fue posible guardar la preferencia visual:", error);
    }
  }

  function buscar(evento) {
    evento.preventDefault();
    const q = busqueda.trim().toLowerCase();
    if (!q) return;
    const coincide = opcionesVisibles.find(({ nombre }) =>
      nombre.toLowerCase().includes(q),
    );
    if (coincide) {
      navegar(coincide.id);
      setBusqueda("");
    }
  }

  async function cargarNotificaciones() {
    try {
      const [lista, contador] = await Promise.all([
        notificacionesApi.listar(),
        notificacionesApi.contarNoLeidas(),
      ]);
      setNotificaciones(Array.isArray(lista) ? lista : []);
      setNoLeidas(Number(contador?.noLeidas || 0));
      setErrorNotificaciones("");
    } catch (error) {
      console.error("Error al cargar notificaciones:", error);
      setErrorNotificaciones(
        error.message || "No fue posible cargar las notificaciones.",
      );
    }
  }

  useEffect(() => {
    let activo = true;

    const consultarNotificaciones = async () => {
      try {
        const [lista, contador] = await Promise.all([
          notificacionesApi.listar(),
          notificacionesApi.contarNoLeidas(),
        ]);

        if (!activo) return;

        setNotificaciones(Array.isArray(lista) ? lista : []);
        setNoLeidas(Number(contador?.noLeidas || 0));
        setErrorNotificaciones("");
      } catch (error) {
        if (!activo) return;
        console.error("Error al cargar notificaciones:", error);
        setErrorNotificaciones(
          error.message || "No fue posible cargar las notificaciones.",
        );
      }
    };

    consultarNotificaciones();
    const intervalo = setInterval(consultarNotificaciones, 30000);

    return () => {
      activo = false;
      clearInterval(intervalo);
    };
  }, []);

  useEffect(() => {
    if (seccion !== "resumen") return undefined;

    let activo = true;

    async function cargarResumen() {
      const [ev, re, pr] = await Promise.allSettled([
        eventosApi.listar(),
        rol === "CLIENTE"
          ? solicitudesServicioApi
              .misEventos()
              .then((l) =>
                l.flatMap((e) =>
                  Array.from({ length: Number(e.total) }, () => ({})),
                ),
              )
          : solicitudesServicioApi.recibidas(),
        perfilesProveedorApi.listarAprobados(),
      ]);

      if (!activo) return;

      const lista = (r) =>
        r.status === "fulfilled" && Array.isArray(r.value) ? r.value : null;

      setDatos({
        eventos: lista(ev) || [],
        reservas: lista(re) || [],
        proveedores: lista(pr) ? lista(pr).length : null,
      });
    }

    cargarResumen();

    return () => {
      activo = false;
    };
  }, [seccion, rol]);

  useEffect(() => {
    function cerrarAlHacerClicFuera(evento) {
      if (
        notificacionesRef.current &&
        !notificacionesRef.current.contains(evento.target)
      ) {
        setNotificacionesAbiertas(false);
      }
    }
    document.addEventListener("mousedown", cerrarAlHacerClicFuera);
    return () =>
      document.removeEventListener("mousedown", cerrarAlHacerClicFuera);
  }, []);

  async function abrirNotificacion(notificacion) {
    try {
      if (!notificacion.leida) {
        await notificacionesApi.marcarLeida(notificacion.idNotificacion);
      }
      await cargarNotificaciones();
      setNotificacionesAbiertas(false);

      const tipo = notificacion.tipo;
      if (notificacion.referenciaTipo === "SOLICITUD_PROVEEDOR") {
        navegar("solicitudes-proveedor");
      } else if (tipo === "COMPROBANTE") {
        navegar(rol === "ADMINISTRADOR" ? "tesoreria" : "reservas");
      } else if (tipo === "PAGO") {
        navegar(rol === "CLIENTE" ? "pagos" : rol === "PROVEEDOR" ? "mis-liquidaciones" : "tesoreria");
      } else if (tipo === "FACTURA") {
        navegar(rol === "CLIENTE" ? "facturas" : rol === "PROVEEDOR" ? "mis-liquidaciones" : "tesoreria");
      } else if (tipo === "TRANSFERENCIA") {
        navegar(rol === "PROVEEDOR" ? "mis-liquidaciones" : "tesoreria");
      } else if (
        notificacion.referenciaTipo === "RESERVA" ||
        notificacion.referenciaTipo === "SERVICIO"
      ) {
        navegar("reservas");
      }
    } catch (error) {
      console.error("Error al abrir notificación:", error);
      setErrorNotificaciones(
        error.message || "No fue posible abrir la notificación.",
      );
    }
  }

  async function marcarTodasLeidas() {
    try {
      await notificacionesApi.marcarTodasLeidas();
      await cargarNotificaciones();
    } catch (error) {
      console.error("Error al marcar notificaciones:", error);
      setErrorNotificaciones(
        error.message || "No fue posible actualizar las notificaciones.",
      );
    }
  }

  function fechaNotificacion(fecha) {
    if (!fecha) return "";
    const valor = new Date(fecha);
    if (Number.isNaN(valor.getTime())) return "";
    return valor.toLocaleString("es-CO", {
      dateStyle: "short",
      timeStyle: "short",
    });
  }

  /* ---- datos del inicio ---- */
  const resumen = useMemo(() => {
    const ev = variacionMensual(datos.eventos, "fecha");
    const re = variacionMensual(datos.reservas, "fechaServicio");
    const invitados = datos.eventos.reduce(
      (t, e) => t + Number(e.numInvitados || 0),
      0,
    );

    const tarjetas = [
      {
        id: "eventos",
        nombre: "Eventos",
        valor: datos.eventos.length,
        icono: CalendarDays,
        ...ev,
      },
      {
        id: "reservas",
        nombre: "Reservas",
        valor: datos.reservas.length,
        icono: Ticket,
        ...(rol === "CLIENTE" ? { actual: null, pct: null } : re),
      },
      {
        id: "proveedores",
        nombre: "Proveedores",
        valor: datos.proveedores,
        icono: Store,
        actual: null,
        pct: null,
      },
      {
        id: "invitados",
        nombre: "Invitados",
        valor: invitados,
        icono: Users,
        actual: null,
        pct: null,
      },
    ];

    return tarjetas.filter((t) => opcionesVisibles.some((o) => o.id === t.id));
  }, [datos, rol, opcionesVisibles]);

  const proximos = useMemo(() => {
    const hoy = new Date().toISOString().slice(0, 10);
    return datos.eventos
      .filter((e) => e.fecha && String(e.fecha).slice(0, 10) >= hoy)
      .sort((a, b) => String(a.fecha).localeCompare(String(b.fecha)))
      .slice(0, 3);
  }, [datos]);

  const nombrePila = (sesion?.nombre || "").trim().split(" ")[0];

  const herramientas = (
    <div className="evx-topbar-derecha">
      <div className="evx-tema" role="group" aria-label="Tema visual">
        <button
          type="button"
          className={tema === "claro" ? "activo" : ""}
          onClick={() => cambiarTema("claro")}
          aria-label="Modo claro"
          aria-pressed={tema === "claro"}
        >
          <Sun size={16} />
        </button>
        <button
          type="button"
          className={tema === "oscuro" ? "activo" : ""}
          onClick={() => cambiarTema("oscuro")}
          aria-label="Modo oscuro"
          aria-pressed={tema === "oscuro"}
        >
          <Moon size={16} />
        </button>
      </div>

      <div className="panel-notificaciones-contenedor" ref={notificacionesRef}>
        <button
          type="button"
          className="evx-campana"
          title="Notificaciones"
          aria-label={`Notificaciones: ${noLeidas} sin leer`}
          aria-expanded={notificacionesAbiertas}
          onClick={() => {
            setNotificacionesAbiertas(!notificacionesAbiertas);
            if (!notificacionesAbiertas) cargarNotificaciones();
          }}
        >
          <Bell size={21} />
          {noLeidas > 0 && (
            <span className="evx-campana-punto">
              {noLeidas > 9 ? "9+" : noLeidas}
            </span>
          )}
        </button>

        {notificacionesAbiertas && (
          <div
            className="panel-notificaciones-menu"
            role="dialog"
            aria-label="Centro de notificaciones"
          >
            <div className="panel-notificaciones-cabecera">
              <div>
                <strong>Notificaciones</strong>
                <small>{noLeidas} sin leer</small>
              </div>
              <button
                type="button"
                className="panel-notificaciones-leer-todas"
                onClick={marcarTodasLeidas}
                disabled={noLeidas === 0}
                title="Marcar todas como leídas"
              >
                <CheckCheck size={17} />
                <span>Leer todas</span>
              </button>
            </div>

            {errorNotificaciones && (
              <p className="panel-notificaciones-error">
                {errorNotificaciones}
              </p>
            )}

            <div className="panel-notificaciones-lista">
              {notificaciones.length === 0 ? (
                <div className="panel-notificaciones-vacias">
                  <Bell size={25} />
                  <span>No tienes notificaciones todavía.</span>
                </div>
              ) : (
                notificaciones.map((n) => (
                  <button
                    type="button"
                    key={n.idNotificacion}
                    className={`panel-notificacion-item ${!n.leida ? "no-leida" : ""}`}
                    onClick={() => abrirNotificacion(n)}
                  >
                    <span className="panel-notificacion-indicador" />
                    <span className="panel-notificacion-contenido">
                      <strong>{n.titulo}</strong>
                      <span>{n.mensaje}</span>
                      <small>{fechaNotificacion(n.fechaCreacion)}</small>
                    </span>
                  </button>
                ))
              )}
            </div>
          </div>
        )}
      </div>

      <span className="evx-divisor" aria-hidden="true" />

      <div className="evx-perfil">
        <span className="evx-avatar">
          <CircleUserRound size={30} strokeWidth={1.5} />
        </span>
        <span className="evx-perfil-datos">
          <strong>{sesion?.nombre || "Mi cuenta"}</strong>
          <small>{etiquetaRol[rol] || "Usuario"}</small>
        </span>
      </div>

      <button
        type="button"
        className="evx-salir"
        onClick={cerrarSesion}
        title="Cerrar sesión"
        aria-label="Cerrar sesión"
      >
        <LogOut size={19} />
      </button>
    </div>
  );

  const marca = (
    <button
      type="button"
      className="evx-marca"
      onClick={() => navegar("resumen")}
      aria-label="Ir al inicio de EVENTRIX"
    >
      <span className="evx-marca-logo">
        <img src={logoEventrix} alt="" />
      </span>
      <span className="evx-marca-texto">
        <strong>EVENTRIX</strong>
        <small>Gestión de Eventos</small>
      </span>
    </button>
  );

  const enlaces = opcionesVisibles.map(({ id, nombre, icono: Icono }) => (
    <button
      key={id}
      type="button"
      title={nombre}
      data-guia={id}
      className={`evx-nav-item ${seccion === id ? "activo" : ""}`}
      onClick={() => navegar(id)}
      aria-current={seccion === id ? "page" : undefined}
    >
      <Icono size={20} strokeWidth={1.7} />
      <span>{nombre}</span>
      {id === "seleccion" && seleccion.length > 0 && (
        <b className="evx-nav-contador">{seleccion.length}</b>
      )}
    </button>
  ));

  return (
    <main
      className={`panel-admin evx-shell ${horizontal ? "evx-horizontal" : "evx-lateral"}`}
      data-tema={tema}
      data-rol={rol}
    >
      {/* ===== MENÚ LATERAL VERTICAL (administrador) ===== */}
      {!horizontal && (
        <>
          <aside className={`evx-sidebar ${menuAbierto ? "abierto" : ""}`}>
            {marca}
            <nav className="evx-nav" aria-label="Navegación principal">
              {enlaces}
            </nav>

            <svg
              className="evx-sidebar-onda"
              viewBox="0 0 220 150"
              preserveAspectRatio="none"
              aria-hidden="true"
            >
              <defs>
                <linearGradient id="evxOro" x1="0" y1="1" x2="1" y2="0">
                  <stop offset="0" stopColor="#B8860B" stopOpacity=".15" />
                  <stop offset=".55" stopColor="#E8C14F" />
                  <stop offset="1" stopColor="#FFF0B0" />
                </linearGradient>
              </defs>
              <path
                d="M0,118 C45,108 90,92 135,62 C165,42 195,28 220,20 L220,34 C190,44 160,62 130,84 C90,112 45,128 0,134 Z"
                fill="url(#evxOro)"
              />
              <path
                d="M0,140 C60,134 120,118 170,88 C192,75 208,64 220,56 L220,150 L0,150 Z"
                fill="rgba(255,255,255,.04)"
              />
            </svg>
          </aside>
          {menuAbierto && (
            <div className="evx-velo" onClick={() => setMenuAbierto(false)} />
          )}
        </>
      )}

      {/* ===== ZONA PRINCIPAL ===== */}
      <div className="evx-principal">
        {horizontal ? (
          <header className="evx-hbar">
            {marca}
            <nav
              className={`evx-hnav ${menuAbierto ? "abierto" : ""}`}
              aria-label="Navegación principal"
            >
              {enlaces}
            </nav>
            {herramientas}
            <button
              type="button"
              className="evx-burger evx-burger-h"
              onClick={() => setMenuAbierto(!menuAbierto)}
              aria-label="Abrir menú"
              aria-expanded={menuAbierto}
            >
              {menuAbierto ? <X size={22} /> : <Menu size={22} />}
            </button>
          </header>
        ) : (
          <header className="evx-topbar">
            <button
              type="button"
              className="evx-burger"
              onClick={() => setMenuAbierto(!menuAbierto)}
              aria-label="Abrir menú"
              aria-expanded={menuAbierto}
            >
              {menuAbierto ? <X size={22} /> : <Menu size={22} />}
            </button>

            <form className="evx-buscador" onSubmit={buscar} role="search">
              <Search size={18} />
              <input
                type="search"
                placeholder="Buscar en EVENTRIX..."
                aria-label="Buscar módulo en EVENTRIX"
                value={busqueda}
                onChange={(e) => setBusqueda(e.target.value)}
              />
            </form>

            {herramientas}
          </header>
        )}

        <section className="panel-contenido evx-contenido">
          {seccion === "resumen" && rol === "CLIENTE" ? (
            <Inicio
              nombre={nombrePila}
              seleccion={seleccion}
              irA={navegar}
            />
          ) : seccion === "resumen" ? (
            <div className="evx-inicio">
              <section className="evx-banner">
                <div className="evx-banner-icono">
                  <CalendarDays size={38} strokeWidth={1.5} />
                </div>
                <div className="evx-banner-texto">
                  <h1>
                    ¡Hola{nombrePila ? `, ${nombrePila}` : ""}! Bienvenido a
                    EVENTRIX <span aria-hidden="true">👋</span>
                  </h1>
                  <p>Plataforma de gestión y organización de eventos</p>
                </div>
                <div
                  className="evx-banner-imagen"
                  style={{ backgroundImage: `url(${imagenInicio})` }}
                />
              </section>

              <section className="evx-stats">
                {resumen.map(
                  ({ id, nombre, valor, icono: Icono, pct, actual }) => (
                    <button
                      type="button"
                      key={id}
                      className="evx-stat"
                      onClick={() => navegar(id)}
                    >
                      <span className="evx-stat-icono">
                        <Icono size={26} strokeWidth={1.6} />
                      </span>
                      <span className="evx-stat-datos">
                        <small>{nombre}</small>
                        <strong>
                          {valor === null ? "—" : valor.toLocaleString("es-CO")}
                        </strong>
                        <em className={pct !== null && pct < 0 ? "baja" : ""}>
                          {pct !== null ? (
                            <>
                              <ArrowUpRight size={14} /> {pct > 0 ? "+" : ""}
                              {pct}% respecto al mes anterior
                            </>
                          ) : actual !== null ? (
                            <>
                              <ArrowUpRight size={14} /> {actual} este mes
                            </>
                          ) : (
                            "Total en el sistema"
                          )}
                        </em>
                      </span>
                    </button>
                  ),
                )}
              </section>

              <div className="evx-doble">
                <article className="evx-panel">
                  <header>
                    <h2>
                      <span className="evx-panel-icono">
                        <Bell size={18} />
                      </span>{" "}
                      Actividad reciente
                    </h2>
                    <button
                      type="button"
                      onClick={() => setNotificacionesAbiertas(true)}
                    >
                      Ver toda la actividad <ArrowRight size={15} />
                    </button>
                  </header>

                  {notificaciones.length === 0 ? (
                    <p className="evx-vacio">Aún no hay actividad reciente.</p>
                  ) : (
                    <ul className="evx-linea">
                      {notificaciones.slice(0, 4).map((n) => (
                        <li key={n.idNotificacion}>
                          <span className="evx-linea-icono">
                            <Sparkles size={17} />
                          </span>
                          <div>
                            <strong>{n.mensaje || n.titulo}</strong>
                            <small>{hace(n.fechaCreacion)}</small>
                          </div>
                        </li>
                      ))}
                    </ul>
                  )}
                </article>

                <article className="evx-panel">
                  <header>
                    <h2>
                      <span className="evx-panel-icono">
                        <CalendarDays size={18} />
                      </span>{" "}
                      Próximos eventos
                    </h2>
                    {opcionesVisibles.some((o) => o.id === "eventos") && (
                      <button type="button" onClick={() => navegar("eventos")}>
                        Ver agenda <ArrowRight size={15} />
                      </button>
                    )}
                  </header>

                  {proximos.length === 0 ? (
                    <p className="evx-vacio">
                      No hay eventos próximos programados.
                    </p>
                  ) : (
                    <ul className="evx-eventos">
                      {proximos.map((e) => {
                        const Icono = iconoEvento(e.tipo);
                        return (
                          <li key={e.idEvento}>
                            <span className="evx-evento-miniatura">
                              <Icono size={26} strokeWidth={1.5} />
                            </span>
                            <div className="evx-evento-info">
                              <strong>{e.nombre}</strong>
                              <small>
                                <CalendarDays size={14} /> {fechaCorta(e.fecha)}
                                <Users size={14} />{" "}
                                {Number(e.numInvitados || 0)} invitados
                              </small>
                            </div>
                            <span
                              className={`evx-pildora ${claseEstado(e.estado)}`}
                            >
                              {textoEstado(e.estado)}
                            </span>
                            <Ellipsis size={18} className="evx-mas" />
                          </li>
                        );
                      })}
                    </ul>
                  )}
                </article>
              </div>
            </div>
          ) : seccion === "clientes" ? (
            <ClientesPage />
          ) : seccion === "catalogo" ? (
            <Catalogo seleccion={seleccion} agregar={agregarASeleccion} agregarCombo={agregarCombo} idPlantilla={idPlantilla} setIdPlantilla={setIdPlantilla} irA={navegar} />
          ) : seccion === "seleccion" ? (
            <Seleccion
              seleccion={seleccion}
              cambiarCantidad={(id, c) =>
                actualizarSeleccion(
                  seleccion.map((s) => (s.idServicio === id ? { ...s, cantidad: c } : s)),
                )
              }
              quitar={(id) => {
                const item = seleccion.find((s) => s.idServicio === id);
                // Un combo se contrata completo: al quitar uno se quitan todos.
                actualizarSeleccion(
                  seleccion.filter((s) =>
                    item?.idCombo ? s.idCombo !== item.idCombo : s.idServicio !== id,
                  ),
                );
              }}
              vaciar={() => { actualizarSeleccion([]); setIdPlantilla(""); }}
              idPlantilla={idPlantilla}
              irA={navegar}
            />
          ) : seccion === "pagos" ? (
            <MisPagos />
          ) : seccion === "facturas" ? (
            <Facturas />
          ) : seccion === "eventos" && rol === "CLIENTE" ? (
            <MisEventos rol={rol} irA={navegar} />
          ) : seccion === "reservas" && rol === "CLIENTE" ? (
            <MisReservas />
          ) : seccion === "eventos" ? (
            <EventosPage rol={rol} />
          ) : seccion === "reservas" ? (
            <ReservasPage rol={rol} />
          ) : seccion === "invitados" ? (
            <InvitadosPage rol={rol} />
          ) : seccion === "proveedores" ? (
            <ProveedoresPage />
          ) : seccion === "solicitudes-proveedor" ? (
            <SolicitudesProveedorAdmin />
          ) : seccion === "servicios" ? (
            <ServiciosPage rol={rol} />
          ) : seccion === "reportes" ? (
            <ReportesPage />
          ) : seccion === "tesoreria" ? (
            <Tesoreria />
          ) : seccion === "reportes-financieros" ? (
            <ReportesFinancieros />
          ) : seccion === "mis-liquidaciones" ? (
            <MisLiquidaciones />
          ) : seccion === "configuracion" ? (
            <ConfiguracionPage tema={tema} onCambiarTema={cambiarTema} />
          ) : null}
        </section>

        {horizontal && (
          <footer className="evx-pie-portal">
            <Flower2 size={34} strokeWidth={1.4} />
            <span className="evx-pie-gracias">Tu evento, nuestra pasión</span>
            <button type="button" className="evx-pie-politica" onClick={() => setVerPolitica(true)}>
              Política de privacidad
            </button>
            <i aria-hidden="true" />
          </footer>
        )}
      </div>

      <BienvenidaModal />
      {verPolitica && <ModalPolitica onCerrar={() => setVerPolitica(false)} />}
      {(rol === "CLIENTE" || rol === "PROVEEDOR") && (
        <GuiaTour navegar={navegar} rol={rol} usuarioId={sesion?.correo ?? sesion?.id ?? sesion?.idUsuario ?? sesion?.email ?? "u"} />
      )}
    </main>
  );
}
