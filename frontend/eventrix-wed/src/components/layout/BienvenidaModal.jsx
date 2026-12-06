import { useCallback, useEffect, useState } from "react";
import { Sparkles, CalendarDays, Users, CheckCircle2 } from "lucide-react";
import { apiFetch } from "../../services/api";
import "./BienvenidaModal.css";

import { API_ORIGIN } from "../../config";
const API_URL = `${API_ORIGIN}/api/usuario/bienvenida`;

export default function BienvenidaModal() {
  const [estado, setEstado] = useState("cargando");
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState("");

  const verificarBienvenida = useCallback(async () => {
    try {
      const respuesta = await apiFetch(API_URL);

      if (!respuesta.ok) {
        throw new Error(
          respuesta.status === 401
            ? "Tu sesión no está disponible. Inicia sesión nuevamente."
            : "No se pudo consultar el estado de tu bienvenida.",
        );
      }

      const datos = await respuesta.json();

      setEstado(datos.bienvenidaCompletada ? "oculta" : "visible");
    } catch (err) {
      setError(err.message || "No se pudo conectar con EVENTRIX.");
      setEstado("error");
    }
  }, []);

  useEffect(() => {
    let activo = true;

    async function consultar() {
      try {
        const respuesta = await apiFetch(API_URL);

        if (!respuesta.ok) {
          throw new Error(
            respuesta.status === 401
              ? "Tu sesión no está disponible. Inicia sesión nuevamente."
              : "No se pudo consultar el estado de tu bienvenida.",
          );
        }

        const datos = await respuesta.json();

        if (activo) {
          setEstado(datos.bienvenidaCompletada ? "oculta" : "visible");
          setError("");
        }
      } catch (err) {
        if (activo) {
          setError(err.message || "No se pudo conectar con EVENTRIX.");
          setEstado("error");
        }
      }
    }

    consultar();

    return () => {
      activo = false;
    };
  }, []);

  async function comenzar() {
    if (guardando) return;

    setGuardando(true);
    setError("");

    try {
      const respuesta = await apiFetch(API_URL, {
        method: "POST",
      });

      if (!respuesta.ok) {
        throw new Error("No se pudo guardar la bienvenida. Intenta otra vez.");
      }

      const datos = await respuesta.json();

      if (datos.bienvenidaCompletada !== true) {
        throw new Error("El servidor no confirmó la bienvenida.");
      }

      setEstado("oculta");
    } catch (err) {
      setError(err.message || "Ocurrió un error al guardar.");
    } finally {
      setGuardando(false);
    }
  }

  if (estado === "cargando" || estado === "oculta") {
    return null;
  }

  return (
    <div className="eventrix-bienvenida-overlay">
      <section
        className="eventrix-bienvenida-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="eventrix-bienvenida-titulo"
      >
        {estado === "error" ? (
          <>
            <div className="eventrix-bienvenida-icono">
              <Sparkles size={34} />
            </div>

            <h2 id="eventrix-bienvenida-titulo">Conectando con EVENTRIX</h2>

            <p>
              Necesitamos verificar el estado de tu bienvenida para continuar.
            </p>

            {error && (
              <p className="eventrix-bienvenida-error" role="alert">
                {error}
              </p>
            )}

            <button
              type="button"
              className="eventrix-bienvenida-boton"
              onClick={verificarBienvenida}
            >
              Reintentar
            </button>
          </>
        ) : (
          <>
            <div className="eventrix-bienvenida-destello">
              <Sparkles size={22} />
              <span>BIENVENIDO A EVENTRIX</span>
              <Sparkles size={22} />
            </div>

            <div className="eventrix-bienvenida-icono">
              <CalendarDays size={38} />
            </div>

            <h2 id="eventrix-bienvenida-titulo">¡Nos alegra tenerte aquí!</h2>

            <p className="eventrix-bienvenida-descripcion">
              EVENTRIX es el espacio donde puedes organizar, gestionar y hacer
              realidad tus eventos.
            </p>

            <div className="eventrix-bienvenida-beneficios">
              <div>
                <CalendarDays size={23} />
                <span>
                  <strong>Organiza</strong>
                  Tus eventos en un solo lugar
                </span>
              </div>

              <div>
                <Users size={23} />
                <span>
                  <strong>Conecta</strong>
                  Encuentra y gestiona servicios
                </span>
              </div>

              <div>
                <CheckCircle2 size={23} />
                <span>
                  <strong>Gestiona</strong>
                  Utiliza las herramientas de tu panel
                </span>
              </div>
            </div>

            {error && (
              <p className="eventrix-bienvenida-error" role="alert">
                {error}
              </p>
            )}

            <button
              type="button"
              className="eventrix-bienvenida-boton"
              onClick={comenzar}
              disabled={guardando}
            >
              {guardando ? "Guardando..." : "¡Comenzar!"}
            </button>

            <small className="eventrix-bienvenida-nota">
              Esta bienvenida solo aparecerá una vez en tu cuenta.
            </small>
          </>
        )}
      </section>
    </div>
  );
}
