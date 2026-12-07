import { useCallback, useEffect, useMemo, useState } from "react";
import {
  Ticket,
  Check,
  X,
  Lock,
  Star,
  Search,
  Store,
  CalendarDays,
  Users,
  MapPin,
  Pencil,
  ArrowLeft,
  ArrowRight,
  CreditCard,
  Plus,
  ClipboardList,
  MessageCircle,
} from "lucide-react";
import { serviciosApi, solicitudesServicioApi } from "../services/api";
import { Estado, Estrellas, Foto } from "./servicios/comunes";
import { moneda, COBROS, fechaCorta } from "./servicios/utilidades";
import Pagos from "./Pagos";
import NuevoEventoCliente from "./NuevoEventoCliente";
import ReservaPrivada from "./ReservaPrivada";
import "../styles/Servicios.css";
import { useNotificaciones } from "../context/NotificacionesContext";
import Selector from "../components/Selector";
import {
  AvisosReserva,
  ModalMotivo,
  ModalCambioFecha,
  BotonCambioFecha,
  AccionesCambioFecha,
} from "../components/PlazosReserva";
import { diaCorto } from "../utils/plazos";

/* =====================================================================
   PROVEEDOR / ADMINISTRADOR: reservas (solicitudes) recibidas
   ===================================================================== */
const FILTROS = [
  ["TODAS", "Todas"],
  ["PENDIENTE", "Pendientes"],
  ["CONFIRMADA", "Confirmadas"],
  ["EN_EJECUCION", "En ejecución"],
  ["FINALIZADA", "Finalizadas"],
  ["CERRADAS", "Rechazadas / canceladas"],
];

/* ---------- cancelación de reservas aceptadas (con razón y aprobación) ---------- */
function CancelacionAcciones({ r, miRol, onSolicitar, onResolver }) {
  if (!["CONFIRMADA", "EN_EJECUCION"].includes(r.estado)) return null;
  const esAdmin = miRol === "ADMINISTRADOR";
  if (r.cancelacionEstado !== "SOLICITADA") {
    if (esAdmin) return null;
    if (miRol === "CLIENTE" && r.modificable === false) return null;
    return (
      <button type="button" className="sv-btn mal" onClick={() => onSolicitar(r)}>
        Solicitar cancelación
      </button>
    );
  }
  const loPidioOtro = r.cancelacionPorRol && r.cancelacionPorRol !== miRol;
  return (
    <>
      <small className="sv-motivo">
        Cancelación solicitada{r.cancelacionPorRol ? ` por el ${r.cancelacionPorRol.toLowerCase()}` : ""}: {r.cancelacionMotivo}
      </small>
      {esAdmin || loPidioOtro ? (
        <>
          <button type="button" className="sv-btn oro" onClick={() => onResolver(r, "ACEPTAR")}>
            {esAdmin ? "Aprobar cancelación" : "Aceptar cancelación"}
          </button>
          <button type="button" className="sv-btn" onClick={() => onResolver(r, "RECHAZAR")}>
            Rechazar cancelación
          </button>
        </>
      ) : (
        <small>Esperando respuesta…</small>
      )}
    </>
  );
}

function ModalCancelacion({ reserva, onCerrar, onEnviar }) {
  const [motivo, setMotivo] = useState("");
  const [enviando, setEnviando] = useState(false);
  const corto = motivo.trim().length < 10;
  return (
    <div className="eventrix-modal-overlay" role="presentation">
      <form
        className="eventrix-modal"
        role="dialog"
        aria-modal="true"
        onSubmit={async (e) => {
          e.preventDefault();
          if (corto) return;
          setEnviando(true);
          const ok = await onEnviar(reserva, motivo.trim());
          setEnviando(false);
          if (ok) onCerrar();
        }}
      >
        <div className="eventrix-modal-icono"><X size={30} /></div>
        <h3>Solicitar cancelación</h3>
        <p>
          «{reserva.servicio}» ya fue aceptado, así que la cancelación debe ser aprobada por el administrador
          o aceptada por la otra parte. Cuéntanos la razón.
        </p>
        <textarea
          value={motivo}
          onChange={(e) => setMotivo(e.target.value)}
          rows={4}
          maxLength={300}
          placeholder="Razón de la cancelación (mínimo 10 caracteres)"
          aria-label="Razón de la cancelación"
        />
        <small className="evx-contador">{motivo.trim().length < 10 ? `Escribe al menos 10 caracteres (${motivo.trim().length}/10)` : `${motivo.length}/300`}</small>
        <div className="eventrix-modal-acciones">
          <button type="button" className="eventrix-modal-cancelar" onClick={onCerrar}>Volver</button>
          <button type="submit" className="reservas-modal-eliminar" disabled={corto || enviando}>Enviar solicitud</button>
        </div>
      </form>
    </div>
  );
}

