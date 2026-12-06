import { useCallback, useEffect, useMemo, useState } from "react";
import {
  Search,
  Users,
  UserPlus,
  RefreshCw,
  Plus,
  X,
  Save,
  Pencil,
  Trash2,
  Phone,
  CalendarDays,
  CheckCircle2,
  AlertTriangle,
  Armchair,
  Clock,
  XCircle,
  Download,
  Info,
} from "lucide-react";

import { apiFetch } from "../services/api";
import { useNotificaciones } from "../context/NotificacionesContext";
import "../styles/Invitados.css";

import { API_ORIGIN } from "../config";
import Selector from "../components/Selector";
import { filtrarDigitos, telefonoColombiaValido, MENSAJE_TELEFONO } from "../utils/validaciones";
const API_INVITADOS = `${API_ORIGIN}/api/invitados`;

const FORMULARIO_INICIAL = {
  nombre: "",
  correo: "",
  telefono: "",
  restriccionDietetica: "",
  idMesa: "",
  estadoRsvp: "Pendiente",
};

const normalizarLista = (respuesta) => {
  if (Array.isArray(respuesta)) return respuesta;
  if (Array.isArray(respuesta?.data)) return respuesta.data;
  if (Array.isArray(respuesta?.content)) return respuesta.content;
  return [];
};

const leerRespuesta = async (response) => {
  const texto = await response.text();
  let datos = {};

  if (texto) {
    try {
      datos = JSON.parse(texto);
    } catch {
      datos = { mensaje: texto };
    }
  }

  if (!response.ok) {
    throw new Error(
      datos.mensaje || datos.error || `Error HTTP ${response.status}`,
    );
  }

  return datos;
};

const obtenerIdInvitado = (invitado) =>
  invitado?.id_invitado ?? invitado?.idInvitado;

const obtenerIdMesa = (mesa) => mesa?.id_mesa ?? mesa?.idMesa;

