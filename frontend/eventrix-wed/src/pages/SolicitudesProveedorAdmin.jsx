import { useCallback, useEffect, useState } from "react";
import {
  Search,
  RefreshCw,
  ClipboardCheck,
  FileText,
  Download,
  Eye,
  X,
  CheckCircle2,
  XCircle,
  AlertCircle,
  Clock3,
  Building2,
  UserRound,
  Mail,
  Phone,
  Copy,
  ShieldCheck,
} from "lucide-react";
import { apiFetch } from "../services/api";
import { useNotificaciones } from "../context/NotificacionesContext";
import "./SolicitudesProveedorAdmin.css";

import { API_ORIGIN } from "../config";
import Selector from "../components/Selector";
const API = `${API_ORIGIN}/api/solicitudes-proveedor/admin`;

function nombreSolicitante(solicitud) {
  return solicitud.tipoPersona === "JURIDICA"
    ? solicitud.razonSocial || "Empresa sin nombre"
    : solicitud.nombreCompleto || "Solicitante sin nombre";
}

function fecha(valor) {
  if (!valor) return "No disponible";
  const resultado = new Date(valor);
  return Number.isNaN(resultado.getTime())
    ? String(valor)
    : resultado.toLocaleString("es-CO", {
        dateStyle: "medium",
        timeStyle: "short",
      });
}

function tamano(bytes) {
  if (bytes === null || bytes === undefined) return "Tamaño desconocido";
  const numero = Number(bytes);
  if (numero < 1024) return `${numero} B`;
  if (numero < 1048576) return `${(numero / 1024).toFixed(1)} KB`;
  return `${(numero / 1048576).toFixed(2)} MB`;
}

