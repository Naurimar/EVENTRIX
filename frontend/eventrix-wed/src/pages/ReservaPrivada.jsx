import { useCallback, useEffect, useRef, useState } from "react";
import {
  Lock,
  MessageCircle,
  CalendarClock,
  Image as Img,
  X,
  Send,
  Trash2,
  Check,
  Upload,
  CreditCard,
  ShieldCheck,
  Download,
  Users,
  CalendarDays,
} from "lucide-react";
import { reservasPrivadasApi, serviciosApi } from "../services/api";
import { useNotificaciones } from "../context/NotificacionesContext";
import { Aviso } from "./servicios/comunes";
import { moneda, urlImagen } from "./servicios/utilidades";

/**
 * Panel privado de una reserva. Cliente y proveedor lo usan por igual.
 * Todo se bloquea hasta que los pagos APROBADOS alcancen el anticipo del proveedor.
 */
export default function ReservaPrivada({ solicitud, rol, onCerrar, onPagar }) {
  const [tab, setTab] = useState("chat");
  const [ant, setAnt] = useState(null);
  const [aviso, setAviso] = useState(null);
  const id = solicitud.idSolicitud;
  const esProveedor = rol === "PROVEEDOR";
  const { notificar } = useNotificaciones();
  const avisado = useRef(false);
  const raiz = useRef(null);

  // El panel se dibuja al final de la lista: al abrirlo, la pantalla baja hasta él.
  useEffect(() => {
    raiz.current?.scrollIntoView({ behavior: "smooth", block: "start" });
  }, []);

  const textoBloqueo = esProveedor
    ? "El chat y las visitas se habilitan cuando el cliente pague el 50 % de anticipo."
    : "Para habilitar el chat y las visitas primero debes pagar el 50 % de anticipo.";

  useEffect(() => {
    reservasPrivadasApi
      .anticipo(id)
      .then((datos) => {
        setAnt(datos);
        // Sin anticipo: se avisa y se muestran las fotos y videos del proveedor.
        if (!datos.completado) {
          setTab("material");
          if (!avisado.current) {
            avisado.current = true;
            notificar(textoBloqueo, "warning");
          }
        }
      })
      .catch((e) => setAviso({ tipo: "error", texto: e.message }));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const elegirTab = (nombre) => {
    if (nombre !== "material" && ant && !ant.completado) {
      notificar(textoBloqueo, "warning");
      return;
    }
    setTab(nombre);
  };

  const pct =
    ant && Number(ant.anticipoRequerido) > 0
      ? Math.min(
          100,
          Math.round(
            (Number(ant.pagadoAprobado) / Number(ant.anticipoRequerido)) * 100,
          ),
        )
      : 0;

  const bloqueado = !!ant && !ant.completado;
  const puedePagar = !esProveedor && typeof onPagar === "function";

  const tarjeta = (Icono, titulo, textoCliente, textoProveedor) => (
    <div className="rp-bloq">
      <div className="rp-bloq-icono">
        <Icono size={34} />
        <span className="rp-candado">
          <Lock size={14} />
        </span>
      </div>
      <h4>{titulo}</h4>
      <p>{esProveedor ? textoProveedor : textoCliente}</p>
      <div className="rp-progreso">
        <div className="sv-barra">
          <span style={{ width: `${pct}%` }} />
        </div>
        <strong>{pct}%</strong>
      </div>
      {puedePagar && (
        <button type="button" className="rp-pagar" onClick={onPagar}>
          <CreditCard size={16} /> Realizar pago ahora
        </button>
      )}
    </div>
  );

  return (
    <div className="sv-form sv-privada rp" ref={raiz}>
      <div className="rp-cabecera">
        <span className="rp-cab-icono">
          <CalendarDays size={30} />
        </span>
        <div className="rp-cab-texto">
          <h3>{solicitud.servicio} · coordinación</h3>
          <p>Comparte, conversa y accede a los contenidos de tu evento.</p>
        </div>
        <button type="button" className="rp-cerrar" onClick={onCerrar}>
          <X size={15} /> Cerrar
        </button>
      </div>
      <Aviso aviso={aviso} />

      <div className="rp-tabs" role="tablist">
        <button
          type="button"
          role="tab"
          aria-selected={tab === "chat"}
          className={tab === "chat" ? "activo" : ""}
          onClick={() => elegirTab("chat")}
        >
          <MessageCircle size={17} /> Chat
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === "visitas"}
          className={tab === "visitas" ? "activo" : ""}
          onClick={() => elegirTab("visitas")}
        >
          <Users size={17} /> Visitas
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === "material"}
          className={tab === "material" ? "activo" : ""}
          onClick={() => elegirTab("material")}
        >
          <Img size={17} /> Fotos y videos
        </button>
      </div>

      {!ant ? (
        <p className="sv-vacio">Cargando…</p>
      ) : bloqueado ? (
        <div className="rp-rejilla">
          <div className="rp-columna-bloq">
            {tarjeta(
              MessageCircle,
              "Chat bloqueado",
              "Para activar el chat, completa el pago del 50 % de tu reserva.",
              "El chat se activa cuando el cliente complete el pago del 50 %.",
            )}
            {tarjeta(
              Users,
              "Visitas bloqueadas",
              "Para ver las visitas, completa el pago del 50 % de tu reserva.",
              "Las visitas se activan cuando el cliente complete el pago del 50 %.",
            )}
          </div>
          <div className="rp-material">
            <div className="rp-material-cab">
              <span className="rp-check">
                <Check size={22} />
              </span>
              <div>
                <h4>Fotos y videos disponibles</h4>
                <p>
                  {esProveedor
                    ? "Aquí gestionas el contenido que ven tus clientes."
                    : "Aquí puedes ver y descargar el contenido del servicio."}
                </p>
              </div>
            </div>
            <Material
              idServicio={solicitud.idServicio}
              esProveedor={esProveedor}
            />
          </div>
        </div>
      ) : tab === "material" ? (
        <div className="rp-material rp-completo">
          <Material
            idServicio={solicitud.idServicio}
            esProveedor={esProveedor}
          />
        </div>
      ) : tab === "chat" ? (
        <Chat id={id} />
      ) : (
        <Visitas id={id} esProveedor={esProveedor} />
      )}

      {ant && (
        <div className={`rp-franja${bloqueado ? "" : " ok"}`}>
          <span className="rp-franja-icono">
            <ShieldCheck size={24} />
          </span>
          <div className="rp-franja-texto">
            <strong>
              {bloqueado
                ? "Tu pago del 50 % activa el acceso completo a chat, visitas y más."
                : "Anticipo completado: el chat y las visitas están habilitados."}
            </strong>
            <small>
              Anticipo ({Number(ant.valorConfigurado)} %): {moneda(ant.pagadoAprobado)} aprobado de{" "}
              {moneda(ant.anticipoRequerido)}. Solo cuentan los pagos confirmados por la pasarela.
            </small>
          </div>
          {bloqueado && puedePagar && (
            <button type="button" className="rp-franja-btn" onClick={onPagar}>
              Ver detalles del pago →
            </button>
          )}
        </div>
      )}
    </div>
  );
}

