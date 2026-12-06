import { useState } from "react";
import { Lock, Mail, Check, ArrowLeft, LogIn } from "lucide-react";
import PantallaAuth from "./PantallaAuth";
import { validarClave } from "../utils/validaciones";

// Pantallas de recuperación de contraseña.
//  modo "solicitar":   el usuario escribe su correo y recibe el enlace.
//  modo "restablecer": llega desde el enlace del correo (?token=...) y escribe la nueva clave.
function leerJson(texto) {
  try {
    return texto ? JSON.parse(texto) : null;
  } catch {
    return null;
  }
}

export default function RecuperarClave({
  modo,
  token,
  logo,
  marca,
  heroImage,
  apiUrl,
  alVolver,
}) {
  const [correo, setCorreo] = useState("");
  const [clave, setClave] = useState("");
  const [confirmar, setConfirmar] = useState("");
  const [error, setError] = useState("");
  const [mensaje, setMensaje] = useState("");
  const [cargando, setCargando] = useState(false);

  async function enviar(ruta, cuerpo) {
    let respuesta;
    try {
      respuesta = await fetch(`${apiUrl}/auth/${ruta}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(cuerpo),
      });
    } catch {
      throw new Error(
        "No se pudo conectar con el servidor. Intenta de nuevo en unos minutos.",
      );
    }

    const texto = await respuesta.text();
    const datos = leerJson(texto);

    if (!respuesta.ok) {
      throw new Error(
        datos?.mensaje || datos?.error ||
          datos?.mensaje ||
          datos?.message ||
          "No se pudo completar la solicitud.",
      );
    }
    return datos;
  }

  async function solicitar(evento) {
    evento.preventDefault();
    setError("");
    const limpio = correo.trim();
    if (!limpio) {
      setError("Escribe el correo de tu cuenta.");
      return;
    }
    setCargando(true);
    try {
      const datos = await enviar("olvide-clave", { correo: limpio });
      setMensaje(
        datos?.mensaje ||
          "Si el correo está registrado, te enviamos un enlace para restablecer tu contraseña.",
      );
    } catch (e) {
      setError(e.message);
    } finally {
      setCargando(false);
    }
  }

  async function restablecer(evento) {
    evento.preventDefault();
    setError("");
    if (!token) {
      setError(
        "No se encontró el enlace. Abre el enlace completo que recibiste por correo.",
      );
      return;
    }
    const errorClave = validarClave(clave);
    if (errorClave) {
      setError(errorClave);
      return;
    }
    if (clave !== confirmar) {
      setError("Las contraseñas no coinciden.");
      return;
    }
    setCargando(true);
    try {
      const datos = await enviar("restablecer-clave", { token, clave });
      // El enlace ya se usó: se limpia la dirección para que no vuelva a abrirse esta pantalla.
      window.history.replaceState({}, "", "/");
      setMensaje(
        datos?.mensaje ||
          "Tu contraseña fue actualizada. Ya puedes iniciar sesión.",
      );
    } catch (e) {
      setError(e.message);
    } finally {
      setCargando(false);
    }
  }

  const restableciendo = modo === "restablecer";

  return (
    <PantallaAuth
      heroImage={heroImage}
      logo={logo}
      marca={marca}
      lema={restableciendo ? "NUEVA CONTRASEÑA" : "RECUPERAR CONTRASEÑA"}
    >
          {mensaje ? (
            <div className="session-success">
              <span className="success-icon">
                <Check size={30} />
              </span>
              <h2>{restableciendo ? "Contraseña actualizada" : "Revisa tu correo"}</h2>
              <p>{mensaje}</p>
              {!restableciendo && (
                <p>
                  El enlace es válido por 1 hora. Si no lo ves, revisa la
                  carpeta de spam.
                </p>
              )}
              <button className="btn-login" onClick={alVolver}>
                <LogIn size={20} /> Ir a iniciar sesión
              </button>
            </div>
          ) : restableciendo ? (
            <>
              <h1>Crea tu nueva contraseña</h1>
              <p className="login-description">
                Mínimo 8 caracteres, con letras y números.
              </p>

              <form onSubmit={restablecer}>
                <div className="campo">
                  <Lock size={22} strokeWidth={1.6} />
                  <input
                    type="password"
                    placeholder="Nueva contraseña"
                    aria-label="Nueva contraseña"
                    value={clave}
                    onChange={(e) => setClave(e.target.value)}
                    minLength={8}
                    maxLength={15}
                    required
                  />
                </div>

                <div className="campo">
                  <Lock size={22} strokeWidth={1.6} />
                  <input
                    type="password"
                    placeholder="Confirmar contraseña"
                    aria-label="Confirmar contraseña"
                    value={confirmar}
                    onChange={(e) => setConfirmar(e.target.value)}
                    minLength={8}
                    maxLength={15}
                    required
                  />
                </div>

                {error && <p className="error-message">{error}</p>}

                <button className="btn-login" type="submit" disabled={cargando}>
                  {cargando ? "Guardando..." : "Guardar contraseña"}
                </button>
              </form>

              <button className="back-link" onClick={alVolver}>
                <ArrowLeft size={14} /> Volver al inicio de sesión
              </button>
            </>
          ) : (
            <>
              <h1>¿Olvidaste tu contraseña?</h1>
              <p className="login-description">
                Escribe el correo de tu cuenta y te enviaremos un enlace para
                crear una nueva contraseña.
              </p>

              <form onSubmit={solicitar}>
                <div className="campo">
                  <Mail size={22} strokeWidth={1.6} />
                  <input
                    type="email"
                    placeholder="Correo electrónico"
                    aria-label="Correo electrónico"
                    value={correo}
                    onChange={(e) => setCorreo(e.target.value)}
                    required
                  />
                </div>

                {error && <p className="error-message">{error}</p>}

                <button className="btn-login" type="submit" disabled={cargando}>
                  {cargando ? "Enviando..." : "Enviar enlace"}
                </button>
              </form>

              <button className="back-link" onClick={alVolver}>
                <ArrowLeft size={14} /> Volver al inicio de sesión
              </button>
            </>
          )}
    </PantallaAuth>
  );
}
