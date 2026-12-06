import { useEffect, useState } from "react";
import { Check, ArrowLeft, UploadCloud, FileText } from "lucide-react";
import PantallaAuth from "./PantallaAuth";
import "./CompletarDocumentos.css";

const TAMANO_MAXIMO = 10 * 1024 * 1024;
const EXTENSIONES = ["pdf", "jpg", "jpeg", "png"];

function leerJson(texto) {
  try {
    return texto ? JSON.parse(texto) : null;
  } catch {
    return null;
  }
}

// Página a la que llega el proveedor desde el correo "Faltan documentos en tu solicitud".
export default function CompletarDocumentos({
  token,
  logo,
  marca,
  heroImage,
  apiUrl,
  alVolver,
}) {
  const [info, setInfo] = useState(null);
  const [archivos, setArchivos] = useState({});
  const [errorCarga, setErrorCarga] = useState("");
  const [error, setError] = useState("");
  const [mensaje, setMensaje] = useState("");
  const [cargando, setCargando] = useState(true);
  const [enviando, setEnviando] = useState(false);

  useEffect(() => {
    let activo = true;

    async function consultar() {
      if (!token) {
        setErrorCarga(
          "No se encontró el enlace. Abre el enlace completo que recibiste por correo.",
        );
        setCargando(false);
        return;
      }
      try {
        const respuesta = await fetch(
          `${apiUrl}/solicitudes-proveedor/carga/${encodeURIComponent(token)}`,
        );
        const datos = leerJson(await respuesta.text());
        if (!activo) return;
        if (!respuesta.ok) {
          setErrorCarga(datos?.mensaje || datos?.error || "El enlace no es válido.");
        } else {
          setInfo(datos);
        }
      } catch {
        if (activo) {
          setErrorCarga(
            "No se pudo conectar con el servidor. Intenta de nuevo en unos minutos.",
          );
        }
      } finally {
        if (activo) setCargando(false);
      }
    }

    consultar();
    return () => {
      activo = false;
    };
  }, [token, apiUrl]);

  function elegir(tipo, evento) {
    const archivo = evento.target.files?.[0];
    setError("");
    if (!archivo) return;

    const extension = archivo.name.split(".").pop().toLowerCase();
    if (!EXTENSIONES.includes(extension)) {
      setError("Solo se permiten archivos PDF, JPG o PNG.");
      evento.target.value = "";
      return;
    }
    if (archivo.size > TAMANO_MAXIMO) {
      setError("Cada documento debe pesar máximo 10 MB.");
      evento.target.value = "";
      return;
    }
    setArchivos((actual) => ({ ...actual, [tipo]: archivo }));
  }

  async function enviar(evento) {
    evento.preventDefault();
    setError("");

    const faltantes = info?.faltantes || [];
    if (faltantes.some((f) => !archivos[f.tipo])) {
      setError("Adjunta todos los documentos que se piden.");
      return;
    }

    const formulario = new FormData();
    formulario.append("token", token);
    faltantes.forEach((f) => {
      formulario.append("tipos", f.tipo);
      formulario.append("documentos", archivos[f.tipo]);
    });

    setEnviando(true);
    try {
      const respuesta = await fetch(`${apiUrl}/solicitudes-proveedor/carga`, {
        method: "POST",
        body: formulario,
      });
      const datos = leerJson(await respuesta.text());
      if (!respuesta.ok) {
        throw new Error(datos?.mensaje || datos?.error || "No se pudieron enviar los documentos.");
      }
      setMensaje(
        datos?.mensaje ||
          "Recibimos tus documentos. Un administrador los revisará pronto.",
      );
    } catch (e) {
      setError(
        e instanceof TypeError
          ? "No se pudo conectar con el servidor. Intenta de nuevo."
          : e.message,
      );
    } finally {
      setEnviando(false);
    }
  }

  return (
    <PantallaAuth
      heroImage={heroImage}
      logo={logo}
      marca={marca}
      lema="DOCUMENTOS DE PROVEEDOR"
    >
          {cargando ? (
            <p className="login-description">Cargando...</p>
          ) : mensaje ? (
            <div className="session-success">
              <span className="success-icon">
                <Check size={30} />
              </span>
              <h2>Documentos enviados</h2>
              <p>{mensaje}</p>
              <button className="btn-login" onClick={alVolver}>
                Volver a EVENTRIX
              </button>
            </div>
          ) : errorCarga ? (
            <>
              <h1>No pudimos abrir el enlace</h1>
              <p className="error-message">{errorCarga}</p>
              <button className="back-link" onClick={alVolver}>
                <ArrowLeft size={14} /> Volver a EVENTRIX
              </button>
            </>
          ) : (
            <>
              <h1>Completa tu solicitud</h1>
              <p className="login-description">
                {info?.nombre ? `${info.nombre}, ` : ""}adjunta los documentos
                que faltan. Aceptamos PDF, JPG o PNG de hasta 10 MB.
              </p>

              <form onSubmit={enviar} data-sin-guardia="1">
                <div className="completar-docs">
                  {(info?.faltantes || []).map((f, i) => (
                    <label className="completar-doc" key={f.tipo}>
                      <span className="completar-doc-num">
                        {String(i + 1).padStart(2, "0")}
                      </span>
                      <span className="completar-doc-texto">
                        <strong>{f.etiqueta}</strong>
                        <small>
                          {archivos[f.tipo] ? (
                            <>
                              <FileText size={13} /> {archivos[f.tipo].name}
                            </>
                          ) : (
                            "Ningún archivo seleccionado"
                          )}
                        </small>
                      </span>
                      <span className="completar-doc-boton">
                        <UploadCloud size={16} /> Elegir
                      </span>
                      <input
                        type="file"
                        accept=".pdf,.jpg,.jpeg,.png"
                        onChange={(e) => elegir(f.tipo, e)}
                      />
                    </label>
                  ))}
                </div>

                {error && <p className="error-message">{error}</p>}

                <button className="btn-login" type="submit" disabled={enviando}>
                  {enviando ? "Enviando..." : "Enviar documentos"}
                </button>
              </form>

              <button className="back-link" onClick={alVolver}>
                <ArrowLeft size={14} /> Volver a EVENTRIX
              </button>
            </>
          )}
    </PantallaAuth>
  );
}