const Invitados = ({ rol }) => {
  const puedeGestionar = rol === "ADMINISTRADOR" || rol === "CLIENTE";
  const [eventos, setEventos] = useState([]);
  const [eventoSeleccionado, setEventoSeleccionado] = useState("");
  const [invitadosEvento, setInvitadosEvento] = useState([]);
  const [mesasEvento, setMesasEvento] = useState([]);

  const [formulario, setFormulario] = useState(FORMULARIO_INICIAL);
  const [mostrarFormulario, setMostrarFormulario] = useState(false);
  const [invitadoEditandoId, setInvitadoEditandoId] = useState(null);
  const [invitadoEliminar, setInvitadoEliminar] = useState(null);

  const [busqueda, setBusqueda] = useState("");
  const [cargandoEventos, setCargandoEventos] = useState(true);
  const [cargandoInvitados, setCargandoInvitados] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const { notificar } = useNotificaciones();

  const mostrarMensaje = useCallback((texto, esError = false) => {
    notificar(texto, esError ? "error" : "success");
  }, [notificar]);

  const consultarInvitadosEvento = useCallback(
    async (idEvento) => {
      await Promise.resolve();

      if (!idEvento) {
        setInvitadosEvento([]);
        setMesasEvento([]);
        return;
      }

      setCargandoInvitados(true);

      try {
        const [respuestaInvitados, respuestaMesas] = await Promise.all([
          apiFetch(`${API_INVITADOS}/eventos/${idEvento}/invitados`),
          apiFetch(`${API_INVITADOS}/eventos/${idEvento}/mesas`),
        ]);

        const [datosInvitados, datosMesas] = await Promise.all([
          leerRespuesta(respuestaInvitados),
          leerRespuesta(respuestaMesas),
        ]);

        setInvitadosEvento(normalizarLista(datosInvitados));
        setMesasEvento(normalizarLista(datosMesas));
      } catch (e) {
        setInvitadosEvento([]);
        setMesasEvento([]);
        mostrarMensaje(
          e.message || "No fue posible consultar los invitados del evento.",
          true,
        );
      } finally {
        setCargandoInvitados(false);
      }
    },
    [mostrarMensaje],
  );

  useEffect(() => {
    let activo = true;

    const cargarEventosIniciales = async () => {
      try {
        const response = await apiFetch(`${API_INVITADOS}/eventos`);
        const datos = await leerRespuesta(response);

        if (activo) {
          setEventos(normalizarLista(datos));
        }
      } catch (e) {
        if (activo) {
          mostrarMensaje(
            e.message || "No fue posible cargar los eventos.",
            true,
          );
        }
      } finally {
        if (activo) {
          setCargandoEventos(false);
        }
      }
    };

    cargarEventosIniciales();

    return () => {
      activo = false;
    };
  }, [mostrarMensaje]);

  useEffect(() => {
    if (!eventoSeleccionado) return undefined;

    let activo = true;

    const cargarInvitadosIniciales = async () => {
      try {
        const [respuestaInvitados, respuestaMesas] = await Promise.all([
          apiFetch(`${API_INVITADOS}/eventos/${eventoSeleccionado}/invitados`),
          apiFetch(`${API_INVITADOS}/eventos/${eventoSeleccionado}/mesas`),
        ]);

        const [datosInvitados, datosMesas] = await Promise.all([
          leerRespuesta(respuestaInvitados),
          leerRespuesta(respuestaMesas),
        ]);

        if (activo) {
          setInvitadosEvento(normalizarLista(datosInvitados));
          setMesasEvento(normalizarLista(datosMesas));
        }
      } catch (e) {
        if (activo) {
          setInvitadosEvento([]);
          setMesasEvento([]);
          mostrarMensaje(
            e.message || "No fue posible consultar los invitados del evento.",
            true,
          );
        }
      } finally {
        if (activo) {
          setCargandoInvitados(false);
        }
      }
    };

    cargarInvitadosIniciales();

    return () => {
      activo = false;
    };
  }, [eventoSeleccionado, mostrarMensaje]);


  const cambiarEventoSeleccionado = (e) => {
    setEventoSeleccionado(e.target.value);
    setInvitadosEvento([]);
    setMesasEvento([]);
    setCargandoInvitados(false);
    setBusqueda("");
    setMostrarFormulario(false);
    setInvitadoEditandoId(null);
    setFormulario(FORMULARIO_INICIAL);
    setInvitadoEliminar(null);
  };

  const limpiarFormulario = () => {
    setFormulario(FORMULARIO_INICIAL);
    setInvitadoEditandoId(null);
  };

  const abrirFormulario = () => {
    if (!eventoSeleccionado) {
      mostrarMensaje("Primero debes seleccionar un evento.", true);
      return;
    }

    limpiarFormulario();
    setMostrarFormulario(true);
  };

  const abrirEdicion = (invitado) => {
    setInvitadoEditandoId(obtenerIdInvitado(invitado));

    setFormulario({
      nombre: invitado.nombre || "",
      correo: invitado.correo || "",
      telefono: invitado.telefono || "",
      restriccionDietetica:
        invitado.restriccion_dietetica ?? invitado.restriccionDietetica ?? "",
      idMesa: invitado.id_mesa ?? invitado.idMesa ?? "",
      estadoRsvp: invitado.estado_rsvp ?? invitado.estadoRsvp ?? "Pendiente",
    });

    setMostrarFormulario(true);
  };

  const cerrarFormulario = () => {
    setMostrarFormulario(false);
    limpiarFormulario();
  };

  const manejarCambio = (e) => {
    const { name, value } = e.target;

    setFormulario((anterior) => ({
      ...anterior,
      [name]: value,
    }));
  };

  const guardarInvitado = async (e) => {
    e.preventDefault();

    if (!eventoSeleccionado) {
      mostrarMensaje("Selecciona un evento antes de continuar.", true);
      return;
    }

    if (!formulario.nombre.trim()) {
      mostrarMensaje("El nombre del invitado es obligatorio.", true);
      return;
    }

    if (formulario.nombre.trim().length > 100) {
      mostrarMensaje("El nombre no puede superar los 100 caracteres.", true);
      return;
    }

    if (!telefonoColombiaValido(formulario.telefono)) {
      mostrarMensaje(MENSAJE_TELEFONO, true);
      return;
    }

    if (formulario.restriccionDietetica.length > 100) {
      mostrarMensaje(
        "La restricción dietética no puede superar los 100 caracteres.",
        true,
      );
      return;
    }

    const datos = {
      nombre: formulario.nombre.trim(),
      telefono: formulario.telefono.trim(),
      restriccionDietetica: formulario.restriccionDietetica.trim(),
    };

    const editando = invitadoEditandoId !== null;

    if (!editando) {
      datos.idMesa = formulario.idMesa ? Number(formulario.idMesa) : null;
      datos.estadoRsvp = formulario.estadoRsvp || "Pendiente";
    }

    const url = editando
      ? `${API_INVITADOS}/eventos/${eventoSeleccionado}/invitados/${invitadoEditandoId}`
      : `${API_INVITADOS}/eventos/${eventoSeleccionado}/invitados`;

    setGuardando(true);

    try {
      const response = await apiFetch(url, {
        method: editando ? "PUT" : "POST",
        headers: {
          "Content-Type": "application/json",
        },
        body: JSON.stringify(datos),
      });

      await leerRespuesta(response);

      mostrarMensaje(
        editando
          ? "Invitado actualizado correctamente."
          : "Invitado registrado correctamente.",
      );

      cerrarFormulario();
      await consultarInvitadosEvento(eventoSeleccionado);
    } catch (e) {
      mostrarMensaje(e.message || "No fue posible guardar el invitado.", true);
    } finally {
      setGuardando(false);
    }
  };

  const actualizarRsvp = async (invitado, estadoRsvp) => {
    const idInvitado = obtenerIdInvitado(invitado);

    try {
      const response = await apiFetch(
        `${API_INVITADOS}/eventos/${eventoSeleccionado}/invitados/${idInvitado}/rsvp`,
        {
          method: "PATCH",
          headers: {
            "Content-Type": "application/json",
          },
          body: JSON.stringify({ estadoRsvp }),
        },
      );

      await leerRespuesta(response);
      mostrarMensaje("Estado de confirmación actualizado.");
      await consultarInvitadosEvento(eventoSeleccionado);
    } catch (e) {
      mostrarMensaje(
        e.message || "No fue posible actualizar la confirmación.",
        true,
      );
    }
  };

  const actualizarMesa = async (invitado, idMesa) => {
    const idInvitado = obtenerIdInvitado(invitado);

    try {
      const response = await apiFetch(
        `${API_INVITADOS}/eventos/${eventoSeleccionado}/invitados/${idInvitado}/mesa`,
        {
          method: "PATCH",
          headers: {
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            idMesa: idMesa ? Number(idMesa) : null,
          }),
        },
      );

      await leerRespuesta(response);
      mostrarMensaje("Asignación de mesa actualizada.");
      await consultarInvitadosEvento(eventoSeleccionado);
    } catch (e) {
      mostrarMensaje(e.message || "No fue posible actualizar la mesa.", true);
    }
  };

  const eliminarInvitado = async () => {
    if (!eventoSeleccionado || !invitadoEliminar) return;

    const idInvitado = obtenerIdInvitado(invitadoEliminar);

    try {
      const response = await apiFetch(
        `${API_INVITADOS}/eventos/${eventoSeleccionado}/invitados/${idInvitado}`,
        {
          method: "DELETE",
        },
      );

      await leerRespuesta(response);

      setInvitadoEliminar(null);
      mostrarMensaje(
        "Invitado eliminado correctamente del registro del evento.",
      );
      await consultarInvitadosEvento(eventoSeleccionado);
    } catch (e) {
      mostrarMensaje(e.message || "No fue posible eliminar el invitado.", true);
    }
  };

  const invitadosFiltrados = useMemo(() => {
    const termino = busqueda.trim().toLowerCase();

    if (!termino) return invitadosEvento;

    return invitadosEvento.filter((invitado) => {
      const nombre = (invitado.nombre || "").toLowerCase();
      const telefono = String(invitado.telefono || "").toLowerCase();

      return (
        nombre.includes(termino) ||
        telefono.includes(termino)
      );
    });
  }, [invitadosEvento, busqueda]);

  const totalConfirmados = invitadosEvento.filter(
    (i) => (i.estado_rsvp ?? i.estadoRsvp) === "Confirmado",
  ).length;

  const totalPendientes = invitadosEvento.filter(
    (i) => (i.estado_rsvp ?? i.estadoRsvp ?? "Pendiente") === "Pendiente",
  ).length;

  const totalRechazados = invitadosEvento.filter(
    (i) => (i.estado_rsvp ?? i.estadoRsvp) === "Rechazado",
  ).length;

  const eventoActual = eventos.find(
    (evento) =>
      String(evento.id_evento ?? evento.idEvento) ===
      String(eventoSeleccionado),
  );

  const obtenerNombreMesa = (invitado) => {
    const numero = invitado.numero_mesa ?? invitado.numeroMesa;

    if (numero !== null && numero !== undefined) {
      return `Mesa ${numero}`;
    }

    return "Sin asignar";
  };

  const etiquetaMesa = (mesa) => {
    const numero = mesa.numero ?? mesa.numero_mesa ?? mesa.numeroMesa ?? obtenerIdMesa(mesa);
    const ocupados = Number(mesa.ocupados ?? 0);
    const capacidad = Number(mesa.capacidad ?? 0);
    return `Mesa ${numero} · ${ocupados}/${capacidad} ocupados${ocupados >= capacidad ? " (llena)" : ""}`;
  };

  const [panelMesas, setPanelMesas] = useState(false);
  const [nuevasMesas, setNuevasMesas] = useState({ cantidad: "10", capacidad: "10" });

  const [capacidadesEditadas, setCapacidadesEditadas] = useState({});
  const [capacidadTodas, setCapacidadTodas] = useState("");

  const llamarMesas = async (ruta, opciones, mensaje) => {
    try {
      const respuesta = await apiFetch(`${API_INVITADOS}/eventos/${eventoSeleccionado}/mesas${ruta}`, opciones);
      const datos = await leerRespuesta(respuesta);
      setMesasEvento(normalizarLista(datos));
      setCapacidadesEditadas({});
      if (mensaje) notificar(mensaje, "success");
    } catch (e) {
      notificar(e.message || "No fue posible actualizar las mesas.", "error");
    }
  };

  const guardarCapacidad = (mesa) =>
    llamarMesas(`/${obtenerIdMesa(mesa)}`, {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ capacidad: Number(capacidadesEditadas[obtenerIdMesa(mesa)]) }),
    }, "Capacidad actualizada.");

  const aplicarATodas = () =>
    llamarMesas("/0", {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ capacidad: Number(capacidadTodas) }),
    }, "Capacidad aplicada a todas las mesas.");

  const quitarMesa = (mesa) =>
    llamarMesas(`/${obtenerIdMesa(mesa)}`, { method: "DELETE" }, "Mesa eliminada.");

  const agregarMesas = async (evento) => {
    evento.preventDefault();
    try {
      const respuesta = await apiFetch(`${API_INVITADOS}/eventos/${eventoSeleccionado}/mesas`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          cantidad: Number(nuevasMesas.cantidad),
          capacidad: Number(nuevasMesas.capacidad),
        }),
      });
      const datos = await leerRespuesta(respuesta);
      setMesasEvento(normalizarLista(datos));
      setPanelMesas(false);
      notificar(`Se agregaron ${nuevasMesas.cantidad} mesa(s) correctamente.`, "success");
    } catch (e) {
      notificar(e.message || "No fue posible agregar las mesas.", "error");
    }
  };

  const porcentaje = (n) =>
    eventoSeleccionado && invitadosEvento.length > 0
      ? Math.round((n * 100) / invitadosEvento.length)
      : 0;

  const descargarReporte = () => {
    const comillas = (valor) => `"${String(valor ?? "").replace(/"/g, '""')}"`;
    const filas = invitadosEvento.map((i) => [
      i.nombre,
      i.telefono || "",
      i.estado_rsvp ?? i.estadoRsvp ?? "Pendiente",
      obtenerNombreMesa(i),
    ]);
    const csv = [
      "Nombre,Teléfono,Estado,Mesa",
      ...filas.map((f) => f.map(comillas).join(",")),
    ].join("\n");
    const blob = new Blob(["\ufeff" + csv], { type: "text/csv;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const enlace = document.createElement("a");
    enlace.href = url;
    enlace.download = `invitados-${eventoActual?.nombre || "evento"}.csv`;
    enlace.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="invitados-container">
      <header className="invitados-banner cl-banner-pagina">
        <span className="cl-banner-icono"><UserPlus size={34} strokeWidth={1.6} /></span>
        <div>
          <h2>Mis invitados</h2>
          <p>Gestiona los invitados de tus eventos</p>
        </div>
      </header>

      <div className="invitados-resumen">
        <div className="invitado-resumen-card">
          <div className="invitado-resumen-icon">
            <Users size={24} />
          </div>
          <div>
            <h3>Total invitados</h3>
            <strong>{eventoSeleccionado ? invitadosEvento.length : 0}</strong>
          </div>
        </div>

        <div className="invitado-resumen-card confirmado">
          <div className="invitado-resumen-icon">
            <CheckCircle2 size={24} />
          </div>
          <div>
            <h3>Confirmados</h3>
            <strong>{eventoSeleccionado ? totalConfirmados : 0}</strong>
          </div>
          <span className="invitado-pct verde">{porcentaje(totalConfirmados)}%</span>
        </div>

        <div className="invitado-resumen-card pendiente">
          <div className="invitado-resumen-icon">
            <Clock size={24} />
          </div>
          <div>
            <h3>Pendientes</h3>
            <strong>{eventoSeleccionado ? totalPendientes : 0}</strong>
          </div>
          <span className="invitado-pct amarillo">{porcentaje(totalPendientes)}%</span>
        </div>

        <div className="invitado-resumen-card">
          <div className="invitado-resumen-icon">
            <XCircle size={24} />
          </div>
          <div>
            <h3>Rechazados</h3>
            <strong>{eventoSeleccionado ? totalRechazados : 0}</strong>
          </div>
          <span className="invitado-pct rojo">{porcentaje(totalRechazados)}%</span>
        </div>
      </div>

      <section className="invitados-panel">
        <div className="invitados-panel-header">
          <div>
            <h2>
              <Users size={23} />
              Administración de invitados
            </h2>
            <p>Los invitados se administran dentro de un evento específico.</p>
          </div>

          <div className="invitados-acciones-header">
            <button
              type="button"
              className="invitados-btn-secundario"
              onClick={() => consultarInvitadosEvento(eventoSeleccionado)}
              disabled={!eventoSeleccionado || cargandoInvitados}
            >
              <RefreshCw size={17} />
              Actualizar
            </button>

            {puedeGestionar && (
              <button
                type="button"
                className="invitados-btn-secundario"
                onClick={() => setPanelMesas((v) => !v)}
                disabled={!eventoSeleccionado}
              >
                <Armchair size={17} />
                Administrar mesas
              </button>
            )}

            {puedeGestionar && (
              <button
                type="button"
                className="invitados-btn-principal"
                onClick={abrirFormulario}
                disabled={!eventoSeleccionado}
              >
                <Plus size={18} />
                Nuevo invitado
              </button>
            )}
          </div>
        </div>

        {panelMesas && eventoSeleccionado && (
          <form className="invitados-mesas-form" onSubmit={agregarMesas}>
            <div className="invitados-campo">
              <label htmlFor="cantidadMesas">¿Cuántas mesas quieres agregar?</label>
              <input id="cantidadMesas" type="number" min="1" max="500" required
                value={nuevasMesas.cantidad}
                onChange={(e) => setNuevasMesas({ ...nuevasMesas, cantidad: e.target.value })} />
            </div>
            <div className="invitados-campo">
              <label htmlFor="capacidadMesas">Personas por mesa</label>
              <input id="capacidadMesas" type="number" min="1" max="50" required
                value={nuevasMesas.capacidad}
                onChange={(e) => setNuevasMesas({ ...nuevasMesas, capacidad: e.target.value })} />
            </div>
            <p>Ahora tienes {mesasEvento.length} mesa(s). Con lo que agregues tendrás {mesasEvento.length + (Number(nuevasMesas.cantidad) || 0)}.</p>
            <div className="invitados-mesas-acciones">
              <button type="submit" className="invitados-btn-principal"><Armchair size={17} /> Agregar mesas</button>
            </div>

            <div className="invitados-mesas-lista">
              <div className="invitados-mesas-todas">
                <strong>Cambiar la capacidad de todas las mesas</strong>
                <input type="number" min="1" max="50" placeholder="Personas" value={capacidadTodas}
                  onChange={(e) => setCapacidadTodas(e.target.value)} />
                <button type="button" className="invitados-btn-secundario" disabled={!capacidadTodas} onClick={aplicarATodas}>Aplicar a todas</button>
              </div>
              {mesasEvento.map((mesa) => {
                const idM = obtenerIdMesa(mesa);
                const valor = capacidadesEditadas[idM] ?? String(mesa.capacidad ?? "");
                const cambiada = String(valor) !== String(mesa.capacidad);
                return (
                  <div className="invitados-mesa-fila" key={idM}>
                    <span>Mesa {mesa.numero ?? idM}</span>
                    <small>{Number(mesa.ocupados ?? 0)} ocupados</small>
                    <label>
                      Capacidad
                      <input type="number" min="1" max="50" value={valor}
                        onChange={(e) => setCapacidadesEditadas({ ...capacidadesEditadas, [idM]: e.target.value })} />
                    </label>
                    <button type="button" className="invitados-btn-secundario" disabled={!cambiada || !valor} onClick={() => guardarCapacidad(mesa)}>Guardar</button>
                    <button type="button" className="invitado-eliminar-button" title="Eliminar mesa" onClick={() => quitarMesa(mesa)}><Trash2 size={16} /></button>
                  </div>
                );
              })}
            </div>
            <div className="invitados-mesas-acciones">
              <button type="button" className="invitados-btn-secundario" onClick={() => setPanelMesas(false)}>Cerrar</button>
            </div>
          </form>
        )}

        <div className="invitados-asociacion-controles">
          <div className="invitados-campo">
            <label htmlFor="eventoSeleccionado">
              <CalendarDays size={16} />
              Seleccionar evento
            </label>

            <Selector
              id="eventoSeleccionado"
              value={eventoSeleccionado}
              onChange={cambiarEventoSeleccionado}
              disabled={cargandoEventos}
            >
              <option value="">
                {cargandoEventos
                  ? "Cargando eventos..."
                  : "Selecciona un evento"}
              </option>

              {eventos.map((evento) => {
                const id = evento.id_evento ?? evento.idEvento;

                return (
                  <option key={id} value={id}>
                    {evento.nombre}
                  </option>
                );
              })}
            </Selector>
          </div>

          {eventoActual && (
            <div className="invitados-estadisticas-evento">
              <strong>{eventoActual.nombre}</strong>
              <span>
                {eventoActual.fecha
                  ? `Fecha: ${String(eventoActual.fecha).slice(0, 10)}`
                  : "Evento seleccionado"}
              </span>
            </div>
          )}
        </div>

        {!eventoSeleccionado && !cargandoEventos && (
          <div className="invitados-vacio">
            <div className="invitados-vacio-icon">
              <CalendarDays size={38} />
            </div>
            <h3>Selecciona un evento</h3>
            <p>
              Para registrar, consultar, editar o eliminar invitados, primero
              debes seleccionar uno de tus eventos autorizados.
            </p>
          </div>
        )}

        {mostrarFormulario && eventoSeleccionado && (
          <div className="invitados-formulario">
            <div className="invitados-panel-header">
              <h3>
                {invitadoEditandoId !== null
                  ? "Editar invitado"
                  : "Registrar nuevo invitado"}
              </h3>

              <button
                type="button"
                className="invitados-cerrar-formulario"
                onClick={cerrarFormulario}
                aria-label="Cerrar formulario"
              >
                <X size={20} />
              </button>
            </div>

            <form onSubmit={guardarInvitado}>
              <div className="invitados-form-grid">
                <div className="invitados-campo">
                  <label htmlFor="nombre">Nombre completo *</label>
                  <input
                    id="nombre"
                    name="nombre"
                    value={formulario.nombre}
                    onChange={manejarCambio}
                    maxLength={100}
                    required
                    placeholder="Nombre del invitado"
                  />
                </div>

                <div className="invitados-campo">
                  <label htmlFor="telefono">
                    <Phone size={15} /> Teléfono *
                  </label>
                  <input
                    id="telefono"
                    name="telefono"
                    value={formulario.telefono}
                    onChange={(e) =>
                      setFormulario((f) => ({ ...f, telefono: filtrarDigitos(e.target.value, 10) }))
                    }
                    inputMode="numeric"
                    maxLength={10}
                    required
                    placeholder="Celular de 10 dígitos"
                  />
                </div>

                <div className="invitados-campo">
                  <label htmlFor="restriccionDietetica">
                    Restricción dietética
                  </label>
                  <input
                    id="restriccionDietetica"
                    name="restriccionDietetica"
                    value={formulario.restriccionDietetica}
                    onChange={manejarCambio}
                    maxLength={100}
                    placeholder="Ej. vegetariano, alergias..."
                  />
                </div>

                {invitadoEditandoId === null && (
                  <>
                    <div className="invitados-campo">
                      <label htmlFor="idMesa">
                        <Armchair size={15} /> Mesa
                      </label>
                      <Selector
                        id="idMesa"
                        name="idMesa"
                        value={formulario.idMesa}
                        onChange={manejarCambio}
                      >
                        <option value="">Sin asignar</option>
                        {mesasEvento.map((mesa) => {
                          const id = obtenerIdMesa(mesa);
                          const llena = Number(mesa.ocupados ?? 0) >= Number(mesa.capacidad ?? 0);

                          return (
                            <option key={id} value={id} disabled={llena}>
                              {etiquetaMesa(mesa)}
                            </option>
                          );
                        })}
                      </Selector>
                    </div>

                    <div className="invitados-campo">
                      <label htmlFor="estadoRsvp">Confirmación</label>
                      <Selector
                        id="estadoRsvp"
                        name="estadoRsvp"
                        value={formulario.estadoRsvp}
                        onChange={manejarCambio}
                      >
                        <option value="Pendiente">Pendiente</option>
                        <option value="Confirmado">Confirmado</option>
                        <option value="Rechazado">Rechazado</option>
                      </Selector>
                    </div>
                  </>
                )}
              </div>

              <div className="invitados-form-acciones">
                <button
                  type="button"
                  className="invitados-btn-cancelar"
                  onClick={cerrarFormulario}
                  disabled={guardando}
                >
                  Cancelar
                </button>

                <button
                  type="submit"
                  className="invitados-btn-guardar"
                  disabled={guardando}
                >
                  <Save size={17} />
                  {guardando
                    ? "Guardando..."
                    : invitadoEditandoId !== null
                      ? "Guardar cambios"
                      : "Registrar invitado"}
                </button>
              </div>
            </form>
          </div>
        )}

        {eventoSeleccionado && (
          <>
            <div className="invitados-controles">
              <div className="invitados-busqueda">
                <Search size={18} />
                <input
                  type="text"
                  placeholder="Buscar por nombre o teléfono..."
                  value={busqueda}
                  onChange={(e) => setBusqueda(e.target.value)}
                />
              </div>
            </div>

            {cargandoInvitados ? (
              <div className="invitados-mensaje">
                <RefreshCw className="invitados-spinner" size={24} />
                <p>Cargando invitados del evento...</p>
              </div>
            ) : invitadosFiltrados.length === 0 ? (
              <div className="invitados-vacio">
                <div className="invitados-vacio-icon">
                  <UserPlus size={38} />
                </div>
                <h3>
                  {busqueda
                    ? "No se encontraron resultados"
                    : "Este evento todavía no tiene invitados"}
                </h3>
                <p>
                  {busqueda
                    ? "Prueba con otro nombre o teléfono."
                    : "Puedes registrar el primer invitado con el botón Nuevo invitado."}
                </p>
              </div>
            ) : (
              <div className="invitados-tabla-contenedor">
                <table className="invitados-tabla">
                  <thead>
                    <tr>
                      <th>Invitado</th>
                      <th>Contacto</th>
                      <th>Confirmación</th>
                      <th>Mesa</th>
                      <th>Acciones</th>
                    </tr>
                  </thead>

                  <tbody>
                    {invitadosFiltrados.map((invitado) => {
                      const id = obtenerIdInvitado(invitado);
                      const estado =
                        invitado.estado_rsvp ??
                        invitado.estadoRsvp ??
                        "Pendiente";

                      return (
                        <tr key={id}>
                          <td>
                            <div className="invitados-tabla-persona">
                              <div className="invitados-tabla-avatar">
                                {(invitado.nombre || "?")
                                  .charAt(0)
                                  .toUpperCase()}
                              </div>
                              <strong>{invitado.nombre}</strong>
                            </div>
                          </td>

                          <td>
                            <div className="invitado-dato">
                              {invitado.telefono && (
                                <span>
                                  <Phone size={14} />
                                  {invitado.telefono}
                                </span>
                              )}
                            </div>
                          </td>

                          <td>
                            <Selector
                              className={`invitados-rsvp-select rsvp-${String(estado).toLowerCase()}`}
                              value={estado}
                              onChange={(e) =>
                                actualizarRsvp(invitado, e.target.value)
                              }
                            >
                              <option value="Pendiente">Pendiente</option>
                              <option value="Confirmado">Confirmado</option>
                              <option value="Rechazado">Rechazado</option>
                            </Selector>
                          </td>

                          <td>
                            <Selector
                              className="invitados-mesa-control"
                              value={invitado.id_mesa ?? invitado.idMesa ?? ""}
                              onChange={(e) =>
                                actualizarMesa(invitado, e.target.value)
                              }
                            >
                              <option value="">Sin asignar</option>
                              {mesasEvento.map((mesa) => {
                          const idMesa = obtenerIdMesa(mesa);
                          const llena = Number(mesa.ocupados ?? 0) >= Number(mesa.capacidad ?? 0);

                          return (
                            <option key={idMesa} value={idMesa} disabled={llena}>
                              {etiquetaMesa(mesa)}
                            </option>
                          );
                        })}
                            </Selector>
                          </td>

                          <td>
                            {puedeGestionar && (
                              <div className="invitado-acciones">
                                <button
                                  type="button"
                                  className="invitado-editar-button"
                                  onClick={() => abrirEdicion(invitado)}
                                  title="Editar invitado"
                                >
                                  <Pencil size={17} />
                                </button>

                                <button
                                  type="button"
                                  className="invitado-eliminar-button"
                                  onClick={() => setInvitadoEliminar(invitado)}
                                  title="Eliminar invitado"
                                >
                                  <Trash2 size={17} />
                                </button>
                              </div>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </>
        )}
      </section>

      {eventoSeleccionado && (
        <div className="invitados-info-barra">
          <Info size={20} />
          <span>Puedes descargar el listado de invitados en un archivo que se abre con Excel.</span>
          <button type="button" onClick={descargarReporte} disabled={invitadosEvento.length === 0}>
            <Download size={16} /> Descargar reporte
          </button>
        </div>
      )}

      {invitadoEliminar && (
        <div className="invitados-modal-overlay">
          <div className="invitados-modal">
            <div className="invitados-modal-icono">
              <AlertTriangle size={30} />
            </div>

            <h3>Eliminar invitado</h3>

            <p>
              ¿Estás seguro de eliminar a{" "}
              <strong>{invitadoEliminar.nombre}</strong>? Esta acción eliminará
              su registro y no se puede deshacer.
            </p>

            <div className="invitados-modal-detalle">
              <span>Evento:</span>
              <strong>{eventoActual?.nombre || "Evento seleccionado"}</strong>
            </div>

            <div className="invitados-modal-acciones">
              <button
                type="button"
                className="invitados-btn-cancelar"
                onClick={() => setInvitadoEliminar(null)}
              >
                Cancelar
              </button>

              <button
                type="button"
                className="invitados-btn-guardar"
                onClick={eliminarInvitado}
              >
                <Trash2 size={16} />
                Eliminar
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export default Invitados;