function Chat({ id }) {
  const [msgs, setMsgs] = useState([]);
  const [texto, setTexto] = useState("");
  const [aviso, setAviso] = useState(null);
  const cargar = useCallback(
    () =>
      reservasPrivadasApi
        .mensajes(id)
        .then(setMsgs)
        .catch((e) => setAviso({ tipo: "error", texto: e.message })),
    [id],
  );

  useEffect(() => {
    cargar();
    const t = setInterval(cargar, 15000);
    return () => clearInterval(t);
  }, [cargar]);

  const enviar = async (e) => {
    e.preventDefault();
    if (!texto.trim()) {
      setAviso({ tipo: "error", texto: "Escribe un mensaje." });
      return;
    }
    try {
      await reservasPrivadasApi.enviarMensaje(id, texto.trim());
      setTexto("");
      setAviso(null);
      cargar();
    } catch (err) {
      setAviso({ tipo: "error", texto: err.message });
    }
  };

  return (
    <div className="sv-chat">
      <Aviso aviso={aviso} />
      <div className="sv-chat-lista">
        {msgs.length === 0 ? (
          <p className="sv-vacio">Aún no hay mensajes.</p>
        ) : (
          msgs.map((m) => (
            <div
              key={m.idMensaje}
              className={`sv-burbuja ${m.mio ? "mio" : ""}`}
            >
              <small>
                {m.emisor} · {String(m.creadoEn).replace("T", " ").slice(0, 16)}
              </small>
              <p>{m.texto}</p>
            </div>
          ))
        )}
      </div>
      <form className="sv-acciones" onSubmit={enviar}>
        <input
          value={texto}
          maxLength={1000}
          placeholder="Escribe un mensaje…"
          onChange={(e) => setTexto(e.target.value)}
          style={{ flex: 1 }}
        />
        <button type="submit" className="sv-btn oro">
          <Send size={15} /> Enviar
        </button>
      </form>
    </div>
  );
}

