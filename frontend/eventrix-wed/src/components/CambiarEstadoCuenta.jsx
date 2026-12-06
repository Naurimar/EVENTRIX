import { useState } from "react";
import { ShieldAlert, ShieldCheck } from "lucide-react";
import "../styles/Notificaciones.css";

/* Ventana para desactivar (con motivo obligatorio) o reactivar la cuenta de un cliente o proveedor. */
export default function CambiarEstadoCuenta({ nombre, rol, activa, procesando = false, onConfirmar, onCancelar }) {
  const [motivo, setMotivo] = useState("");
  const desactivando = activa;
  const motivoValido = !desactivando || motivo.trim().length >= 10;

  return (
    <div
      className="ev-confirm-fondo"
      role="presentation"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget && !procesando) onCancelar();
      }}
    >
      <section className="ev-confirm-modal" role="alertdialog" aria-modal="true" aria-labelledby="ev-estado-titulo">
        <div className="ev-confirm-icono">
          {desactivando ? <ShieldAlert size={27} /> : <ShieldCheck size={27} />}
        </div>
        <h2 id="ev-estado-titulo">{desactivando ? `Desactivar ${rol}` : `Reactivar ${rol}`}</h2>
        <p>
          {desactivando
            ? `${nombre} no podrá iniciar sesión ni volver a registrarse y verá un aviso de cuenta inactiva. Úsalo solo por mal uso de la plataforma o datos falsos, no por falta de actividad.`
            : `${nombre} podrá volver a iniciar sesión con normalidad.`}
        </p>

        {desactivando && (
          <label className="ev-estado-motivo">
            <span>Motivo de la desactivación</span>
            <textarea
              rows={3}
              maxLength={300}
              value={motivo}
              onChange={(e) => setMotivo(e.target.value)}
              placeholder="Ej.: datos falsos en el registro, mal uso de la plataforma…"
            />
            <small>{motivo.trim().length < 10 ? "Escribe al menos 10 caracteres." : `${motivo.trim().length}/300`}</small>
          </label>
        )}

        <div className="ev-confirm-acciones">
          <button type="button" className="ev-confirm-cancelar" disabled={procesando} onClick={onCancelar}>
            Cancelar
          </button>
          <button
            type="button"
            className="ev-confirm-aceptar"
            disabled={procesando || !motivoValido}
            onClick={() => onConfirmar(motivo.trim())}
          >
            {procesando ? "Guardando..." : desactivando ? "Sí, desactivar" : "Sí, reactivar"}
          </button>
        </div>
      </section>
    </div>
  );
}
