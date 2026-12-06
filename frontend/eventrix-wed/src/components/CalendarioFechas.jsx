import { useState } from "react";
import { ChevronLeft, ChevronRight } from "lucide-react";
import { useNotificaciones } from "../context/NotificacionesContext";
import "./CalendarioFechas.css";

const MESES = ["Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"];
const DIAS = ["L", "M", "X", "J", "V", "S", "D"];

const dos = (n) => String(n).padStart(2, "0");
const iso = (a, m, d) => `${a}-${dos(m + 1)}-${dos(d)}`;
const hoyIso = () => {
  const h = new Date();
  return iso(h.getFullYear(), h.getMonth(), h.getDate());
};

/** Calendario para que el proveedor active o desactive las fechas de un servicio. */
export default function CalendarioFechas({ valor, onChange, bloqueadas = [] }) {
  const { notificar } = useNotificaciones();
  const hoy = hoyIso();
  const inicio = new Date();
  const [vista, setVista] = useState({ a: inicio.getFullYear(), m: inicio.getMonth() });
  const activas = new Set(valor);
  const bloq = new Set(bloqueadas);

  const primero = new Date(vista.a, vista.m, 1);
  const hueco = (primero.getDay() + 6) % 7;
  const total = new Date(vista.a, vista.m + 1, 0).getDate();
  const celdas = [...Array(hueco).fill(null), ...Array.from({ length: total }, (_, i) => i + 1)];

  const texto = (f) => f.split("-").reverse().join("/");

  function mover(delta) {
    const f = new Date(vista.a, vista.m + delta, 1);
    setVista({ a: f.getFullYear(), m: f.getMonth() });
  }

  function alternar(f) {
    if (f < hoy || bloq.has(f)) return;
    const quitar = activas.has(f);
    onChange(quitar ? valor.filter((x) => x !== f) : [...valor, f].sort());
    notificar(`${quitar ? "Desactivaste" : "Activaste"} el ${texto(f)}.`, "success", { lateral: true });
  }

  return (
    <div className="evx-cal">
      <div className="evx-cal-cab">
        <button type="button" onClick={() => mover(-1)} aria-label="Mes anterior"><ChevronLeft size={18} /></button>
        <strong>{MESES[vista.m]} {vista.a}</strong>
        <button type="button" onClick={() => mover(1)} aria-label="Mes siguiente"><ChevronRight size={18} /></button>
      </div>
      <div className="evx-cal-grid">
        {DIAS.map((d) => <span key={d} className="evx-cal-dia-nombre">{d}</span>)}
        {celdas.map((d, i) => {
          if (d === null) return <span key={`v${i}`} />;
          const f = iso(vista.a, vista.m, d);
          const pasado = f < hoy;
          const cls = bloq.has(f) ? "bloq" : activas.has(f) ? "on" : "";
          return (
            <button
              key={f}
              type="button"
              className={`evx-cal-dia ${cls}`}
              disabled={pasado || bloq.has(f)}
              title={bloq.has(f) ? "Ocupado por una reserva aceptada" : activas.has(f) ? "Activo: clic para desactivar" : "Clic para activar"}
              onClick={() => alternar(f)}
            >
              {d}
            </button>
          );
        })}
      </div>
      <div className="evx-cal-leyenda">
        <span><i className="on" /> Activo</span>
        <span><i className="bloq" /> Ocupado por reserva</span>
        <span><i /> Sin activar</span>
      </div>
      <p className="evx-cal-nota">
        {valor.length} {valor.length === 1 ? "fecha activa" : "fechas activas"}. Los cambios se aplican al presionar el botón de guardar. Cuando aceptes una solicitud, ese día se desactiva solo y no podrás activarlo otra vez salvo que se apruebe una cancelación.
      </p>
    </div>
  );
}
