import { useState } from "react";
import { CalendarDays, X } from "lucide-react";
import { fechaHoraCorta, diaCorto, diaSiguiente } from "../utils/plazos";

/* Plazos, cambio de fecha y respuestas de una reserva. Lo usan el proveedor, el administrador y el cliente. */

const CLASES = {
  sv: { boton: "sv-btn", oro: "sv-btn oro", mal: "sv-btn mal", nota: "sv-motivo" },
  cl: { boton: "cl-btn-borde pequeno", oro: "cl-btn-borde pequeno", mal: "cl-btn-borde pequeno", nota: "" },
};

const enCurso = (r) => ["PENDIENTE", "CONFIRMADA"].includes(r.estado);

/* ---------- textos de plazo y de respuesta (debajo del estado) ---------- */
export function AvisosReserva({ r, vista = "proveedor", estilo = "sv" }) {
  const c = CLASES[estilo];
  const lineas = [];

  if (r.estado === "PENDIENTE" && r.limiteRespuesta) {
    lineas.push(vista === "cliente"
      ? `El proveedor tiene hasta el ${fechaHoraCorta(r.limiteRespuesta)} para responder.`
      : `Responde antes del ${fechaHoraCorta(r.limiteRespuesta)}; si no, se rechaza sola.`);
  }
  if (r.cancelacionEstado === "SOLICITADA" && r.cancelacionLimite) {
    lineas.push(`Plazo para responder la cancelación: ${fechaHoraCorta(r.cancelacionLimite)}.`);
  }
  if (r.cancelacionEstado === "RECHAZADA" && r.cancelacionRespuesta) {
    lineas.push(`La cancelación no fue aceptada: ${r.cancelacionRespuesta}`);
  }
  if (r.cambioFechaEstado === "SOLICITADO") {
    lineas.push(vista === "cliente"
      ? `Pediste cambiar la fecha al ${diaCorto(r.cambioFechaNueva)}. Esperando la respuesta del proveedor${r.cambioFechaLimite ? ` (hasta el ${fechaHoraCorta(r.cambioFechaLimite)})` : ""}.`
      : `El cliente pide cambiar la fecha al ${diaCorto(r.cambioFechaNueva)}: ${r.cambioFechaMotivo || ""}${r.cambioFechaLimite ? ` Responde antes del ${fechaHoraCorta(r.cambioFechaLimite)}.` : ""}`);
  } else if (r.cambioFechaEstado === "RECHAZADO" && r.cambioFechaRespuesta) {
    lineas.push(`Cambio de fecha rechazado: ${r.cambioFechaRespuesta}`);
  } else if (r.cambioFechaEstado === "ACEPTADO") {
    lineas.push("El cambio de fecha fue aceptado.");
  }
  if (vista === "cliente" && ["CONFIRMADA"].includes(r.estado) && r.modificable === false) {
    lineas.push(`Ya no se puede cancelar ni cambiar la fecha (el límite era el ${diaCorto(r.modificableHasta)}): el proveedor ya tiene todo preparado.`);
  }
  if (lineas.length === 0) return null;
  return (
    <>
      {lineas.map((t) => (
        <small key={t} className={c.nota} style={{ display: "block" }}>{t}</small>
      ))}
    </>
  );
}

/* ---------- ventana para escribir una razón ---------- */
export function ModalMotivo({ titulo, texto, placeholder, boton, minimo = 10, onCerrar, onEnviar }) {
  const [motivo, setMotivo] = useState("");
  const [enviando, setEnviando] = useState(false);
  const corto = motivo.trim().length < minimo;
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
          const ok = await onEnviar(motivo.trim());
          setEnviando(false);
          if (ok) onCerrar();
        }}
      >
        <div className="eventrix-modal-icono"><X size={30} /></div>
        <h3>{titulo}</h3>
        <p>{texto}</p>
        <textarea
          value={motivo}
          onChange={(e) => setMotivo(e.target.value)}
          rows={4}
          maxLength={300}
          placeholder={placeholder}
          aria-label={placeholder}
        />
        <small className="evx-contador">
          {corto ? `Escribe al menos ${minimo} caracteres (${motivo.trim().length}/${minimo})` : `${motivo.length}/300`}
        </small>
        <div className="eventrix-modal-acciones">
          <button type="button" className="eventrix-modal-cancelar" onClick={onCerrar}>Volver</button>
          <button type="submit" className="reservas-modal-eliminar" disabled={corto || enviando}>{boton}</button>
        </div>
      </form>
    </div>
  );
}