function Visitas({ id, esProveedor }) {
  const [lista, setLista] = useState([]);
  const [fecha, setFecha] = useState("");
  const [nota, setNota] = useState("");
  const [error, setError] = useState("");
  const [aviso, setAviso] = useState(null);
  const [reprog, setReprog] = useState(null);
  const cargar = useCallback(
    () =>
      reservasPrivadasApi
        .visitas(id)
        .then(setLista)
        .catch((e) => setAviso({ tipo: "error", texto: e.message })),
    [id],
  );

  useEffect(() => {
    cargar();
  }, [cargar]);

  const solicitar = async (e) => {
    e.preventDefault();
    if (!fecha) {
      setError("Indica la fecha y hora de la visita.");
      return;
    }
    if (new Date(fecha) <= new Date()) {
      setError("La visita debe ser en una fecha futura.");
      return;
    }
    setError("");
    try {
      await reservasPrivadasApi.solicitarVisita(
        id,
        fecha.length === 16 ? `${fecha}:00` : fecha,
        nota.trim() || null,
      );
      setFecha("");
      setNota("");
      setAviso({ tipo: "ok", texto: "Visita solicitada." });
      cargar();
    } catch (err) {
      setAviso({ tipo: "error", texto: err.message });
    }
  };

  const responder = async (v, estado) => {
    try {
      await reservasPrivadasApi.responderVisita(v.idVisita, estado, null);
      cargar();
    } catch (err) {
      setAviso({ tipo: "error", texto: err.message });
    }
  };

  const proponer = async (e) => {
    e.preventDefault();
    if (!reprog.fecha || new Date(reprog.fecha) <= new Date()) {
      setAviso({ tipo: "error", texto: "Elige una fecha y hora futuras." });
      return;
    }
    try {
      await reservasPrivadasApi.reprogramarVisita(
        reprog.idVisita,
        reprog.fecha.length === 16 ? `${reprog.fecha}:00` : reprog.fecha,
        reprog.nota.trim() || null,
      );
      setReprog(null);
      setAviso({ tipo: "ok", texto: "Enviaste otra fecha al cliente." });
      cargar();
    } catch (err) {
      setAviso({ tipo: "error", texto: err.message });
    }
  };

  return (
    <div>
      <Aviso aviso={aviso} />
      {esProveedor ? (
        <p className="sv-desc">
          El cliente solicita las visitas. Tú puedes aceptarlas o, si esa fecha
          no te sirve, proponer otra.
        </p>
      ) : (
      <form className="sv-grid" onSubmit={solicitar} noValidate>
        <label>
          Fecha y hora
          <input
            type="datetime-local"
            value={fecha}
            onChange={(e) => {
              setFecha(e.target.value);
              setError("");
            }}
          />
          {error && (
            <small className="sv-error-campo" role="alert">
              {error}
            </small>
          )}
        </label>
        <label>
          Nota (opcional)
          <input
            value={nota}
            maxLength={300}
            onChange={(e) => setNota(e.target.value)}
          />
        </label>
        <button type="submit" className="sv-btn oro">
          Solicitar visita
        </button>
      </form>
      )}
      {lista.length === 0 ? (
        <p className="sv-vacio">No hay visitas programadas.</p>
      ) : (
        <ul className="sv-resumen">
          {lista.map((v) => (
            <li key={v.idVisita}>
              <div>
                <strong>
                  {String(v.fechaHora).replace("T", " ").slice(0, 16)}
                </strong>
                <small>
                  Solicitada por {v.solicitante}
                  {v.nota ? ` · ${v.nota}` : ""}
                  {v.motivo ? ` · Motivo: ${v.motivo}` : ""}
                </small>
              </div>
              <span className={`sv-estado ${String(v.estado).toLowerCase()}`}>
                {v.estado}
              </span>
              <div className="sv-acc">
                {v.estado === "SOLICITADA" && !v.mia && (
                  <>
                    <button
                      type="button"
                      className="sv-btn oro"
                      onClick={() => responder(v, "CONFIRMADA")}
                    >
                      <Check size={14} /> {esProveedor ? "Aceptar" : "Confirmar"}
                    </button>
                    {esProveedor && (
                      <button
                        type="button"
                        className="sv-btn"
                        onClick={() =>
                          setReprog({ idVisita: v.idVisita, fecha: "", nota: "" })
                        }
                      >
                        <CalendarClock size={14} /> Proponer otra fecha
                      </button>
                    )}
                    <button
                      type="button"
                      className="sv-btn mal"
                      onClick={() => responder(v, "RECHAZADA")}
                    >
                      Rechazar
                    </button>
                  </>
                )}
                {v.estado === "SOLICITADA" && v.mia && (
                  <small>Esperando respuesta…</small>
                )}
                {v.estado === "CONFIRMADA" && (
                  <button
                    type="button"
                    className="sv-btn"
                    onClick={() => responder(v, "REALIZADA")}
                  >
                    Marcar realizada
                  </button>
                )}
                {["SOLICITADA", "CONFIRMADA"].includes(v.estado) && (
                  <button
                    type="button"
                    className="sv-btn"
                    onClick={() => responder(v, "CANCELADA")}
                  >
                    Cancelar
                  </button>
                )}
              </div>
              {reprog?.idVisita === v.idVisita && (
                <form className="sv-grid sv-reprog" onSubmit={proponer} noValidate>
                  <label>
                    Nueva fecha y hora
                    <input
                      type="datetime-local"
                      value={reprog.fecha}
                      onChange={(e) => setReprog({ ...reprog, fecha: e.target.value })}
                    />
                  </label>
                  <label>
                    Mensaje para el cliente (opcional)
                    <input
                      value={reprog.nota}
                      maxLength={300}
                      onChange={(e) => setReprog({ ...reprog, nota: e.target.value })}
                    />
                  </label>
                  <div className="sv-acciones">
                    <button type="button" className="sv-btn" onClick={() => setReprog(null)}>
                      Cancelar
                    </button>
                    <button type="submit" className="sv-btn oro">
                      Enviar propuesta
                    </button>
                  </div>
                </form>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function Material({ idServicio, esProveedor }) {
  const { confirmar, notificar } = useNotificaciones();
  const [lista, setLista] = useState([]);
  const [descripcion, setDescripcion] = useState("");
  const [subiendo, setSubiendo] = useState(false);
  const [aviso, setAviso] = useState(null);
  const cargar = useCallback(
    () =>
      reservasPrivadasApi
        .media(idServicio)
        .then(setLista)
        .catch((e) => setAviso({ tipo: "error", texto: e.message })),
    [idServicio],
  );

  useEffect(() => {
    cargar();
  }, [cargar]);

  const subir = async (e) => {
    const archivos = Array.from(e.target.files || []);
    e.target.value = "";
    if (archivos.length === 0) return;
    setSubiendo(true);
    setAviso(null);
    try {
      for (const f of archivos) {
        const esVideo = f.type.startsWith("video/");
        if (!esVideo && !["image/jpeg", "image/png", "image/webp"].includes(f.type)) {
          throw new Error("Solo fotos JPG, PNG, WEBP o videos MP4, WEBM.");
        }
        if (f.size > (esVideo ? 40 : 5) * 1024 * 1024) {
          throw new Error(esVideo ? "Cada video puede pesar hasta 40 MB." : "Cada foto puede pesar hasta 5 MB.");
        }
        const r = await serviciosApi.subirMedia(f);
        await reservasPrivadasApi.agregarMedia(idServicio, {
          tipo: r.tipo,
          url: r.url,
          descripcion: descripcion.trim() || null,
        });
      }
      setDescripcion("");
      notificar("Archivo agregado correctamente.", "success");
      cargar();
    } catch (err) {
      setAviso({ tipo: "error", texto: err.message });
      cargar();
    } finally {
      setSubiendo(false);
    }
  };
  const quitar = async (m) => {
    if (!(await confirmar({
      titulo: "Eliminar archivo",
      mensaje: "¿Deseas eliminar este archivo del material del servicio?",
      confirmarTexto: "Eliminar",
      tipo: "warning",
    }))) return;
    try {
      await reservasPrivadasApi.eliminarMedia(m.idMedia);
      await cargar();
      notificar("Archivo eliminado correctamente.", "success");
    } catch (err) {
      setAviso({ tipo: "error", texto: err.message });
    }
  };

  return (
    <div>
      <Aviso aviso={aviso} />
      {esProveedor && (
        <div className="sv-subida">
          <label>
            Descripción (opcional)
            <input
              value={descripcion}
              maxLength={200}
              placeholder="Ej: Vista del salón principal"
              onChange={(e) => setDescripcion(e.target.value)}
            />
          </label>
          <label className="sv-btn oro sv-subir">
            <Upload size={16} />{" "}
            {subiendo ? "Subiendo..." : "Subir fotos o videos"}
            <input
              type="file"
              multiple
              hidden
              disabled={subiendo}
              accept="image/jpeg,image/png,image/webp,video/mp4,video/webm"
              onChange={subir}
            />
          </label>
          <small>Fotos JPG, PNG o WEBP hasta 5 MB. Videos MP4 o WEBM hasta 40 MB.</small>
        </div>
      )}
      {lista.length === 0 ? (
        <p className="sv-vacio">No hay fotos ni videos adicionales.</p>
      ) : (
        <div className="rp-galeria">
          {lista.map((m) => (
            <article className="rp-miniatura" key={m.idMedia}>
              {m.tipo === "VIDEO" ? (
                <video
                  className="rp-foto"
                  src={urlImagen(m.url)}
                  controls
                  preload="metadata"
                />
              ) : (
                <img
                  className="rp-foto"
                  src={urlImagen(m.url)}
                  alt={m.descripcion || "Foto del servicio"}
                  loading="lazy"
                />
              )}
              <div className="rp-miniatura-pie">
                <small>
                  {m.descripcion || (m.tipo === "VIDEO" ? "Video" : "Foto")}
                </small>
                <a
                  className="rp-descargar"
                  href={urlImagen(m.url)}
                  target="_blank"
                  rel="noreferrer"
                  download
                  aria-label="Descargar"
                >
                  <Download size={14} />
                </a>
                {esProveedor && (
                  <button
                    type="button"
                    className="sv-btn mal"
                    onClick={() => quitar(m)}
                  >
                    <Trash2 size={14} /> Eliminar
                  </button>
                )}
              </div>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
