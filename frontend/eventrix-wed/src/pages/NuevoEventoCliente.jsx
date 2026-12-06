import { useState } from "react";
import { Save, X } from "lucide-react";
import { eventosApi } from "../services/api";
import {
  filtrarDecimal,
  filtrarDigitos,
  validarMonto,
  validarTexto,
  validarEnteroPositivo,
} from "../utils/validaciones";
import Selector from "../components/Selector";

const TIPOS = [
  "Boda",
  "Cumpleaños",
  "Quinceañeros",
];
const VACIO = {
  nombre: "",
  tipo: "Boda",
  fecha: "",
  horaInicio: "",
  ubicacion: "",
  presupuesto: "",
  numInvitados: "",
};

function hoy() {
  const d = new Date();
  d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
  return d.toISOString().slice(0, 10);
}

function Msg({ errores, campo }) {
  return errores[campo] ? (
    <small className="sv-error-campo" role="alert">
      {errores[campo]}
    </small>
  ) : null;
}

function validar(f) {
  const e = {};
  const nombre = validarTexto(f.nombre, {
    etiqueta: "El nombre",
    min: 3,
    max: 120,
  });
  if (nombre) e.nombre = nombre;
  if (!f.tipo) e.tipo = "Selecciona el tipo de celebración.";
  if (!f.fecha) e.fecha = "Indica la fecha del evento.";
  else if (f.fecha < hoy()) e.fecha = "La fecha no puede ser anterior a hoy.";
  const ub = validarTexto(f.ubicacion, {
    etiqueta: "La ubicación",
    max: 200,
    obligatorio: true,
  });
  if (ub) e.ubicacion = ub;
  const pr = validarMonto(f.presupuesto, { obligatorio: true });
  if (pr) e.presupuesto = pr;
  const inv = validarEnteroPositivo(f.numInvitados, {
    etiqueta: "La cantidad de invitados",
    obligatorio: true,
  });
  if (inv) e.numInvitados = inv;
  else if (Number(f.numInvitados) < 1)
    e.numInvitados = "Indica al menos 1 invitado.";
  return e;
}

export default function NuevoEventoCliente({ onCreado, onCancelar }) {
  const [f, setF] = useState(VACIO);
  const [errores, setErrores] = useState({});
  const [error, setError] = useState("");
  const [guardando, setGuardando] = useState(false);

  const cambiar = (campo, valor) => {
    setF((p) => ({ ...p, [campo]: valor }));
    setErrores((p) => ({ ...p, [campo]: "" }));
  };

  const enviar = async (ev) => {
    ev.preventDefault();
    setError("");
    const e = validar(f);
    setErrores(e);
    if (Object.keys(e).length) return;
    setGuardando(true);
    try {
      const creado = await eventosApi.crear({
        nombre: f.nombre.trim(),
        tipo: f.tipo,
        fecha: f.fecha,
        horaInicio: f.horaInicio || null,
        ubicacion: f.ubicacion.trim(),
        presupuesto: Number(f.presupuesto),
        numInvitados: Number(f.numInvitados),
        estado: "Pendiente",
        tematica: null,
      });
      onCreado?.(creado);
    } catch (err) {
      setError(err.message || "No fue posible crear el evento.");
    } finally {
      setGuardando(false);
    }
  };

  return (
    <form className="sv-form" onSubmit={enviar} noValidate>
      <h3>Crea tu evento</h3>
      <p className="sv-desc">
        Cuéntanos lo básico. Después podrás reservar todos los servicios que
        necesites.
      </p>
      {error && <p className="sv-aviso error">{error}</p>}
      <div className="sv-grid">
        <label>
          Nombre del evento
          <input
            value={f.nombre}
            maxLength={120}
            placeholder="Ej.: Boda de Ana y Luis"
            onChange={(e) => cambiar("nombre", e.target.value)}
          />
          <Msg errores={errores} campo="nombre" />
        </label>
        <label>
          Tipo de celebración
          <Selector
            value={f.tipo}
            onChange={(e) => cambiar("tipo", e.target.value)}
          >
            {TIPOS.map((t) => (
              <option key={t} value={t}>
                {t}
              </option>
            ))}
          </Selector>
          <Msg errores={errores} campo="tipo" />
        </label>
        <label>
          Fecha
          <input
            type="date"
            min={hoy()}
            value={f.fecha}
            onChange={(e) => cambiar("fecha", e.target.value)}
          />
          <Msg errores={errores} campo="fecha" />
        </label>
        <label>
          Hora de inicio (opcional)
          <input
            type="time"
            value={f.horaInicio}
            onChange={(e) => cambiar("horaInicio", e.target.value)}
          />
        </label>
        <label>
          Ubicación
          <input
            value={f.ubicacion}
            maxLength={200}
            placeholder="Ciudad, barrio o dirección"
            onChange={(e) => cambiar("ubicacion", e.target.value)}
          />
          <Msg errores={errores} campo="ubicacion" />
        </label>
        <label>
          Presupuesto (COP)
          <input
            inputMode="decimal"
            value={f.presupuesto}
            placeholder="Ej.: 5000000"
            onChange={(e) =>
              cambiar("presupuesto", filtrarDecimal(e.target.value))
            }
          />
          <Msg errores={errores} campo="presupuesto" />
        </label>
        <label>
          Cantidad de invitados
          <input
            inputMode="numeric"
            value={f.numInvitados}
            placeholder="Ej.: 80"
            onChange={(e) =>
              cambiar("numInvitados", filtrarDigitos(e.target.value, 6))
            }
          />
          <Msg errores={errores} campo="numInvitados" />
        </label>
      </div>
      <div className="sv-acciones">
        {onCancelar && (
          <button type="button" className="sv-btn" onClick={onCancelar}>
            <X size={15} /> Cancelar
          </button>
        )}
        <button type="submit" className="sv-btn oro" disabled={guardando}>
          <Save size={15} /> {guardando ? "Guardando…" : "Crear evento"}
        </button>
      </div>
    </form>
  );
}