/* ---------- cliente: pedir otra fecha ---------- */
export function ModalCambioFecha({ reserva, onCerrar, onEnviar }) {
  const [fecha, setFecha] = useState("");
  const [motivo, setMotivo] = useState("");
  const [enviando, setEnviando] = useState(false);
  const manana = diaSiguiente();
  const invalido = !fecha || fecha < manana || motivo.trim().length < 10;
  return (
    <div className="eventrix-modal-overlay" role="presentation">
      <form
        className="eventrix-modal"
        role="dialog"
        aria-modal="true"
        onSubmit={async (e) => {
          e.preventDefault();
          if (invalido) return;
          setEnviando(true);
          const ok = await onEnviar(reserva, fecha, motivo.trim());
          setEnviando(false);
          if (ok) onCerrar();
        }}
      >
        <div className="eventrix-modal-icono"><CalendarDays size={30} /></div>
        <h3>Cambiar la fecha</h3>
        <p>
          «{reserva.servicio}» está para el {diaCorto(reserva.fechaServicio)}. Elige la fecha nueva y cuéntale al proveedor el motivo.
          Él decide si puede o no, y te avisamos su respuesta.
          {reserva.modificableHasta ? ` Puedes pedirlo hasta el ${diaCorto(reserva.modificableHasta)}.` : ""}
        </p>
        <input
          type="date"
          value={fecha}
          min={manana}
          onChange={(e) => setFecha(e.target.value)}
          aria-label="Nueva fecha"
          style={{ width: "100%", padding: "10px", marginBottom: "10px" }}
        />
        <textarea
          value={motivo}
          onChange={(e) => setMotivo(e.target.value)}
          rows={4}
          maxLength={300}
          placeholder="Motivo del cambio (mínimo 10 caracteres)"
          aria-label="Motivo del cambio de fecha"
        />
        <small className="evx-contador">
          {motivo.trim().length < 10 ? `Escribe al menos 10 caracteres (${motivo.trim().length}/10)` : `${motivo.length}/300`}
        </small>
        <div className="eventrix-modal-acciones">
          <button type="button" className="eventrix-modal-cancelar" onClick={onCerrar}>Volver</button>
          <button type="submit" className="reservas-modal-eliminar" disabled={invalido || enviando}>Enviar al proveedor</button>
        </div>
      </form>
    </div>
  );
}

/* ---------- cliente: botón para pedir el cambio ---------- */
export function BotonCambioFecha({ r, estilo = "sv", onPedir }) {
  const c = CLASES[estilo];
  const puede = enCurso(r) && r.modificable !== false
    && r.cambioFechaEstado !== "SOLICITADO" && r.cancelacionEstado !== "SOLICITADA";
  if (!puede) return null;
  return (
    <button type="button" className={c.boton} onClick={() => onPedir(r)}>
      <CalendarDays size={14} /> Cambiar fecha
    </button>
  );
}

/* ---------- proveedor o administrador: responder el cambio ---------- */
export function AccionesCambioFecha({ r, onAceptar, onRechazar }) {
  if (r.cambioFechaEstado !== "SOLICITADO") return null;
  return (
    <>
      <button type="button" className="sv-btn oro" onClick={() => onAceptar(r)}>Aceptar cambio de fecha</button>
      <button type="button" className="sv-btn mal" onClick={() => onRechazar(r)}>Rechazar cambio</button>
    </>
  );
}
