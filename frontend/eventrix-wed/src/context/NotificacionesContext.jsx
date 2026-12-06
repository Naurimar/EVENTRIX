import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useRef,
  useState,
} from "react";
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  Info,
  X,
} from "lucide-react";
import "../styles/Notificaciones.css";

const NotificacionesContext = createContext(null);

const iconos = {
  success: CheckCircle2,
  error: AlertCircle,
  warning: AlertTriangle,
  info: Info,
};

function mensajeDelCampo(el) {
  const v = el.validity || {};
  if (el.type === "checkbox") return "Debes aceptar la política de privacidad para continuar.";
  if (v.valueMissing) return el.tagName === "SELECT" ? "Selecciona una opción." : "Este campo es obligatorio.";
  if (v.typeMismatch && el.type === "email") return "Escribe un correo válido, por ejemplo nombre@correo.com.";
  if (v.tooShort) return `Debe tener mínimo ${el.minLength} caracteres.`;
  if (v.tooLong) return `No puede superar ${el.maxLength} caracteres.`;
  if (v.patternMismatch) return el.title || "El formato no es válido.";
  if (v.rangeUnderflow) return `El valor mínimo es ${el.min}.`;
  if (v.rangeOverflow) return `El valor máximo es ${el.max}.`;
  return "Revisa este campo.";
}