function SolicitudesProveedorAdmin() {
  const { confirmar, notificar } = useNotificaciones();
  const [solicitudes, setSolicitudes] = useState([]);
  const [seleccionada, setSeleccionada] = useState(null);
  const [documentos, setDocumentos] = useState([]);
  const [cargando, setCargando] = useState(true);
  const [cargandoDetalle, setCargandoDetalle] = useState(false);
  const [procesando, setProcesando] = useState(false);
  const [descargando, setDescargando] = useState(null);
  const [busqueda, setBusqueda] = useState("");
  const [filtro, setFiltro] = useState("TODAS");
  const [modalRechazo, setModalRechazo] = useState(false);
  const [motivo, setMotivo] = useState("");
  const [resultadoAprobacion, setResultadoAprobacion] = useState(null);
  const [error, setError] = useState("");

  const mostrarMensaje = (texto, tipo = "exito") => {
    notificar(texto, tipo === "exito" ? "success" : "error");
  };

  const consultarSolicitudes = useCallback(async () => {
    try {
      setCargando(true);
      setError("");

      const respuesta = await apiFetch(API);
      if (!respuesta.ok) {
        const texto = await respuesta.text();
        throw new Error(texto || `Error HTTP ${respuesta.status}`);
      }

      const datos = await respuesta.json();
      setSolicitudes(Array.isArray(datos) ? datos : []);
    } catch (err) {
      console.error("Error consultando solicitudes:", err);
      setError(err.message || "No fue posible cargar las solicitudes.");
    } finally {
      setCargando(false);
    }
  }, []);

  useEffect(() => {
    let activo = true;

    const cargarInicial = async () => {
      try {
        const respuesta = await apiFetch(API);

        if (!respuesta.ok) {
          const texto = await respuesta.text();
          throw new Error(texto || `Error HTTP ${respuesta.status}`);
        }

        const datos = await respuesta.json();

        if (activo) {
          setSolicitudes(Array.isArray(datos) ? datos : []);
          setError("");
        }
      } catch (err) {
        console.error("Error consultando solicitudes:", err);

        if (activo) {
          setError(err.message || "No fue posible cargar las solicitudes.");
        }
      } finally {
        if (activo) {
          setCargando(false);
        }
      }
    };

    cargarInicial();

    return () => {
      activo = false;
    };
  }, []);

  const abrirDetalle = async (solicitud) => {
    try {
      setCargandoDetalle(true);
      setSeleccionada(solicitud);
      setDocumentos([]);
      setResultadoAprobacion(null);

      const respuesta = await apiFetch(`${API}/${solicitud.idSolicitud}`);
      if (!respuesta.ok) {
        const texto = await respuesta.text();
        throw new Error(texto || `Error HTTP ${respuesta.status}`);
      }

      const detalle = await respuesta.json();
      setSeleccionada(detalle);
      setDocumentos(
        Array.isArray(detalle.documentos) ? detalle.documentos : [],
      );
    } catch (err) {
      console.error("Error consultando detalle:", err);
      mostrarMensaje(
        err.message || "No fue posible abrir la solicitud.",
        "error",
      );
      setSeleccionada(null);
    } finally {
      setCargandoDetalle(false);
    }
  };

  const cerrarDetalle = () => {
    if (procesando) return;
    setSeleccionada(null);
    setDocumentos([]);
    setModalRechazo(false);
    setMotivo("");
    setResultadoAprobacion(null);
  };

  const abrirDocumento = async (documento) => {
    try {
      setDescargando(documento.idDocumento);

      const respuesta = await apiFetch(
        `${API_ORIGIN}${documento.urlArchivo}`,
      );

      if (!respuesta.ok) {
        throw new Error(
          `No fue posible abrir el documento. HTTP ${respuesta.status}`,
        );
      }

      const blob = await respuesta.blob();
      const url = URL.createObjectURL(blob);
      const enlace = document.createElement("a");
      enlace.href = url;
      enlace.target = "_blank";
      enlace.rel = "noopener";
      enlace.download =
        documento.nombreArchivo || `documento-${documento.idDocumento}`;
      document.body.appendChild(enlace);
      enlace.click();
      enlace.remove();
      window.setTimeout(() => URL.revokeObjectURL(url), 60000);
    } catch (err) {
      console.error("Error abriendo documento:", err);
      mostrarMensaje(
        err.message || "No fue posible abrir el documento.",
        "error",
      );
    } finally {
      setDescargando(null);
    }
  };

  const aprobarSolicitud = async () => {
    if (!seleccionada || seleccionada.estado !== "PENDIENTE_REVISION_ADMIN")
      return;

    const cantidadRequerida = seleccionada.tipoPersona === "NATURAL" ? 2 : 3;
    if (documentos.length !== cantidadRequerida) {
      mostrarMensaje(
        `Esta solicitud necesita ${cantidadRequerida} documentos para poder aprobarse.`,
        "error",
      );
      return;
    }

    const aceptado = await confirmar({
      titulo: "Aprobar solicitud",
      mensaje: `¿Confirmas la aprobación de ${nombreSolicitante(seleccionada)}? Se creará su cuenta de proveedor.`,
      confirmarTexto: "Aprobar solicitud",
      tipo: "warning",
    });
    if (!aceptado) return;

    try {
      setProcesando(true);

      const respuesta = await apiFetch(
        `${API}/${seleccionada.idSolicitud}/aprobar`,
        {
          method: "POST",
        },
      );

      const resultado = await respuesta.json().catch(() => ({}));
      if (!respuesta.ok) {
        throw new Error(
          resultado.message ||
            resultado.mensaje ||
            `Error HTTP ${respuesta.status}`,
        );
      }

      setResultadoAprobacion(resultado);
      notificar("Solicitud aprobada. La cuenta quedó pendiente de activación.", "success");
      mostrarMensaje(
        "Solicitud aprobada. La cuenta quedó pendiente de activación.",
      );
      await consultarSolicitudes();
    } catch (err) {
      console.error("Error aprobando solicitud:", err);
      mostrarMensaje(
        err.message || "No fue posible aprobar la solicitud.",
        "error",
      );
    } finally {
      setProcesando(false);
    }
  };

  const rechazarSolicitud = async () => {
    if (!seleccionada || !motivo.trim()) {
      mostrarMensaje("Escribe el motivo del rechazo.", "error");
      return;
    }

    try {
      setProcesando(true);

      const respuesta = await apiFetch(
        `${API}/${seleccionada.idSolicitud}/rechazar`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ motivo: motivo.trim() }),
        },
      );

      const resultado = await respuesta.json().catch(() => ({}));
      if (!respuesta.ok) {
        throw new Error(
          resultado.message ||
            resultado.mensaje ||
            `Error HTTP ${respuesta.status}`,
        );
      }

      setModalRechazo(false);
      setMotivo("");
      mostrarMensaje("La solicitud fue rechazada correctamente.");
      await consultarSolicitudes();
      cerrarDetalle();
    } catch (err) {
      console.error("Error rechazando solicitud:", err);
      mostrarMensaje(
        err.message || "No fue posible rechazar la solicitud.",
        "error",
      );
    } finally {
      setProcesando(false);
    }
  };

  const pedirDocumentos = async () => {
    if (!seleccionada) return;

    const aceptado = await confirmar({
      titulo: "Avisar al proveedor",
      mensaje: `Se enviará un correo a ${seleccionada.correo} con un enlace para subir los documentos que faltan. ¿Deseas continuar?`,
      confirmarTexto: "Enviar aviso",
      tipo: "warning",
    });
    if (!aceptado) return;

    try {
      setProcesando(true);

      const respuesta = await apiFetch(
        `${API}/${seleccionada.idSolicitud}/solicitar-documentos`,
        { method: "POST" },
      );

      const resultado = await respuesta.json().catch(() => ({}));
      if (!respuesta.ok) {
        throw new Error(
          resultado.message ||
            resultado.mensaje ||
            `Error HTTP ${respuesta.status}`,
        );
      }

      notificar("Aviso enviado al proveedor.", "success");
      mostrarMensaje(resultado.mensaje || "Aviso enviado al proveedor.");

      // Se vuelve a leer la solicitud para mostrar que el enlace ya fue enviado.
      const detalleRespuesta = await apiFetch(
        `${API}/${seleccionada.idSolicitud}`,
      );
      if (detalleRespuesta.ok) {
        const detalle = await detalleRespuesta.json();
        setSeleccionada(detalle);
        setDocumentos(
          Array.isArray(detalle.documentos) ? detalle.documentos : [],
        );
      }
      await consultarSolicitudes();
    } catch (err) {
      console.error("Error pidiendo documentos:", err);
      mostrarMensaje(
        err.message || "No fue posible enviar el aviso al proveedor.",
        "error",
      );
    } finally {
      setProcesando(false);
    }
  };

  const copiarEnlace = async () => {
    if (!resultadoAprobacion?.tokenActivacion) return;

    const ruta = resultadoAprobacion.rutaActivacion || "/activar-proveedor";
    const url = `${window.location.origin}${ruta}?token=${encodeURIComponent(resultadoAprobacion.tokenActivacion)}`;

    try {
      await navigator.clipboard.writeText(url);
      mostrarMensaje(
        "Enlace de activación copiado. Compártelo con el proveedor.",
      );
    } catch {
      mostrarMensaje(`No se pudo copiar automáticamente. Copia este enlace: ${url}`, "error");
    }
  };

  const solicitudesFiltradas = solicitudes.filter((solicitud) => {
    const texto = busqueda.trim().toLowerCase();
    const nombre = nombreSolicitante(solicitud).toLowerCase();
    const correo = String(solicitud.correo || "").toLowerCase();
    const coincideTexto =
      !texto ||
      nombre.includes(texto) ||
      correo.includes(texto) ||
      String(solicitud.idSolicitud).includes(texto);

    const coincideFiltro = filtro === "TODAS" || solicitud.estado === filtro;
    return coincideTexto && coincideFiltro;
  });

  const pendientes = solicitudes.filter(
    (s) => s.estado === "PENDIENTE_REVISION_ADMIN",
  ).length;

  const recibidas = solicitudes.filter((s) => s.estado === "RECIBIDA").length;

  return (
    <section className="spa-contenedor">
      <header className="spa-encabezado">
        <div>
          <span className="spa-superior">GESTIÓN DE PROVEEDORES</span>
          <h1>Solicitudes de proveedores</h1>
          <p>
            Revisa la información y documentación antes de aprobar o rechazar
            una solicitud.
          </p>
        </div>

        <button
          type="button"
          className="spa-boton spa-boton-secundario"
          onClick={consultarSolicitudes}
          disabled={cargando}
        >
          <RefreshCw size={17} className={cargando ? "spa-girando" : ""} />
          Actualizar
        </button>
      </header>

      <div className="spa-resumen">
        <article className="spa-resumen-card">
          <div className="spa-resumen-icono">
            <ClipboardCheck size={22} />
          </div>
          <div>
            <span>Solicitudes encontradas</span>
            <strong>{solicitudes.length}</strong>
          </div>
        </article>
        <article className="spa-resumen-card">
          <div className="spa-resumen-icono pendiente">
            <Clock3 size={22} />
          </div>
          <div>
            <span>Pendientes de revisión</span>
            <strong>{pendientes}</strong>
          </div>
        </article>
        <article className="spa-resumen-card">
          <div className="spa-resumen-icono recibida">
            <FileText size={22} />
          </div>
          <div>
            <span>Recibidas / incompletas</span>
            <strong>{recibidas}</strong>
          </div>
        </article>
      </div>

      <div className="spa-panel">
        <div className="spa-panel-titulo">
          <div>
            <h2>Bandeja de solicitudes</h2>
            <p>Selecciona una solicitud para revisar sus datos y documentos.</p>
          </div>
        </div>

        <div className="spa-controles">
          <label className="spa-busqueda">
            <Search size={18} />
            <input
              value={busqueda}
              onChange={(e) => setBusqueda(e.target.value)}
              placeholder="Buscar por nombre, correo o número..."
            />
          </label>

          <Selector
            value={filtro}
            onChange={(e) => setFiltro(e.target.value)}
            aria-label="Filtrar solicitudes"
          >
            <option value="TODAS">Todos los estados</option>
            <option value="PENDIENTE_REVISION_ADMIN">
              Pendientes de revisión
            </option>
            <option value="RECIBIDA">Recibidas / incompletas</option>
          </Selector>
        </div>

        {cargando ? (
          <div className="spa-vacio">
            <RefreshCw size={30} className="spa-girando" />
            <strong>Cargando solicitudes...</strong>
          </div>
        ) : error ? (
          <div className="spa-vacio spa-error">
            <AlertCircle size={30} />
            <strong>No fue posible cargar las solicitudes</strong>
            <p>{error}</p>
            <button
              className="spa-boton spa-boton-principal"
              onClick={consultarSolicitudes}
            >
              Intentar nuevamente
            </button>
          </div>
        ) : solicitudesFiltradas.length === 0 ? (
          <div className="spa-vacio">
            <ClipboardCheck size={36} />
            <strong>No hay solicitudes para mostrar</strong>
            <p>
              Cuando un proveedor complete su documentación, aparecerá aquí para
              revisión.
            </p>
          </div>
        ) : (
          <div className="spa-tabla-contenedor">
            <table className="spa-tabla">
              <thead>
                <tr>
                  <th>Solicitante</th>
                  <th>Tipo</th>
                  <th>Correo</th>
                  <th>Fecha</th>
                  <th>Estado</th>
                  <th>Acción</th>
                </tr>
              </thead>
              <tbody>
                {solicitudesFiltradas.map((solicitud) => (
                  <tr key={solicitud.idSolicitud}>
                    <td>
                      <strong>{nombreSolicitante(solicitud)}</strong>
                      <small>Solicitud #{solicitud.idSolicitud}</small>
                    </td>
                    <td>
                      {solicitud.tipoPersona === "JURIDICA"
                        ? "Jurídica"
                        : "Natural"}
                    </td>
                    <td>{solicitud.correo}</td>
                    <td>{fecha(solicitud.fechaCreacion)}</td>
                    <td>
                      <span
                        className={`spa-estado ${solicitud.estado === "PENDIENTE_REVISION_ADMIN" ? "pendiente" : "recibida"}`}
                      >
                        {solicitud.estado === "PENDIENTE_REVISION_ADMIN"
                          ? "Pendiente"
                          : "Recibida"}
                      </span>
                    </td>
                    <td>
                      <button
                        type="button"
                        className="spa-ver"
                        onClick={() => abrirDetalle(solicitud)}
                      >
                        <Eye size={16} /> Revisar
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {seleccionada && (
        <div
          className="spa-overlay"
          onMouseDown={(e) => {
            if (e.target === e.currentTarget) cerrarDetalle();
          }}
        >
          <section
            className="spa-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="spa-modal-titulo"
          >
            <header className="spa-modal-header">
              <div>
                <span className="spa-superior">
                  SOLICITUD #{seleccionada.idSolicitud}
                </span>
                <h2 id="spa-modal-titulo">{nombreSolicitante(seleccionada)}</h2>
                <p>Revisión de datos y documentos del solicitante</p>
              </div>
              <button
                type="button"
                className="spa-cerrar"
                onClick={cerrarDetalle}
                disabled={procesando}
                aria-label="Cerrar"
              >
                <X size={21} />
              </button>
            </header>

            {cargandoDetalle ? (
              <div className="spa-vacio">
                <RefreshCw size={28} className="spa-girando" /> Cargando
                información...
              </div>
            ) : (
              <div className="spa-modal-contenido">
                <div className="spa-datos-grid">
                  <article className="spa-dato">
                    <span>Tipo de persona</span>
                    <strong>
                      {seleccionada.tipoPersona === "JURIDICA" ? (
                        <>
                          <Building2 size={16} /> Jurídica
                        </>
                      ) : (
                        <>
                          <UserRound size={16} /> Natural
                        </>
                      )}
                    </strong>
                  </article>
                  <article className="spa-dato">
                    <span>Correo electrónico</span>
                    <strong>
                      <Mail size={16} />{" "}
                      {seleccionada.correo || "No registrado"}
                    </strong>
                  </article>
                  <article className="spa-dato">
                    <span>Teléfono</span>
                    <strong>
                      <Phone size={16} />{" "}
                      {seleccionada.telefonoContacto || "No registrado"}
                    </strong>
                  </article>
                  <article className="spa-dato">
                    <span>Fecha de solicitud</span>
                    <strong>{fecha(seleccionada.fechaCreacion)}</strong>
                  </article>
                </div>

                <div className="spa-seccion-detalle">
                  <h3>Información del solicitante</h3>
                  {seleccionada.tipoPersona === "JURIDICA" ? (
                    <div className="spa-campos">
                      <div>
                        <span>Razón social</span>
                        <strong>
                          {seleccionada.razonSocial || "No registrada"}
                        </strong>
                      </div>
                      <div>
                        <span>NIT</span>
                        <strong>
                          {seleccionada.nit || "No registrado"}
                          {seleccionada.digitoVerificacion
                            ? `-${seleccionada.digitoVerificacion}`
                            : ""}
                        </strong>
                      </div>
                      <div>
                        <span>Representante legal</span>
                        <strong>
                          {seleccionada.nombreRepresentante || "No registrado"}
                        </strong>
                      </div>
                      <div>
                        <span>Documento representante</span>
                        <strong>
                          {seleccionada.tipoDocumentoRepresentante || ""}{" "}
                          {seleccionada.numeroDocumentoRepresentante ||
                            "No registrado"}
                        </strong>
                      </div>
                    </div>
                  ) : (
                    <div className="spa-campos">
                      <div>
                        <span>Nombre completo</span>
                        <strong>
                          {seleccionada.nombreCompleto || "No registrado"}
                        </strong>
                      </div>
                      <div>
                        <span>Documento</span>
                        <strong>
                          {seleccionada.tipoDocumentoTitular || ""}{" "}
                          {seleccionada.numeroDocumentoTitular ||
                            "No registrado"}
                        </strong>
                      </div>
                    </div>
                  )}
                </div>

                <div className="spa-seccion-detalle">
                  <h3>Documentos adjuntos ({documentos.length})</h3>
                  {documentos.length === 0 ? (
                    <div className="spa-documentos-vacios">
                      <AlertCircle size={19} /> Esta solicitud todavía no tiene
                      documentos cargados.
                    </div>
                  ) : (
                    <div className="spa-documentos">
                      {documentos.map((documento) => (
                        <article
                          className="spa-documento"
                          key={documento.idDocumento}
                        >
                          <div className="spa-documento-icono">
                            <FileText size={22} />
                          </div>
                          <div className="spa-documento-info">
                            <strong>
                              {documento.nombreArchivo ||
                                documento.tipoDocumento}
                            </strong>
                            <span>
                              {String(documento.tipoDocumento || "").replaceAll(
                                "_",
                                " ",
                              )}{" "}
                              · {tamano(documento.tamanoBytes)}
                            </span>
                            <small>
                              Estado: {documento.estado || "Cargado"}
                            </small>
                          </div>
                          <button
                            type="button"
                            className="spa-documento-abrir"
                            onClick={() => abrirDocumento(documento)}
                            disabled={descargando === documento.idDocumento}
                          >
                            {descargando === documento.idDocumento ? (
                              <RefreshCw size={17} className="spa-girando" />
                            ) : (
                              <Download size={17} />
                            )}
                            Abrir
                          </button>
                        </article>
                      ))}
                    </div>
                  )}
                </div>

                {(seleccionada.documentosFaltantes || []).length > 0 &&
                  (seleccionada.estado === "RECIBIDA" ||
                    seleccionada.estado === "PENDIENTE_REVISION_ADMIN") && (
                    <div className="spa-aviso spa-faltantes">
                      <AlertCircle size={19} />
                      <div>
                        <strong>
                          Al proveedor le faltan{" "}
                          {seleccionada.documentosFaltantes.length === 1
                            ? "1 documento"
                            : `${seleccionada.documentosFaltantes.length} documentos`}
                        </strong>
                        <ul>
                          {seleccionada.documentosFaltantes.map((d) => (
                            <li key={d.tipo}>{d.etiqueta}</li>
                          ))}
                        </ul>
                        {seleccionada.enlaceDocumentosVigenteHasta ? (
                          <small>
                            Ya se le envió un enlace para subirlos, vigente
                            hasta {fecha(seleccionada.enlaceDocumentosVigenteHasta)}.
                          </small>
                        ) : (
                          <small>
                            Puedes avisarle por correo para que los suba sin
                            tener que registrarse de nuevo.
                          </small>
                        )}
                        <button
                          type="button"
                          className="spa-boton spa-boton-principal"
                          onClick={pedirDocumentos}
                          disabled={procesando}
                        >
                          <Mail size={17} />{" "}
                          {seleccionada.enlaceDocumentosVigenteHasta
                            ? "Volver a enviar el aviso"
                            : "Avisar al proveedor"}
                        </button>
                      </div>
                    </div>
                  )}

                {resultadoAprobacion && (
                  <div className="spa-activacion">
                    <div className="spa-activacion-titulo">
                      <ShieldCheck size={22} />
                      <div>
                        <strong>Proveedor aprobado</strong>
                        <span>
                          Cuenta creada; falta que el proveedor la active.
                        </span>
                      </div>
                    </div>
                    <p>
                      Correo: <strong>{resultadoAprobacion.correo}</strong>
                    </p>
                    <p>
                      El enlace de activación vence en 48 horas. Cópialo y
                      compártelo con el proveedor.
                    </p>
                    <button
                      type="button"
                      className="spa-boton spa-boton-principal"
                      onClick={copiarEnlace}
                    >
                      <Copy size={17} /> Copiar enlace de activación
                    </button>
                    <small>
                      El sistema todavía no envía este enlace por correo
                      automáticamente.
                    </small>
                  </div>
                )}

                {modalRechazo && (
                  <div className="spa-rechazo">
                    <label htmlFor="spa-motivo">Motivo del rechazo</label>
                    <textarea
                      id="spa-motivo"
                      value={motivo}
                      onChange={(e) => setMotivo(e.target.value)}
                      rows={4}
                      maxLength={5000}
                      placeholder="Explica claramente por qué se rechaza la solicitud..."
                    />
                    <div className="spa-rechazo-acciones">
                      <button
                        type="button"
                        className="spa-boton spa-boton-secundario"
                        onClick={() => setModalRechazo(false)}
                        disabled={procesando}
                      >
                        Cancelar
                      </button>
                      <button
                        type="button"
                        className="spa-boton spa-boton-rechazar"
                        onClick={rechazarSolicitud}
                        disabled={procesando || !motivo.trim()}
                      >
                        <XCircle size={17} />{" "}
                        {procesando ? "Procesando..." : "Confirmar rechazo"}
                      </button>
                    </div>
                  </div>
                )}
              </div>
            )}

            {!cargandoDetalle &&
              seleccionada.estado === "PENDIENTE_REVISION_ADMIN" &&
              !resultadoAprobacion &&
              !modalRechazo && (
                <footer className="spa-modal-acciones">
                  <button
                    type="button"
                    className="spa-boton spa-boton-rechazar"
                    onClick={() => setModalRechazo(true)}
                    disabled={procesando}
                  >
                    <XCircle size={17} /> Rechazar solicitud
                  </button>
                  <button
                    type="button"
                    className="spa-boton spa-boton-principal"
                    onClick={aprobarSolicitud}
                    disabled={
                      procesando ||
                      documentos.length !==
                        (seleccionada.tipoPersona === "NATURAL" ? 2 : 3)
                    }
                  >
                    <CheckCircle2 size={17} />{" "}
                    {procesando ? "Procesando..." : "Aprobar proveedor"}
                  </button>
                </footer>
              )}

            {resultadoAprobacion && (
              <footer className="spa-modal-acciones">
                <button
                  type="button"
                  className="spa-boton spa-boton-secundario"
                  onClick={cerrarDetalle}
                >
                  Cerrar
                </button>
              </footer>
            )}
          </section>
        </div>
      )}
    </section>
  );
}

export default SolicitudesProveedorAdmin;