function VistaRecibidas({ rol }) {
  const { notificar, confirmar } = useNotificaciones();
  const esAdmin = rol === "ADMINISTRADOR";
  const [lista, setLista] = useState([]);
  const [filtro, setFiltro] = useState("TODAS");
  const [pagos, setPagos] = useState(null);
  const [privada, setPrivada] = useState(null);
  const [rechazoId, setRechazoId] = useState(null);
  const [motivoRechazo, setMotivoRechazo] = useState("");
  const [pidiendoCancelar, setPidiendoCancelar] = useState(null);
  const [rechazandoCancelacion, setRechazandoCancelacion] = useState(null);
  const [rechazandoCambio, setRechazandoCambio] = useState(null);

  const cargar = useCallback(async () => {
    try {
      const datos = await solicitudesServicioApi.recibidas();
      setLista(datos);
    } catch (e) {
      notificar(e.message || "No fue posible cargar las reservas.", "error");
    }
  }, [notificar]);

  useEffect(() => {
    let activo = true;

    Promise.resolve()
      .then(() => solicitudesServicioApi.recibidas())
      .then((datos) => {
        if (activo) setLista(datos);
      })
      .catch((e) => {
        if (activo) {
          notificar(e.message || "No fue posible cargar las reservas.", "error");
        }
      });

    return () => {
      activo = false;
    };
  }, [notificar]);

  const visibles = lista.filter((r) =>
    filtro === "TODAS"
      ? true
      : filtro === "CERRADAS"
        ? ["RECHAZADA", "CANCELADA"].includes(r.estado)
        : r.estado === filtro,
  );
  const pendientes = lista.filter((r) => r.estado === "PENDIENTE").length;

  const responder = async (id, estado, motivo = null) => {
    const esRechazo = estado === "RECHAZADA";
    const aceptado = await confirmar({
      titulo: esRechazo ? "Rechazar reserva" : "Aceptar reserva",
      mensaje: esRechazo
        ? "¿Confirmas el rechazo de esta solicitud?"
        : "¿Confirmas que deseas aceptar esta solicitud?",
      confirmarTexto: esRechazo ? "Sí, rechazar" : "Sí, aceptar",
      cancelarTexto: "Cancelar",
      tipo: "warning",
    });
    if (!aceptado) return false;

    try {
      await solicitudesServicioApi.responder(id, estado, motivo);
      await cargar();
      notificar(
        esRechazo ? "Solicitud rechazada correctamente." : "Solicitud aceptada correctamente.",
        "success",
      );
      return true;
    } catch (e) {
      notificar(e.message || "No fue posible responder la solicitud.", "error");
      return false;
    }
  };

  const solicitarCancelacion = async (r, motivo) => {
    try {
      await solicitudesServicioApi.solicitarCancelacion(r.idSolicitud, motivo);
      await cargar();
      notificar("Solicitud de cancelación enviada. Queda pendiente de respuesta.", "success");
      return true;
    } catch (e) {
      notificar(e.message || "No fue posible enviar la solicitud.", "error");
      return false;
    }
  };

  const resolverCancelacion = async (r, accion, motivo = null) => {
    const aprobar = accion === "ACEPTAR";
    // Quien rechaza una cancelación explica por qué (por ejemplo, que ya tiene todo preparado).
    if (!aprobar && !esAdmin && motivo === null) {
      setRechazandoCancelacion(r);
      return false;
    }
    if (motivo === null) {
      const ok = await confirmar({
        titulo: aprobar ? "Aprobar cancelación" : "Rechazar cancelación",
        mensaje: aprobar
          ? "La reserva se cancelará y la fecha quedará libre. ¿Confirmas?"
          : "La reserva seguirá vigente. ¿Confirmas el rechazo?",
        confirmarTexto: aprobar ? "Sí, aprobar" : "Sí, rechazar",
        cancelarTexto: "Volver",
        tipo: "warning",
      });
      if (!ok) return false;
    }
    try {
      await solicitudesServicioApi.resolverCancelacion(r.idSolicitud, accion, motivo);
      await cargar();
      notificar(aprobar ? "Cancelación aprobada." : "Cancelación rechazada. Se le avisó al cliente.", "success");
      return true;
    } catch (e) {
      notificar(e.message || "No fue posible resolver la cancelación.", "error");
      return false;
    }
  };

  const resolverCambio = async (r, accion, motivo = null) => {
    const aceptar = accion === "ACEPTAR";
    if (aceptar) {
      const ok = await confirmar({
        titulo: "Aceptar cambio de fecha",
        mensaje: `«${r.servicio}» pasará al ${diaCorto(r.cambioFechaNueva)} y quedará reservado ese día. ¿Confirmas?`,
        confirmarTexto: "Sí, aceptar",
        cancelarTexto: "Volver",
        tipo: "warning",
      });
      if (!ok) return false;
    }
    try {
      await solicitudesServicioApi.resolverCambioFecha(r.idSolicitud, accion, motivo);
      await cargar();
      notificar(aceptar ? "Cambio de fecha aceptado. Se le avisó al cliente." : "Cambio de fecha rechazado. Se le avisó al cliente.", "success");
      return true;
    } catch (e) {
      notificar(e.message || "No fue posible responder el cambio de fecha.", "error");
      return false;
    }
  };

  const avance = async (id, estado) => {
    const finalizar = estado === "FINALIZADA";
    const aceptado = await confirmar({
      titulo: finalizar ? "Finalizar servicio" : "Iniciar servicio",
      mensaje: finalizar
        ? "¿Confirmas que el servicio ha finalizado?"
        : "¿Confirmas que deseas iniciar este servicio?",
      confirmarTexto: finalizar ? "Finalizar" : "Iniciar",
      cancelarTexto: "Cancelar",
      tipo: "warning",
    });
    if (!aceptado) return;

    try {
      await solicitudesServicioApi.avance(id, estado);
      await cargar();
      notificar(
        finalizar ? "Servicio finalizado correctamente." : "Servicio iniciado correctamente.",
        "success",
      );
    } catch (e) {
      notificar(e.message || "No fue posible actualizar el servicio.", "error");
    }
  };

  return (
    <section className="sv">
      <header className="sv-cab">
        <div>
          <h2>
            <Ticket size={30} /> Reservas
          </h2>
          <p>
            {esAdmin
              ? "Todas las reservas de servicios de EVENTRIX."
              : "Solicitudes de los clientes para tus servicios. Acéptalas, recházalas o déjalas pendientes."}
          </p>
        </div>
        {pendientes > 0 && !esAdmin && (
          <span className="sv-estado pendiente">
            {pendientes} por responder
          </span>
        )}
      </header>



      <div className="sv-chips">
        {FILTROS.map(([id, nombre]) => (
          <button
            type="button"
            key={id}
            className={filtro === id ? "activo" : ""}
            onClick={() => setFiltro(id)}
          >
            {nombre}
          </button>
        ))}
      </div>

      {visibles.length === 0 ? (
        <p className="sv-vacio">No hay reservas en esta vista.</p>
      ) : (
        <div className="sv-tabla">
          <table>
            <thead>
              <tr>
                <th>Código</th>
                <th>Evento</th>
                <th>Fecha</th>
                <th>Servicio</th>
                <th>Cliente</th>
                <th>Valor</th>
                <th>Pagado</th>
                <th>Estado</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {visibles.map((r) => (
                <tr key={r.idSolicitud}>
                  <td data-label="Código">{r.codigo}</td>
                  <td data-label="Evento">{r.evento}</td>
                  <td data-label="Fecha">{fechaCorta(r.fechaServicio)}</td>
                  <td data-label="Servicio">
                    {r.servicio}
                    <br />
                    <small>
                      {r.categoria} · {r.cantidad} und.
                    </small>
                  </td>
                  <td data-label="Cliente">{r.cliente}</td>
                  <td data-label="Valor">{moneda(r.subtotal)}</td>
                  <td data-label="Pagado">{moneda(r.pagado)}</td>
                  <td data-label="Estado">
                    <Estado valor={r.estado} />
                    {r.motivo && (
                      <small className="sv-motivo">{r.motivo}</small>
                    )}
                    <AvisosReserva r={r} vista="proveedor" estilo="sv" />
                  </td>
                  <td className="sv-acc">
                    {!esAdmin && r.estado === "PENDIENTE" && (
                      <>
                        <button
                          type="button"
                          className="sv-btn oro"
                          onClick={() => responder(r.idSolicitud, "CONFIRMADA")}
                        >
                          <Check size={15} /> Aceptar
                        </button>
                        <button
                          type="button"
                          className="sv-btn mal"
                          onClick={() => { setRechazoId(r.idSolicitud); setMotivoRechazo(""); }}
                        >
                          <X size={15} /> Rechazar
                        </button>
                      </>
                    )}
                    {!esAdmin && r.estado === "CONFIRMADA" && (
                      <button
                        type="button"
                        className="sv-btn"
                        onClick={() => avance(r.idSolicitud, "EN_EJECUCION")}
                      >
                        Iniciar servicio
                      </button>
                    )}
                    <CancelacionAcciones
                      r={r}
                      miRol={rol}
                      onSolicitar={setPidiendoCancelar}
                      onResolver={resolverCancelacion}
                    />
                    <AccionesCambioFecha
                      r={r}
                      onAceptar={(x) => resolverCambio(x, "ACEPTAR")}
                      onRechazar={(x) => (esAdmin ? resolverCambio(x, "RECHAZAR") : setRechazandoCambio(x))}
                    />
                    {!esAdmin && r.estado === "EN_EJECUCION" && (
                      <button
                        type="button"
                        className="sv-btn oro"
                        onClick={() => avance(r.idSolicitud, "FINALIZADA")}
                      >
                        Finalizar
                      </button>
                    )}
                    {["CONFIRMADA", "EN_EJECUCION", "FINALIZADA"].includes(
                      r.estado,
                    ) && (
                      <button
                        type="button"
                        className="sv-btn"
                        onClick={() => setPagos(r)}
                      >
                        <CreditCard size={15} /> Pagos
                      </button>
                    )}{" "}
                    {!esAdmin &&
                      ["CONFIRMADA", "EN_EJECUCION", "FINALIZADA"].includes(
                        r.estado,
                      ) && (
                        <button
                          type="button"
                          className="sv-btn"
                          onClick={() => setPrivada(r)}
                        >
                          <MessageCircle size={15} /> Coordinación
                        </button>
                      )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {pidiendoCancelar && (
        <ModalCancelacion
          reserva={pidiendoCancelar}
          onCerrar={() => setPidiendoCancelar(null)}
          onEnviar={solicitarCancelacion}
        />
      )}

      {rechazandoCancelacion && (
        <ModalMotivo
          titulo="Rechazar cancelación"
          texto={`Cuéntale al cliente por qué no se puede cancelar «${rechazandoCancelacion.servicio}» (por ejemplo, que ya tienes todo preparado). Le llegará este mensaje.`}
          placeholder="Razón del rechazo (mínimo 10 caracteres)"
          boton="Rechazar cancelación"
          onCerrar={() => setRechazandoCancelacion(null)}
          onEnviar={(motivo) => resolverCancelacion(rechazandoCancelacion, "RECHAZAR", motivo)}
        />
      )}

      {rechazandoCambio && (
        <ModalMotivo
          titulo="Rechazar cambio de fecha"
          texto={`Cuéntale al cliente por qué no puedes mover «${rechazandoCambio.servicio}» al ${diaCorto(rechazandoCambio.cambioFechaNueva)}. Se mantiene la fecha original.`}
          placeholder="Razón del rechazo (mínimo 10 caracteres)"
          boton="Rechazar cambio"
          onCerrar={() => setRechazandoCambio(null)}
          onEnviar={(motivo) => resolverCambio(rechazandoCambio, "RECHAZAR", motivo)}
        />
      )}

      {rechazoId !== null && (
        <div className="eventrix-modal-overlay" role="presentation">
          <form
            className="eventrix-modal"
            onSubmit={async (e) => {
              e.preventDefault();
              const ok = await responder(
                rechazoId,
                "RECHAZADA",
                motivoRechazo.trim() || null,
              );
              if (ok) {
                setRechazoId(null);
                setMotivoRechazo("");
              }
            }}
          >
            <div className="eventrix-modal-icono">
              <X size={30} />
            </div>
            <h2>Rechazar solicitud</h2>
            <p>Si lo deseas, indica el motivo del rechazo. Este campo es opcional.</p>
            <textarea
              value={motivoRechazo}
              onChange={(e) => setMotivoRechazo(e.target.value)}
              rows={4}
              maxLength={500}
              placeholder="Motivo del rechazo (opcional)"
              aria-label="Motivo del rechazo"
              style={{
                width: "100%",
                boxSizing: "border-box",
                padding: "12px",
                marginBottom: "20px",
                border: "1px solid #ebddf5",
                borderRadius: "10px",
                resize: "vertical",
                font: "inherit",
              }}
            />
            <div className="eventrix-modal-acciones">
              <button
                type="button"
                className="eventrix-modal-cancelar"
                onClick={() => {
                  setRechazoId(null);
                  setMotivoRechazo("");
                }}
              >
                Cancelar
              </button>
              <button type="submit" className="reservas-modal-eliminar">
                Confirmar rechazo
              </button>
            </div>
          </form>
        </div>
      )}

      {pagos && (
        <Pagos
          solicitud={pagos}
          rol={rol}
          onCerrar={() => setPagos(null)}
          onActualizar={cargar}
        />
      )}
      {privada && (
        <ReservaPrivada
          solicitud={privada}
          rol="PROVEEDOR"
          onCerrar={() => setPrivada(null)}
        />
      )}
    </section>
  );
}

/* =====================================================================
   CLIENTE: mis eventos -> reservar servicios -> seguimiento y pagos
   ===================================================================== */
function VistaCliente({ categorias }) {
  const { notificar, confirmar } = useNotificaciones();
  const [vista, setVista] = useState("eventos"); // eventos | detalle | contratar
  const [eventos, setEventos] = useState([]);
  const [idEvento, setIdEvento] = useState(null);
  const [seg, setSeg] = useState(null);

  const [pagando, setPagando] = useState(null);
  const [calificando, setCalificando] = useState(null);
  const [creandoEvento, setCreandoEvento] = useState(false);
  const [privada, setPrivada] = useState(null);
  const [cancelacion, setCancelacion] = useState(null);
  const [motivoCancelacion, setMotivoCancelacion] = useState("");
  const [pidiendoCancelar, setPidiendoCancelar] = useState(null);
  const [cambiandoFecha, setCambiandoFecha] = useState(null);
  const [rechazandoCancelacion, setRechazandoCancelacion] = useState(null);

  const [catalogo, setCatalogo] = useState([]);
  const [plantillas, setPlantillas] = useState([]);
  const [paso, setPaso] = useState(2);
  const [plantilla, setPlantilla] = useState(null);
  const [cats, setCats] = useState([]);
  const [elegidos, setElegidos] = useState({});
  const [cantidades, setCantidades] = useState({});
  const [busqueda, setBusqueda] = useState("");
  const [orden, setOrden] = useState("precio");
  const [enviando, setEnviando] = useState(false);
  const [resultado, setResultado] = useState(null);
  const [reemplazo, setReemplazo] = useState(false);

  const cargarEventos = useCallback(async () => {
    try {
      setEventos(await solicitudesServicioApi.misEventos());
    } catch (e) {
      notificar(e.message || "No fue posible cargar tus eventos.", "error");
    }
  }, [notificar]);
  const cargarSeg = async (id) => {
    try {
      setSeg(await solicitudesServicioApi.deEvento(id));
    } catch (e) {
      notificar(e.message || "No fue posible cargar las reservas del evento.", "error");
    }
  };

  useEffect(() => {
    Promise.resolve().then(() => cargarEventos());
    serviciosApi
      .catalogo()
      .then(setCatalogo)
      .catch((e) => notificar(e.message || "No fue posible cargar el catálogo.", "error"));
    serviciosApi
      .plantillas(true)
      .then(setPlantillas)
      .catch(() => setPlantillas([]));
  }, [cargarEventos, notificar]);

  const evento = eventos.find((e) => e.idEvento === idEvento);
  const obligatorios = useMemo(
    () =>
      new Set(
        plantilla
          ? plantilla.items.filter((i) => i.obligatorio).map((i) => i.idTipo)
          : [],
      ),
    [plantilla],
  );

  const abrirDetalle = (id) => {
    setIdEvento(id);
    setSeg(null);

    setVista("detalle");
    cargarSeg(id);
  };

  const iniciarReserva = (id) => {
    setIdEvento(id);

    setPlantilla(null);
    setCats([]);
    setElegidos({});
    setCantidades({});
    setBusqueda("");
    setResultado(null);
    setReemplazo(false);
    setPaso(plantillas.length > 0 ? 1 : 2);
    setVista("contratar");
  };

  const volverAEventos = () => {
    setVista("eventos");
    setIdEvento(null);
    setSeg(null);
    cargarEventos();
  };

  const elegirPlantilla = (p) => {
    setPlantilla(p);
    setCats(p ? p.items.map((i) => i.idTipo) : []);
    setElegidos({});
  };

  const alternarCat = (id) => {
    if (obligatorios.has(id)) return;
    setCats((c) => (c.includes(id) ? c.filter((x) => x !== id) : [...c, id]));
    setElegidos((e) => {
      const n = { ...e };
      delete n[id];
      return n;
    });
  };

  const elegir = (s) => {
    setElegidos((e) => ({ ...e, [s.idTipo]: s }));
    setCantidades((c) => ({
      ...c,
      [s.idServicio]:
        c[s.idServicio] ||
        (s.tipoCobro === "PERSONA" && evento?.numInvitados
          ? Number(evento.numInvitados)
          : 1),
    }));
  };

  const lista = Object.values(elegidos);
  const total = lista.reduce(
    (t, s) => t + Number(s.precio) * Number(cantidades[s.idServicio] || 1),
    0,
  );
  const faltan = [...obligatorios].filter((id) => !elegidos[id]);
  const nombreCat = (id) =>
    categorias.find((c) => c.idTipo === id)?.nombre || "";

  const filtrar = (idTipo) => {
    const q = busqueda.trim().toLowerCase();
    return catalogo
      .filter((s) => s.idTipo === idTipo)
      .filter(
        (s) =>
          !q ||
          `${s.nombre} ${s.descripcion || ""} ${s.proveedor}`
            .toLowerCase()
            .includes(q),
      )
      .sort((a, b) =>
        orden === "calificacion"
          ? Number(b.calificacion || 0) - Number(a.calificacion || 0)
          : orden === "precio_desc"
            ? Number(b.precio) - Number(a.precio)
            : Number(a.precio) - Number(b.precio),
      );
  };

  const enviar = async () => {
    setEnviando(true);
    try {
      const creadas = await solicitudesServicioApi.crear({
        idEvento,
        idPlantilla: plantilla?.idPlantilla || null,
        items: lista.map((s) => ({
          idServicio: s.idServicio,
          cantidad: Number(cantidades[s.idServicio] || 1),
        })),
      });
      setResultado(creadas);
      setPaso(5);
      notificar("Tus solicitudes de reserva fueron enviadas.", "success");
    } catch (e) {
      notificar(e.message || "No fue posible enviar la solicitud.", "error");
    } finally {
      setEnviando(false);
    }
  };

  const cancelar = (s) => {
    setCancelacion(s);
    setMotivoCancelacion("");
  };

  const confirmarCancelacion = async (e) => {
    e.preventDefault();
    if (!cancelacion) return;

    try {
      await solicitudesServicioApi.cancelar(
        cancelacion.idSolicitud,
        motivoCancelacion.trim(),
      );
      const servicioCancelado = cancelacion.servicio;
      setCancelacion(null);
      setMotivoCancelacion("");
      await cargarSeg(idEvento);
      notificar(`La solicitud de ${servicioCancelado} fue cancelada.`, "success");
    } catch (error) {
      notificar(error.message || "No fue posible cancelar la solicitud.", "error");
    }
  };

  const solicitarCancelacion = async (r, motivo) => {
    try {
      await solicitudesServicioApi.solicitarCancelacion(r.idSolicitud, motivo);
      await cargarSeg(idEvento);
      notificar("Solicitud de cancelación enviada. Queda pendiente de respuesta.", "success");
      return true;
    } catch (e) {
      notificar(e.message || "No fue posible enviar la solicitud.", "error");
      return false;
    }
  };

  const resolverCancelacion = async (r, accion, motivo = null) => {
    const aprobar = accion === "ACEPTAR";
    if (!aprobar && motivo === null) {
      setRechazandoCancelacion(r);
      return false;
    }
    if (motivo === null) {
      const ok = await confirmar({
        titulo: "Aceptar cancelación",
        mensaje: "La reserva se cancelará. ¿Confirmas?",
        confirmarTexto: "Sí, aceptar",
        cancelarTexto: "Volver",
        tipo: "warning",
      });
      if (!ok) return false;
    }
    try {
      await solicitudesServicioApi.resolverCancelacion(r.idSolicitud, accion, motivo);
      await cargarSeg(idEvento);
      notificar(aprobar ? "Cancelación aceptada." : "Cancelación rechazada.", "success");
      return true;
    } catch (e) {
      notificar(e.message || "No fue posible resolver la cancelación.", "error");
      return false;
    }
  };

  const pedirCambioFecha = async (r, fecha, motivo) => {
    try {
      await solicitudesServicioApi.pedirCambioFecha(r.idSolicitud, fecha, motivo);
      await cargarSeg(idEvento);
      notificar("Le enviamos tu solicitud al proveedor. Te avisaremos su respuesta.", "success");
      return true;
    } catch (e) {
      notificar(e.message || "No fue posible pedir el cambio de fecha.", "error");
      return false;
    }
  };

  const reemplazar = (s) => {
    setPlantilla(null);
    setCats([s.idTipo]);
    setElegidos({});
    setCantidades({});
    setResultado(null);
    setReemplazo(true);
    setBusqueda("");

    setPaso(3);
    setVista("contratar");
  };

  const enviarCalificacion = async () => {
    try {
      await solicitudesServicioApi.calificar(
        calificando.id,
        calificando.valor,
        calificando.comentario,
      );
      setCalificando(null);
      notificar("Gracias por tu calificación.", "success");
      await cargarSeg(idEvento);
    } catch (e) {
      notificar(e.message || "No fue posible enviar la calificación.", "error");
    }
  };

  const pasos = ["Paquete", "Categorías", "Proveedores", "Resumen"];

  /* ---------- 1) mis eventos ---------- */
  if (vista === "eventos") {
    return (
      <section className="sv">
        <header className="sv-cab">
          <div>
            <h2>
              <Ticket size={30} /> Reservas
            </h2>
            <p>
              Crea tu evento y reserva los servicios que necesitas: lugar,
              catering, música y más.
            </p>
          </div>
          {!creandoEvento && (
            <button
              type="button"
              className="sv-btn oro"
              onClick={() => setCreandoEvento(true)}
            >
              <Plus size={16} /> Crear evento
            </button>
          )}
        </header>


        {creandoEvento && (
          <NuevoEventoCliente
            onCancelar={() => setCreandoEvento(false)}
            onCreado={(nuevo) => {
              setCreandoEvento(false);
              notificar("Evento creado. Ahora reserva sus servicios.", "success");
              cargarEventos().then(
                () => nuevo?.idEvento && iniciarReserva(nuevo.idEvento),
              );
            }}
          />
        )}

        {eventos.length === 0 && !creandoEvento ? (
          <p className="sv-vacio">
            Aún no tienes eventos. Primero crea uno en el módulo{" "}
            <b>Eventos</b> y vuelve aquí para reservar sus servicios.
          </p>
        ) : (
          <div className="sv-cards">
            {eventos.map((e) => (
              <article className="sv-card sv-card-simple" key={e.idEvento}>
                <div className="sv-card-cuerpo">
                  <span className="sv-cat">{e.tipo || "Evento"}</span>
                  <h3>{e.nombre}</h3>
                  <p className="sv-prov">
                    <CalendarDays size={14} /> {fechaCorta(e.fecha)}{" "}
                    <Users size={14} /> {e.numInvitados} invitados
                  </p>
                  <div className="sv-pie">
                    <strong>{e.estadoGeneral}</strong>
                    <span>
                      <b>{moneda(e.totalEstimado)}</b>
                    </span>
                  </div>
                  <p className="sv-desc">
                    {e.total} reserva{e.total === 1 ? "" : "s"} ·{" "}
                    {Number(e.pendientes)} pendiente
                    {Number(e.pendientes) === 1 ? "" : "s"} ·{" "}
                    {Number(e.confirmadas) +
                      Number(e.enEjecucion) +
                      Number(e.finalizadas)}{" "}
                    confirmada
                    {Number(e.confirmadas) +
                      Number(e.enEjecucion) +
                      Number(e.finalizadas) ===
                    1
                      ? ""
                      : "s"}{" "}
                    · {Number(e.rechazadas)} rechazada
                    {Number(e.rechazadas) === 1 ? "" : "s"}
                  </p>
                  <div className="sv-acciones">
                    <button
                      type="button"
                      className="sv-btn"
                      onClick={() => abrirDetalle(e.idEvento)}
                    >
                      <ClipboardList size={15} /> Ver reservas
                    </button>
                    <button
                      type="button"
                      className="sv-btn oro"
                      onClick={() => iniciarReserva(e.idEvento)}
                    >
                      <Plus size={15} /> Reservar servicios
                    </button>
                  </div>
                </div>
              </article>
            ))}
          </div>
        )}
      </section>
    );
  }

  /* ---------- 2) detalle de un evento ---------- */
  if (vista === "detalle") {
    return (
      <section className="sv">
        <header className="sv-cab">
          <div>
            <h2>
              <Ticket size={30} /> {evento?.nombre || "Reservas"}
            </h2>
            <p>
              {fechaCorta(evento?.fecha)} · Cada servicio lo responde su
              proveedor por separado.
            </p>
          </div>
          <div className="sv-acciones">
            <button type="button" className="sv-btn" onClick={volverAEventos}>
              <ArrowLeft size={16} /> Mis eventos
            </button>
            <button
              type="button"
              className="sv-btn oro"
              onClick={() => iniciarReserva(idEvento)}
            >
              <Plus size={16} /> Reservar más servicios
            </button>
          </div>
        </header>


        {seg && (
          <>
            <div className="sv-kpis">
              <div>
                <small>Estado del evento</small>
                <b>{seg.estadoGeneral}</b>
              </div>
              <div>
                <small>Pendientes</small>
                <b>{seg.pendientes}</b>
              </div>
              <div>
                <small>Confirmadas</small>
                <b>{seg.confirmadas + seg.enEjecucion + seg.finalizadas}</b>
              </div>
              <div>
                <small>Rechazadas</small>
                <b>{seg.rechazadas}</b>
              </div>
              <div>
                <small>Total estimado</small>
                <b>{moneda(seg.total)}</b>
              </div>
            </div>

            {seg.solicitudes.length === 0 ? (
              <p className="sv-vacio">
                Este evento todavía no tiene reservas. Pulsa «Reservar más
                servicios».
              </p>
            ) : (
              <div className="sv-caja">
                <ul className="sv-resumen sv-seg">
                  {seg.solicitudes.map((s) => (
                    <li key={s.idSolicitud}>
                      <div>
                        <strong>{s.servicio}</strong>
                        <small>
                          {s.codigo} · {s.categoria} · {s.proveedor}
                        </small>
                        <small>
                          {s.cantidad} × {moneda(s.precioUnitario)} ={" "}
                          {moneda(s.subtotal)}
                          {Number(s.pagado) > 0 &&
                            ` · Pagado ${moneda(s.pagado)}`}
                        </small>
                        {s.motivo && (
                          <small className="sv-motivo">
                            Motivo: {s.motivo}
                          </small>
                        )}
                        <AvisosReserva r={s} vista="cliente" estilo="sv" />
                      </div>
                      <Estado valor={s.estado} />
                      <div className="sv-acc">
                        {["CONFIRMADA", "EN_EJECUCION", "FINALIZADA"].includes(
                          s.estado,
                        ) && (
                          <button
                            type="button"
                            className="sv-btn oro"
                            onClick={() => setPagando(s)}
                          >
                            <CreditCard size={15} />{" "}
                            {Number(s.saldo) > 0 ? "Pagar" : "Pagos"}
                          </button>
                        )}{" "}
                        {["CONFIRMADA", "EN_EJECUCION", "FINALIZADA"].includes(
                          s.estado,
                        ) && (
                          <button
                            type="button"
                            className="sv-btn"
                            onClick={() => setPrivada(s)}
                          >
                            <MessageCircle size={15} /> Chat y visitas
                          </button>
                        )}
                        <CancelacionAcciones
                          r={s}
                          miRol="CLIENTE"
                          onSolicitar={setPidiendoCancelar}
                          onResolver={resolverCancelacion}
                        />
                        <BotonCambioFecha r={s} estilo="sv" onPedir={setCambiandoFecha} />
                        {s.estado === "PENDIENTE" &&
                          Number(s.pagado) === 0 && (
                            <button
                              type="button"
                              className="sv-btn mal"
                              onClick={() => cancelar(s)}
                            >
                              Cancelar
                            </button>
                          )}
                        {s.estado === "RECHAZADA" && (
                          <button
                            type="button"
                            className="sv-btn oro"
                            onClick={() => reemplazar(s)}
                          >
                            Elegir otro proveedor
                          </button>
                        )}
                        {s.estado === "FINALIZADA" && !s.calificacion && (
                          <button
                            type="button"
                            className="sv-btn"
                            onClick={() =>
                              setCalificando({
                                id: s.idSolicitud,
                                valor: 5,
                                comentario: "",
                              })
                            }
                          >
                            <Star size={14} /> Calificar
                          </button>
                        )}
                        {s.calificacion && (
                          <span className="sv-rating">
                            <Star size={14} fill="currentColor" />{" "}
                            {s.calificacion}
                          </span>
                        )}
                      </div>
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </>
        )}

        {calificando && (
          <div className="sv-form">
            <h3>Califica el servicio</h3>
            <div className="sv-estrellas">
              {[1, 2, 3, 4, 5].map((n) => (
                <button
                  type="button"
                  key={n}
                  aria-label={`${n} estrellas`}
                  className={n <= calificando.valor ? "on" : ""}
                  onClick={() => setCalificando({ ...calificando, valor: n })}
                >
                  <Star
                    size={26}
                    fill={n <= calificando.valor ? "currentColor" : "none"}
                  />
                </button>
              ))}
            </div>
            <label>
              Comentario (opcional)
              <textarea
                rows={2}
                maxLength={500}
                value={calificando.comentario}
                onChange={(e) =>
                  setCalificando({ ...calificando, comentario: e.target.value })
                }
              />
            </label>
            <div className="sv-acciones">
              <button
                type="button"
                className="sv-btn"
                onClick={() => setCalificando(null)}
              >
                Cancelar
              </button>
              <button
                type="button"
                className="sv-btn oro"
                onClick={enviarCalificacion}
              >
                Enviar
              </button>
            </div>
          </div>
        )}

        {privada && (
          <ReservaPrivada
            solicitud={privada}
            rol="CLIENTE"
            onCerrar={() => setPrivada(null)}
            onPagar={() => {
              setPagando(privada);
              setPrivada(null);
            }}
          />
        )}
        {pagando && (
          <Pagos
            solicitud={pagando}
            rol="CLIENTE"
            onCerrar={() => setPagando(null)}
            onActualizar={() => cargarSeg(idEvento)}
          />
        )}
      </section>
    );
  }

  /* ---------- 3) recorrido para reservar servicios ---------- */
  return (
    <section className="sv">
      <header className="sv-cab">
        <div>
          <h2>
            <Ticket size={30} /> Reservar servicios
          </h2>
          <p>
            Evento: <b>{evento?.nombre}</b> · {fechaCorta(evento?.fecha)}
          </p>
        </div>
        <button
          type="button"
          className="sv-btn"
          onClick={() =>
            resultado ? abrirDetalle(idEvento) : volverAEventos()
          }
        >
          <ArrowLeft size={16} /> Volver
        </button>
      </header>


      {paso < 5 && (
        <ol className="sv-pasos">
          {pasos.map((n, i) => (
            <li
              key={n}
              className={
                paso === i + 1 ? "actual" : paso > i + 1 ? "hecho" : ""
              }
            >
              <span>{paso > i + 1 ? <Check size={14} /> : i + 1}</span>
              {n}
            </li>
          ))}
        </ol>
      )}

      {paso === 1 && (
        <div className="sv-caja">
          <h3>¿Quieres partir de un paquete prediseñado?</h3>
          <p className="sv-ayuda">
            Podrás quitar los servicios opcionales y cambiar proveedores.
          </p>
          <div className="sv-plantillas">
            <button
              type="button"
              className={!plantilla ? "activo" : ""}
              onClick={() => elegirPlantilla(null)}
            >
              Elegir categorías yo mismo
            </button>
            {plantillas.map((p) => (
              <button
                type="button"
                key={p.idPlantilla}
                className={
                  plantilla?.idPlantilla === p.idPlantilla ? "activo" : ""
                }
                onClick={() => elegirPlantilla(p)}
              >
                <b>{p.nombre}</b>
                <small>
                  {p.tipoEvento || "General"} · {p.items.length} servicios
                </small>
              </button>
            ))}
          </div>
          <div className="sv-acciones">
            <button
              type="button"
              className="sv-btn oro"
              onClick={() => setPaso(2)}
            >
              Siguiente <ArrowRight size={16} />
            </button>
          </div>
        </div>
      )}

      {paso === 2 && (
        <div className="sv-caja">
          <h3>Selecciona los servicios que necesitas</h3>
          <p className="sv-ayuda">
            Puedes elegir una o varias categorías.{" "}
            {plantilla &&
              "Los servicios con candado son obligatorios en este paquete."}
          </p>
          <div className="sv-catgrid">
            {categorias.map((c) => (
              <button
                type="button"
                key={c.idTipo}
                className={cats.includes(c.idTipo) ? "activa" : ""}
                onClick={() => alternarCat(c.idTipo)}
              >
                {cats.includes(c.idTipo) && (
                  <span className="sv-marca">
                    {obligatorios.has(c.idTipo) ? (
                      <Lock size={12} />
                    ) : (
                      <Check size={12} />
                    )}
                  </span>
                )}
                <b>{c.nombre}</b>
              </button>
            ))}
          </div>
          <div className="sv-acciones">
            <span className="sv-contador">
              Servicios seleccionados: {cats.length}
            </span>
            {plantillas.length > 0 && (
              <button
                type="button"
                className="sv-btn"
                onClick={() => setPaso(1)}
              >
                <ArrowLeft size={16} /> Atrás
              </button>
            )}
            <button
              type="button"
              className="sv-btn oro"
              disabled={cats.length === 0}
              onClick={() => setPaso(3)}
            >
              Siguiente <ArrowRight size={16} />
            </button>
          </div>
        </div>
      )}

      {paso === 3 && (
        <div className="sv-caja">
          <h3>Proveedores disponibles</h3>
          <div className="sv-filtros">
            <label className="sv-buscar">
              <Search size={16} />
              <input
                value={busqueda}
                onChange={(e) => setBusqueda(e.target.value)}
                placeholder="Buscar servicio o proveedor..."
              />
            </label>
            <Selector
              value={orden}
              onChange={(e) => setOrden(e.target.value)}
              aria-label="Ordenar"
            >
              <option value="precio">Menor precio</option>
              <option value="precio_desc">Mayor precio</option>
              <option value="calificacion">Mejor calificados</option>
            </Selector>
          </div>

          {cats.map((idTipo) => (
            <div className="sv-bloque" key={idTipo}>
              <div className="sv-bloque-cab">
                <h4>
                  {nombreCat(idTipo)}{" "}
                  {obligatorios.has(idTipo) ? (
                    <span className="sv-etq">Obligatorio</span>
                  ) : (
                    <span className="sv-etq op">Opcional</span>
                  )}
                </h4>
                {!obligatorios.has(idTipo) && !reemplazo && (
                  <button
                    type="button"
                    className="sv-link"
                    onClick={() => alternarCat(idTipo)}
                  >
                    <X size={14} /> Quitar
                  </button>
                )}
              </div>
              {filtrar(idTipo).length === 0 ? (
                <p className="sv-vacio">
                  No hay servicios disponibles en esta categoría.
                </p>
              ) : (
                <div className="sv-cards">
                  {filtrar(idTipo).map((s) => (
                    <article
                      key={s.idServicio}
                      className={`sv-card ${elegidos[idTipo]?.idServicio === s.idServicio ? "elegido" : ""}`}
                    >
                      <Foto url={s.imagenUrl} alt={s.nombre} />
                      <div className="sv-card-cuerpo">
                        <h3>{s.nombre}</h3>
                        <p className="sv-prov">
                          <Store size={14} /> {s.proveedor}{" "}
                          <Estrellas
                            valor={s.calificacion}
                            resenas={s.resenas}
                          />
                        </p>
                        {(s.capacidad || s.ubicacion) && (
                          <p className="sv-prov">
                            {s.capacidad && (
                              <>
                                <Users size={14} /> {s.capacidad} personas
                              </>
                            )}
                            {s.ubicacion && (
                              <>
                                <MapPin size={14} /> {s.ubicacion}
                              </>
                            )}
                          </p>
                        )}
                        {s.descripcion && (
                          <p className="sv-desc">{s.descripcion}</p>
                        )}
                        <div className="sv-pie">
                          <strong>
                            {moneda(s.precio)}{" "}
                            <small>{COBROS[s.tipoCobro]}</small>
                          </strong>
                        </div>
                        <button
                          type="button"
                          className={`sv-btn ${elegidos[idTipo]?.idServicio === s.idServicio ? "oro" : ""}`}
                          onClick={() => elegir(s)}
                        >
                          {elegidos[idTipo]?.idServicio === s.idServicio ? (
                            <>
                              <Check size={15} /> Elegido
                            </>
                          ) : (
                            "Elegir"
                          )}
                        </button>
                      </div>
                    </article>
                  ))}
                </div>
              )}
            </div>
          ))}

          <div className="sv-acciones">
            <span className="sv-contador">
              Total estimado: <b>{moneda(total)}</b>
            </span>
            <button
              type="button"
              className="sv-btn"
              onClick={() => (reemplazo ? abrirDetalle(idEvento) : setPaso(2))}
            >
              <ArrowLeft size={16} /> Atrás
            </button>
            <button
              type="button"
              className="sv-btn oro"
              disabled={lista.length === 0}
              onClick={() => setPaso(4)}
            >
              Siguiente <ArrowRight size={16} />
            </button>
          </div>
        </div>
      )}

      {paso === 4 && (
        <div className="sv-caja">
          <h3>Resumen de tu solicitud</h3>
          <p className="sv-ayuda">
            Cada proveedor recibirá y responderá su solicitud de forma
            independiente. Un rechazo no afecta a las demás.
          </p>
          {faltan.length > 0 && (
            <p className="sv-aviso error">
              Falta elegir: {faltan.map(nombreCat).join(", ")}.
            </p>
          )}
          <ul className="sv-resumen">
            {lista.map((s) => (
              <li key={s.idServicio}>
                <div>
                  <strong>{s.nombre}</strong>
                  <small>
                    {s.categoria} · {s.proveedor}
                  </small>
                </div>
                <label className="sv-cant">
                  Cant.
                  <input
                    type="number"
                    min="1"
                    max="10000"
                    value={cantidades[s.idServicio] || 1}
                    onChange={(e) =>
                      setCantidades((c) => ({
                        ...c,
                        [s.idServicio]: e.target.value,
                      }))
                    }
                  />
                </label>
                <b>
                  {moneda(
                    Number(s.precio) * Number(cantidades[s.idServicio] || 1),
                  )}
                </b>
                <button
                  type="button"
                  className="sv-link"
                  onClick={() => setPaso(3)}
                  aria-label="Cambiar"
                >
                  <Pencil size={15} />
                </button>
              </li>
            ))}
          </ul>
          <div className="sv-total">
            <span>Total estimado</span>
            <strong>{moneda(total)}</strong>
          </div>
          <div className="sv-acciones">
            <button type="button" className="sv-btn" onClick={() => setPaso(3)}>
              <ArrowLeft size={16} /> Atrás
            </button>
            <button
              type="button"
              className="sv-btn oro"
              disabled={enviando || faltan.length > 0 || lista.length === 0}
              onClick={enviar}
            >
              {enviando ? (
                "Enviando..."
              ) : (
                <>
                  Solicitar reserva <Check size={16} />
                </>
              )}
            </button>
          </div>
        </div>
      )}

      {paso === 5 && resultado && (
        <div className="sv-caja sv-exito">
          <span className="sv-exito-icono">
            <Check size={34} />
          </span>
          <h3>¡Solicitud enviada!</h3>
          <p>
            Tus reservas para <b>{evento?.nombre}</b> quedaron registradas. Cada
            proveedor las responderá por separado.
          </p>
          <ul className="sv-resumen">
            {resultado.map((r) => (
              <li key={r.idSolicitud}>
                <div>
                  <strong>{r.codigo}</strong>
                  <small>{r.servicio}</small>
                </div>
                <Estado valor={r.estado} />
              </li>
            ))}
          </ul>
          <div className="sv-acciones">
            <button
              type="button"
              className="sv-btn oro"
              onClick={() => abrirDetalle(idEvento)}
            >
              Ver mis reservas
            </button>
            <button
              type="button"
              className="sv-btn"
              onClick={() => iniciarReserva(idEvento)}
            >
              Reservar otro servicio
            </button>
          </div>
        </div>
      )}

      {pidiendoCancelar && (
        <ModalCancelacion
          reserva={pidiendoCancelar}
          onCerrar={() => setPidiendoCancelar(null)}
          onEnviar={solicitarCancelacion}
        />
      )}

      {cambiandoFecha && (
        <ModalCambioFecha
          reserva={cambiandoFecha}
          onCerrar={() => setCambiandoFecha(null)}
          onEnviar={pedirCambioFecha}
        />
      )}

      {rechazandoCancelacion && (
        <ModalMotivo
          titulo="Rechazar cancelación"
          texto={`Cuéntale a la otra parte por qué no puedes aceptar la cancelación de «${rechazandoCancelacion.servicio}».`}
          placeholder="Razón del rechazo (mínimo 10 caracteres)"
          boton="Rechazar cancelación"
          onCerrar={() => setRechazandoCancelacion(null)}
          onEnviar={(motivo) => resolverCancelacion(rechazandoCancelacion, "RECHAZAR", motivo)}
        />
      )}

      {cancelacion && (
        <div className="eventrix-modal-overlay" role="presentation">
          <form
            className="eventrix-modal"
            onSubmit={confirmarCancelacion}
            role="dialog"
            aria-modal="true"
            aria-labelledby="titulo-cancelacion-reserva"
          >
            <div className="eventrix-modal-icono">
              <X size={30} />
            </div>
            <h3 id="titulo-cancelacion-reserva">Cancelar solicitud</h3>
            <p>
              ¿Deseas cancelar la solicitud de <strong>{cancelacion.servicio}</strong>?
              Puedes indicar un motivo opcional.
            </p>
            <textarea
              value={motivoCancelacion}
              onChange={(e) => setMotivoCancelacion(e.target.value)}
              rows={4}
              maxLength={500}
              placeholder="Motivo de cancelación (opcional)"
              aria-label="Motivo de cancelación"
            />
            <div className="eventrix-modal-acciones">
              <button
                type="button"
                className="eventrix-modal-cancelar"
                onClick={() => {
                  setCancelacion(null);
                  setMotivoCancelacion("");
                }}
              >
                Volver
              </button>
              <button type="submit" className="reservas-modal-eliminar">
                Confirmar cancelación
              </button>
            </div>
          </form>
        </div>
      )}
    </section>
  );
}

/* ===================================================================== */
export default function Reservas({ rol }) {
  const [categorias, setCategorias] = useState([]);
  useEffect(() => {
    serviciosApi
      .categorias()
      .then(setCategorias)
      .catch(() => setCategorias([]));
  }, []);

  if (rol === "CLIENTE") return <VistaCliente categorias={categorias} />;
  return <VistaRecibidas rol={rol} />;
}