export function NotificacionesProvider({ children }) {
  const [toasts, setToasts] = useState([]);
  const [dialogo, setDialogo] = useState(null);
  const resolverRef = useRef(null);

  const quitarToast = useCallback((id) => {
    setToasts((actuales) => actuales.filter((item) => item.id !== id));
  }, []);

  // Todos los avisos (crear, editar, eliminar, errores) se muestran en la misma ventana.
  // Con { lateral: true } sale un aviso pequeño a la derecha que se cierra solo
  // (se usa al iniciar sesión).
  const mostrarToast = useCallback((nuevo) => {
    setToasts((actuales) => [...actuales, nuevo]);
    const extra = nuevo.lista ? nuevo.lista.length * 900 : 0;
    window.setTimeout(() => {
      setToasts((actuales) => actuales.filter((item) => item.id !== nuevo.id));
    }, (nuevo.tipo === "error" || nuevo.tipo === "warning" ? 5500 : 3500) + extra);
  }, []);

  const notificar = useCallback((mensaje, tipo = "info", opciones = {}) => {
    const nuevo = {
      id: `${Date.now()}-${Math.random()}`,
      lista: Array.isArray(opciones && opciones.lista) ? opciones.lista : null,
      titulo: (opciones && opciones.titulo) || null,
      mensaje: String(mensaje || "Operación realizada."),
      tipo: ["success", "error", "warning", "info"].includes(tipo)
        ? tipo
        : "info",
    };

    // Ningún aviso pide "Aceptar": todos salen a un lado y se cierran solos.
    mostrarToast(nuevo);
  }, [mostrarToast]);

  // Advertencia con los colores de la plataforma cuando faltan datos en un formulario
  // (reemplaza los globos nativos del navegador).
  useEffect(() => {
    let pendientes = [];
    let temporizador = null;

    const alInvalido = (e) => {
      const el = e.target;
      if (!(el instanceof HTMLElement)) return;
      e.preventDefault();
      pendientes.push(el);
      window.clearTimeout(temporizador);
      temporizador = window.setTimeout(() => {
        const campos = [...new Set(pendientes)].filter((c) => c.isConnected);
        pendientes = [];
        if (!campos.length) return;
        document.querySelectorAll(".evx-campo-invalido").forEach((n) => n.classList.remove("evx-campo-invalido"));
        campos.forEach((c) => {
          const caja = c.closest(".campo, .selector-evx, .pol-check") || c;
          caja.classList.add("evx-campo-invalido");
          c.addEventListener("input", () => caja.classList.remove("evx-campo-invalido"), { once: true });
          c.addEventListener("change", () => caja.classList.remove("evx-campo-invalido"), { once: true });
        });
        document.querySelectorAll(".evx-msg-campo").forEach((n) => n.remove());
        campos.forEach((c) => {
          const caja = c.closest(".campo") || c.closest("label") || c;
          const msg = document.createElement("div");
          msg.className = "evx-msg-campo";
          msg.setAttribute("role", "alert");
          msg.textContent = mensajeDelCampo(c);
          caja.insertAdjacentElement("afterend", msg);
          const quitar = () => { msg.remove(); caja.classList.remove("evx-campo-invalido"); };
          c.addEventListener("input", quitar, { once: true });
          c.addEventListener("change", quitar, { once: true });
        });
        const primero = campos[0];
        try { primero.focus({ preventScroll: true }); primero.scrollIntoView({ block: "center", behavior: "smooth" }); } catch { /* sin foco */ }
      }, 40);
    };

    document.addEventListener("invalid", alInvalido, true);
    return () => {
      document.removeEventListener("invalid", alInvalido, true);
      window.clearTimeout(temporizador);
    };
  }, [mostrarToast]);

  const confirmar = useCallback((opciones = {}) => {
    return new Promise((resolve) => {
      if (resolverRef.current) {
        resolverRef.current(false);
      }

      resolverRef.current = resolve;
      setDialogo({
        titulo: opciones.titulo || "Confirmar acción",
        mensaje: opciones.mensaje || "¿Deseas continuar?",
        confirmarTexto: opciones.confirmarTexto || "Confirmar",
        cancelarTexto: opciones.cancelarTexto || "Cancelar",
        tipo: opciones.tipo || "warning",
      });
    });
  }, []);

  const cerrarDialogo = useCallback((resultado) => {
    setDialogo(null);

    if (resolverRef.current) {
      resolverRef.current(resultado);
      resolverRef.current = null;
    }
  }, []);

  useEffect(() => {
    return () => {
      if (resolverRef.current) {
        resolverRef.current(false);
        resolverRef.current = null;
      }
    };
  }, []);

  return (
    <NotificacionesContext.Provider value={{ notificar, confirmar }}>
      {children}

      <div className="ev-toast-contenedor" aria-live="polite" aria-atomic="false">
        {toasts.map((toast) => {
          const Icono = iconos[toast.tipo] || Info;

          return (
            <div
              className={`ev-toast ev-toast-${toast.tipo}`}
              key={toast.id}
              role={toast.tipo === "error" ? "alert" : "status"}
            >
              <Icono size={21} />
              <span>
                {toast.titulo && <strong style={{ display: "block" }}>{toast.titulo}</strong>}
                {toast.mensaje}
                {toast.lista && (
                  <ul className="ev-aviso-lista ev-toast-lista">
                    {toast.lista.map((item) => (
                      <li key={item}>{item}</li>
                    ))}
                  </ul>
                )}
              </span>
              <button
                type="button"
                aria-label="Cerrar aviso"
                onClick={() => quitarToast(toast.id)}
              >
                <X size={17} />
              </button>
            </div>
          );
        })}
      </div>

      {dialogo && (
        <div
          className="ev-confirm-fondo"
          role="presentation"
          onMouseDown={(e) => {
            if (e.target === e.currentTarget) cerrarDialogo(false);
          }}
        >
          <section
            className="ev-confirm-modal"
            role="alertdialog"
            aria-modal="true"
            aria-labelledby="ev-confirm-titulo"
            aria-describedby="ev-confirm-mensaje"
          >
            <div className={`ev-confirm-icono ev-confirm-${dialogo.tipo}`}>
              <AlertTriangle size={27} />
            </div>

            <h2 id="ev-confirm-titulo">{dialogo.titulo}</h2>
            <p id="ev-confirm-mensaje">{dialogo.mensaje}</p>

            <div className="ev-confirm-acciones">
              <button
                type="button"
                className="ev-confirm-cancelar"
                onClick={() => cerrarDialogo(false)}
              >
                {dialogo.cancelarTexto}
              </button>
              <button
                type="button"
                className="ev-confirm-aceptar"
                onClick={() => cerrarDialogo(true)}
              >
                {dialogo.confirmarTexto}
              </button>
            </div>
          </section>
        </div>
      )}
    </NotificacionesContext.Provider>
  );
}

// eslint-disable-next-line react-refresh/only-export-components
export function useNotificaciones() {
  const contexto = useContext(NotificacionesContext);

  if (!contexto) {
    throw new Error(
      "useNotificaciones debe utilizarse dentro de NotificacionesProvider."
    );
  }

  return contexto;
}