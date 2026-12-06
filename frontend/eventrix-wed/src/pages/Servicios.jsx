import { useEffect, useState } from "react";
import { useNotificaciones } from "../context/NotificacionesContext";
import {
  Layers,
  Plus,
  Pencil,
  Trash2,
  Check,
  Lock,
  Store,
  PackageOpen,
  MapPin,
  Users,
  Boxes,
  Package,
  CalendarDays,
} from "lucide-react";
import { serviciosApi } from "../services/api";
import { Estado, Aviso, Foto } from "./servicios/comunes";
import { moneda, COBROS, urlImagen } from "./servicios/utilidades";
import {
  filtrarDecimal,
  validarMonto,
  validarTexto,
  validarDireccion,
} from "../utils/validaciones";
import "../styles/Servicios.css";
import Selector from "../components/Selector";
import CombosProveedor from "./CombosProveedor";
import CalendarioFechas from "../components/CalendarioFechas";

const servicioVacio = {
  idTipo: "",
  nombre: "",
  descripcion: "",
  incluye: "",
  precio: "",
  tipoCobro: "EVENTO",
  imagenUrl: "",
  capacidad: "",
  ubicacion: "",
  anticipoTipo: "PORCENTAJE",
  anticipoValor: "50",
  disponible: true,
  activo: true,
  fechas: [],
};

/* =====================================================================
   PROVEEDOR: categorías y servicios (los lugares y espacios también son servicios)
   ===================================================================== */
function VistaProveedor({ categorias, esAdmin }) {
  const { confirmar, notificar } = useNotificaciones();
  const [mias, setMias] = useState([]);
  const [servicios, setServicios] = useState([]);
  const [form, setForm] = useState(servicioVacio);
  const [erroresForm, setErroresForm] = useState({});
  const [editando, setEditando] = useState(null);
  const [bloqueadas, setBloqueadas] = useState([]);
  const [abierto, setAbierto] = useState(false);
  const [aviso, setAviso] = useState(null);
  const [subiendo, setSubiendo] = useState(false);

  const cargar = async () => {
    try {
      setServicios((await serviciosApi.mios()) || []);
      if (!esAdmin) setMias(await serviciosApi.misCategorias());
    } catch (e) {
      setAviso({ tipo: "error", texto: e.message });
    }
  };
  useEffect(() => {
    let activo = true;

    const cargarInicial = async () => {
      try {
        const datosServicios = await serviciosApi.mios();

        if (!activo) return;

        setServicios(datosServicios || []);

        if (!esAdmin) {
          const categoriasProveedor = await serviciosApi.misCategorias();

          if (activo) {
            setMias(categoriasProveedor);
          }
        }
      } catch (e) {
        if (activo) {
          setAviso({ tipo: "error", texto: e.message });
        }
      }
    };

    cargarInicial();

    return () => {
      activo = false;
    };
  }, [esAdmin]);

  const alternarCategoria = (id) =>
    setMias((m) => (m.includes(id) ? m.filter((x) => x !== id) : [...m, id]));

  const guardarCategorias = async () => {
    try {
      await serviciosApi.guardarCategorias(mias);
      setAviso({ tipo: "ok", texto: "Tus categorías se guardaron." });
    } catch (e) {
      setAviso({ tipo: "error", texto: e.message });
    }
  };

  const cambiar = (e) => {
    const { name, value, type, checked } = e.target;
    setForm((f) => ({ ...f, [name]: type === "checkbox" ? checked : value }));
  };

  const subirImagen = async (e) => {
    const archivo = e.target.files?.[0];
    e.target.value = "";
    if (!archivo) return;
    if (!["image/jpeg", "image/png", "image/webp"].includes(archivo.type)) {
      setAviso({
        tipo: "error",
        texto: "Solo se aceptan imágenes JPG, PNG o WEBP.",
      });
      return;
    }
    if (archivo.size > 5 * 1024 * 1024) {
      setAviso({
        tipo: "error",
        texto: "La imagen no puede pesar más de 5 MB.",
      });
      return;
    }
    setSubiendo(true);
    setAviso(null);
    try {
      const r = await serviciosApi.subirImagen(archivo);
      setForm((f) => ({ ...f, imagenUrl: r.url }));
    } catch (err) {
      setAviso({ tipo: "error", texto: err.message });
    } finally {
      setSubiendo(false);
    }
  };

  const esLugar = categorias
    .find((c) => String(c.idTipo) === String(form.idTipo))
    ?.nombre?.startsWith("Lugares");

  const guardar = async (e) => {
    e.preventDefault();
    setAviso(null);
    const errores = {
      nombre: validarTexto(form.nombre, {
        etiqueta: "El nombre",
        min: 3,
        max: 120,
      }),
      precio: validarMonto(form.precio, { obligatorio: true }),
      ubicacion: esLugar ? validarDireccion(form.ubicacion) : "",
    };
    setErroresForm(errores);
    if (Object.values(errores).some(Boolean)) {
      notificar("No se guardó el servicio. Revisa los campos marcados en rojo.", "warning");
      return;
    }
    try {
      const datos = {
        ...form,
        idTipo: Number(form.idTipo),
        precio: Number(form.precio),
        anticipoTipo: "PORCENTAJE", // el anticipo es fijo en toda la plataforma (50 %)
        anticipoValor: 50,
        capacidad: esLugar && form.capacidad ? Number(form.capacidad) : null,
        ubicacion: esLugar ? form.ubicacion : "",
      };
      if (datos.fechas === null) delete datos.fechas;
      if (editando) await serviciosApi.actualizar(editando, datos);
      else await serviciosApi.crear(datos);
      setAviso({
        tipo: "ok",
        texto: editando ? "Servicio actualizado correctamente." : "Servicio creado correctamente.",
      });
      setForm(servicioVacio);
      setEditando(null);
      setAbierto(false);
      cargar();
    } catch (err) {
      setAviso({ tipo: "error", texto: `No se guardó el servicio. ${err.message}` });
    }
  };

  const editar = (s) => {
    setForm({
      idTipo: String(s.idTipo),
      nombre: s.nombre,
      descripcion: s.descripcion || "",
      incluye: s.incluye || "",
      precio: String(s.precio),
      tipoCobro: s.tipoCobro,
      imagenUrl: s.imagenUrl || "",
      capacidad: s.capacidad ? String(s.capacidad) : "",
      ubicacion: s.ubicacion || "",
      anticipoTipo: s.anticipoTipo || "PORCENTAJE",
      anticipoValor:
        s.anticipoValor != null ? String(Number(s.anticipoValor)) : "50",
      disponible: !!s.disponible,
      activo: !!s.activo,
      fechas: null, // se carga enseguida; si no carga, no se tocan las fechas guardadas
    });
    setBloqueadas([]);
    serviciosApi
      .disponibilidad(s.idServicio)
      .then((r) => {
        setBloqueadas(r.bloqueadas || []);
        setForm((f) => ({ ...f, fechas: r.habilitadas || [] }));
      })
      .catch(() => setAviso({ tipo: "error", texto: "No se pudieron cargar las fechas del servicio." }));
    setEditando(s.idServicio);
    setAbierto(true);
  };

  const desactivar = async (s) => {
    const aceptado = await confirmar({
      titulo: "Desactivar servicio",
      mensaje: `¿Deseas desactivar «${s.nombre}»? Dejará de estar visible para los clientes.`,
      confirmarTexto: "Desactivar",
      tipo: "warning",
    });
    if (!aceptado) return;

    try {
      await serviciosApi.desactivar(s.idServicio);
      cargar();
      notificar("Servicio desactivado correctamente.", "success");
    } catch (e) {
      setAviso({ tipo: "error", texto: e.message });
    }
  };

  const eliminar = async (s) => {
    const aceptado = await confirmar({
      titulo: "Eliminar servicio",
      mensaje: `¿Deseas eliminar «${s.nombre}» definitivamente? Esta acción no se puede deshacer.`,
      confirmarTexto: "Eliminar",
      tipo: "warning",
    });
    if (!aceptado) return;

    try {
      await serviciosApi.eliminar(s.idServicio);
      cargar();
      notificar("Servicio eliminado correctamente.", "success");
    } catch (e) {
      setAviso({ tipo: "error", texto: e.message });
    }
  };

  const categoriasPermitidas = categorias.filter((c) =>
    mias.includes(c.idTipo),
  );

  return (
    <section className="sv">
      <header className="sv-cab">
        <div>
          <h2>
            <Layers size={30} />{" "}
            {esAdmin ? "Servicios de proveedores" : "Mis servicios"}
          </h2>
          <p>
            {esAdmin
              ? "Consulta los servicios publicados."
              : "Administra los servicios que ofreces: salones, catering, música y más."}
          </p>
        </div>
        {!esAdmin && (
          <button
            type="button"
            className="sv-btn oro"
            disabled={mias.length === 0}
            onClick={() => {
              setForm(servicioVacio);
              setEditando(null);
              setAbierto(true);
            }}
          >
            <Plus size={18} /> Nuevo servicio
          </button>
        )}
      </header>

      <Aviso aviso={aviso} />

      {!esAdmin && (
        <div className="sv-caja">
          <h3>Mis categorías</h3>
          <p className="sv-ayuda">
            Elige una o varias categorías en las que ofreces servicios.
          </p>
          <div className="sv-chips">
            {categorias.map((c) => (
              <button
                type="button"
                key={c.idTipo}
                className={mias.includes(c.idTipo) ? "activo" : ""}
                onClick={() => alternarCategoria(c.idTipo)}
              >
                {mias.includes(c.idTipo) && <Check size={14} />} {c.nombre}
              </button>
            ))}
          </div>
          <div className="sv-acciones">
            <button
              type="button"
              className="sv-btn"
              onClick={guardarCategorias}
            >
              Guardar categorías
            </button>
          </div>
        </div>
      )}

      {abierto && !esAdmin && (
        <form className="sv-form" onSubmit={guardar}>
          <h3>{editando ? "Editar servicio" : "Nuevo servicio"}</h3>
          <div className="sv-grid">
            <label>
              Categoría *
              <Selector
                name="idTipo"
                value={form.idTipo}
                onChange={cambiar}
                required
              >
                <option value="">Selecciona</option>
                {categoriasPermitidas.map((c) => (
                  <option key={c.idTipo} value={c.idTipo}>
                    {c.nombre}
                  </option>
                ))}
              </Selector>
            </label>
            <label>
              Nombre del servicio *
              <input
                name="nombre"
                value={form.nombre}
                onChange={cambiar}
                maxLength={120}
                required
                placeholder="Ej: Salon de eventos (150 personas)"
              />
              {erroresForm.nombre && (
                <small className="sv-error-campo" role="alert">
                  {erroresForm.nombre}
                </small>
              )}
            </label>
            <label>
              Precio (COP) *
              <input
                name="precio"
                inputMode="decimal"
                value={form.precio}
                onChange={(e) =>
                  setForm((f) => ({
                    ...f,
                    precio: filtrarDecimal(e.target.value),
                  }))
                }
                required
              />
              {erroresForm.precio && (
                <small className="sv-error-campo" role="alert">
                  {erroresForm.precio}
                </small>
              )}
            </label>
            <label>
              Se cobra
              <Selector
                name="tipoCobro"
                value={form.tipoCobro}
                onChange={cambiar}
              >
                <option value="EVENTO">Por evento</option>
                <option value="PERSONA">Por persona</option>
                <option value="HORA">Por hora</option>
              </Selector>
            </label>
            {esLugar && (
              <>
                <label>
                  Capacidad (personas)
                  <input
                    name="capacidad"
                    type="number"
                    min="1"
                    step="1"
                    value={form.capacidad}
                    onChange={cambiar}
                  />
                </label>
                <label>
                  Dirección del lugar *
                  <input
                    name="ubicacion"
                    value={form.ubicacion}
                    onChange={cambiar}
                    maxLength={150}
                    required
                    placeholder="Ej: Calle 72 # 45-30, Barranquilla"
                  />
                  {erroresForm.ubicacion && (
                    <small className="sv-error-campo" role="alert">
                      {erroresForm.ubicacion}
                    </small>
                  )}
                </label>
              </>
            )}
          </div>
          <label>
            Descripción
            <textarea
              name="descripcion"
              rows={3}
              maxLength={1000}
              value={form.descripcion}
              onChange={cambiar}
            />
          </label>
          <label>
            Qué incluye (un elemento por línea)
            <textarea
              name="incluye"
              rows={4}
              maxLength={1000}
              placeholder={"Montaje y desmontaje\nPersonal de apoyo\nTransporte"}
              value={form.incluye}
              onChange={cambiar}
            />
          </label>
          <div className="sv-imagen">
            <span>Imagen del servicio</span>
            {form.imagenUrl && (
              <img src={urlImagen(form.imagenUrl)} alt="Vista previa" />
            )}
            <div className="sv-acciones sv-izq">
              <label className="sv-btn sv-subir">
                {subiendo
                  ? "Subiendo..."
                  : form.imagenUrl
                    ? "Cambiar imagen"
                    : "Subir imagen"}
                <input
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  onChange={subirImagen}
                  disabled={subiendo}
                  hidden
                />
              </label>
              {form.imagenUrl && (
                <button
                  type="button"
                  className="sv-btn mal"
                  onClick={() => setForm((f) => ({ ...f, imagenUrl: "" }))}
                >
                  Quitar
                </button>
              )}
            </div>
            <small>JPG, PNG o WEBP, máximo 5 MB.</small>
          </div>
          <div className="sv-fechas">
            <span>Fechas en las que este servicio está activo</span>
            <small>
              Los clientes solo pueden contratarlo en las fechas que actives. Si aceptas una reserva para el 12,
              {esLugar
                ? " quedan ocupados el 11 (montaje), el 12 y el 13 (desmontaje), y no podrás modificarlos hasta que se apruebe una cancelación."
                : " ese día queda ocupado y no podrás modificarlo hasta que se apruebe una cancelación."}
            </small>
            {form.fechas === null ? (
              <small>Cargando fechas…</small>
            ) : (
              <CalendarioFechas
                valor={form.fechas}
                bloqueadas={bloqueadas}
                onChange={(fechas) => setForm((f) => ({ ...f, fechas }))}
              />
            )}
          </div>
          <div className="sv-checks">
            <label>
              <input
                type="checkbox"
                name="disponible"
                checked={form.disponible}
                onChange={cambiar}
              />{" "}
              Disponible para nuevas reservas
            </label>
            {editando && (
              <label>
                <input
                  type="checkbox"
                  name="activo"
                  checked={form.activo}
                  onChange={cambiar}
                />{" "}
                Servicio activo (visible)
              </label>
            )}
          </div>
          <div className="sv-acciones">
            <button
              type="button"
              className="sv-btn"
              onClick={() => {
                setAbierto(false);
                setEditando(null);
              }}
            >
              Cancelar
            </button>
            <button type="submit" className="sv-btn oro">
              <Check size={17} /> Guardar
            </button>
          </div>
        </form>
      )}

      {servicios.length === 0 ? (
        <p className="sv-vacio">
          {esAdmin
            ? "Aún no hay servicios."
            : mias.length === 0
              ? "Primero elige tus categorías y guárdalas."
              : "Todavía no has creado servicios."}
        </p>
      ) : (
        <div className="sv-cards">
          {servicios.map((s) => (
            <article className="sv-card" key={s.idServicio}>
              <Foto url={s.imagenUrl} alt={s.nombre} />
              <div className="sv-card-cuerpo">
                <span className="sv-cat">{s.categoria}</span>
                <h3>{s.nombre}</h3>
                {esAdmin && (
                  <p className="sv-prov">
                    <Store size={14} /> {s.proveedor}
                  </p>
                )}
                {!esAdmin && (
                  <p className="sv-prov">
                    <CalendarDays size={14} />{" "}
                    {Number(s.fechasDisponibles) > 0
                      ? `${s.fechasDisponibles} fechas activas`
                      : "Sin fechas activas: edítalo para habilitarlas"}
                  </p>
                )}
                {(s.capacidad || s.ubicacion) && (
                  <p className="sv-prov">
                    {s.capacidad && (
                      <>
                        <Users size={14} /> {s.capacidad} personas
                      </>
                    )}
                    {s.ubicacion && (
                      <>
                        <MapPin size={14} /> {s.ubicacion}
                      </>
                    )}
                  </p>
                )}
                {s.descripcion && <p className="sv-desc">{s.descripcion}</p>}
                <div className="sv-pie">
                  <strong>
                    {moneda(s.precio)} <small>{COBROS[s.tipoCobro]}</small>
                  </strong>
                  <span
                    className={`sv-estado ${s.activo ? (s.disponible ? "confirmada" : "pendiente") : "rechazada"}`}
                  >
                    {!s.activo
                      ? "Inactivo"
                      : s.disponible
                        ? "Disponible"
                        : "No disponible"}
                  </span>
                </div>
                {!esAdmin && (
                  <div className="sv-acciones">
                    <button
                      type="button"
                      className="sv-btn"
                      onClick={() => editar(s)}
                    >
                      <Pencil size={15} /> Editar
                    </button>
                    {Number(s.solicitudes) === 0 && Number(s.enPaquetes) === 0 ? (
                      <button
                        type="button"
                        className="sv-btn mal"
                        onClick={() => eliminar(s)}
                      >
                        <Trash2 size={15} /> Eliminar
                      </button>
                    ) : (
                      !!s.activo && (
                        <button
                          type="button"
                          className="sv-btn mal"
                          onClick={() => desactivar(s)}
                        >
                          <Trash2 size={15} /> Desactivar
                        </button>
                      )
                    )}
                  </div>
                )}
              </div>
            </article>
          ))}
        </div>
      )}
    </section>
  );
}

/* =====================================================================
   ADMINISTRADOR: paquetes prediseñados
   ===================================================================== */
function PaquetesAdmin({ categorias }) {
  const { confirmar, notificar } = useNotificaciones();
  const [plantillas, setPlantillas] = useState([]);
  const [form, setForm] = useState(null);
  const [aviso, setAviso] = useState(null);

  const cargar = () =>
    serviciosApi
      .plantillas(false)
      .then(setPlantillas)
      .catch((e) => setAviso({ tipo: "error", texto: e.message }));
  useEffect(() => {
    let activo = true;

    const cargarInicial = async () => {
      try {
        const datos = await serviciosApi.plantillas(false);

        if (activo) {
          setPlantillas(datos);
        }
      } catch (e) {
        if (activo) {
          setAviso({ tipo: "error", texto: e.message });
        }
      }
    };

    cargarInicial();

    return () => {
      activo = false;
    };
  }, []);

  const nuevo = () =>
    setForm({
      id: null,
      nombre: "",
      tipoEvento: "",
      descripcion: "",
      activo: true,
      items: {},
    });

  const editar = (p) => {
    const items = {};
    p.items.forEach((i) => {
      items[i.idTipo] = i.obligatorio ? "OBLIGATORIO" : "OPCIONAL";
    });
    setForm({
      id: p.idPlantilla,
      nombre: p.nombre,
      tipoEvento: p.tipoEvento || "",
      descripcion: p.descripcion || "",
      activo: !!p.activo,
      items,
    });
  };

  const fijarItem = (idTipo, valor) =>
    setForm((f) => {
      const items = { ...f.items };
      if (valor === "NO") delete items[idTipo];
      else items[idTipo] = valor;
      return { ...f, items };
    });

  const guardar = async (e) => {
    e.preventDefault();
    const items = Object.entries(form.items).map(([idTipo, v]) => ({
      idTipo: Number(idTipo),
      obligatorio: v === "OBLIGATORIO",
    }));
    try {
      const datos = {
        nombre: form.nombre,
        tipoEvento: form.tipoEvento,
        descripcion: form.descripcion,
        activo: form.activo,
        items,
      };
      if (form.id) await serviciosApi.actualizarPlantilla(form.id, datos);
      else await serviciosApi.crearPlantilla(datos);
      setAviso({ tipo: "ok", texto: "Paquete guardado." });
      setForm(null);
      cargar();
    } catch (err) {
      setAviso({ tipo: "error", texto: err.message });
    }
  };

  const eliminar = async (p) => {
    const aceptado = await confirmar({
      titulo: "Eliminar paquete",
      mensaje: `¿Deseas eliminar el paquete «${p.nombre}»?`,
      confirmarTexto: "Eliminar",
      tipo: "danger",
    });
    if (!aceptado) return;

    try {
      await serviciosApi.eliminarPlantilla(p.idPlantilla);
      cargar();
      notificar("Paquete eliminado correctamente.", "success");
    } catch (e) {
      setAviso({ tipo: "error", texto: e.message });
    }
  };

  return (
    <section className="sv">
      <header className="sv-cab">
        <div>
          <h2>
            <PackageOpen size={30} /> Paquetes prediseñados
          </h2>
          <p>
            Define qué servicios incluye cada paquete y cuáles son obligatorios
            u opcionales.
          </p>
        </div>
        <button type="button" className="sv-btn oro" onClick={nuevo}>
          <Plus size={18} /> Nuevo paquete
        </button>
      </header>
      <Aviso aviso={aviso} />

      {form && (
        <form className="sv-form" onSubmit={guardar}>
          <h3>{form.id ? "Editar paquete" : "Nuevo paquete"}</h3>
          <div className="sv-grid">
            <label>
              Nombre *
              <input
                value={form.nombre}
                maxLength={120}
                required
                onChange={(e) => setForm({ ...form, nombre: e.target.value })}
                placeholder="Ej: Paquete de boda"
              />
            </label>
            <label>
              Tipo de evento
              <input
                value={form.tipoEvento}
                maxLength={60}
                onChange={(e) =>
                  setForm({ ...form, tipoEvento: e.target.value })
                }
                placeholder="Boda, Cumpleaños o Quinceañeros"
              />
            </label>
          </div>
          <label>
            Descripción
            <textarea
              rows={2}
              maxLength={500}
              value={form.descripcion}
              onChange={(e) =>
                setForm({ ...form, descripcion: e.target.value })
              }
            />
          </label>
          <div className="sv-items">
            {categorias.map((c) => (
              <label key={c.idTipo}>
                <span>{c.nombre}</span>
                <Selector
                  value={form.items[c.idTipo] || "NO"}
                  onChange={(e) => fijarItem(c.idTipo, e.target.value)}
                >
                  <option value="NO">No incluir</option>
                  <option value="OBLIGATORIO">Obligatorio</option>
                  <option value="OPCIONAL">Opcional</option>
                </Selector>
              </label>
            ))}
          </div>
          <div className="sv-checks">
            <label>
              <input
                type="checkbox"
                checked={form.activo}
                onChange={(e) => setForm({ ...form, activo: e.target.checked })}
              />{" "}
              Paquete activo
            </label>
          </div>
          <div className="sv-acciones">
            <button
              type="button"
              className="sv-btn"
              onClick={() => setForm(null)}
            >
              Cancelar
            </button>
            <button type="submit" className="sv-btn oro">
              <Check size={17} /> Guardar
            </button>
          </div>
        </form>
      )}

      {plantillas.length === 0 ? (
        <p className="sv-vacio">Todavía no hay paquetes prediseñados.</p>
      ) : (
        <div className="sv-cards">
          {plantillas.map((p) => (
            <article className="sv-card sv-card-simple" key={p.idPlantilla}>
              <div className="sv-card-cuerpo">
                <span className="sv-cat">{p.tipoEvento || "General"}</span>
                <h3>{p.nombre}</h3>
                {p.descripcion && <p className="sv-desc">{p.descripcion}</p>}
                <ul className="sv-lista">
                  {p.items.map((i) => (
                    <li key={i.idTipo}>
                      {i.obligatorio ? <Lock size={13} /> : <Check size={13} />}{" "}
                      {i.categoria}{" "}
                      <small>
                        ({i.obligatorio ? "obligatorio" : "opcional"})
                      </small>
                    </li>
                  ))}
                </ul>
                <div className="sv-pie">
                  <Estado valor={p.activo ? "CONFIRMADA" : "CANCELADA"} />
                </div>
                <div className="sv-acciones">
                  <button
                    type="button"
                    className="sv-btn"
                    onClick={() => editar(p)}
                  >
                    <Pencil size={15} /> Editar
                  </button>
                  <button
                    type="button"
                    className="sv-btn mal"
                    onClick={() => eliminar(p)}
                  >
                    <Trash2 size={15} /> Eliminar
                  </button>
                </div>
              </div>
            </article>
          ))}
        </div>
      )}
    </section>
  );
}

/* ===================================================================== */
export default function Servicios({ rol }) {
  const [categorias, setCategorias] = useState([]);
  const [vista, setVista] = useState("servicios");
  useEffect(() => {
    serviciosApi
      .categorias()
      .then(setCategorias)
      .catch(() => setCategorias([]));
  }, []);

  if (rol !== "ADMINISTRADOR")
    return (
      <>
        <div className="sv-vistas" role="tablist" aria-label="Qué quieres administrar">
          <button type="button" role="tab" aria-selected={vista !== "combos"} className={vista !== "combos" ? "activo" : ""} onClick={() => setVista("servicios")}>
            <Package size={26} />
            <span><strong>Mis servicios</strong><small>Publica lo que ofreces, uno por uno</small></span>
          </button>
          <button type="button" role="tab" aria-selected={vista === "combos"} className={vista === "combos" ? "activo" : ""} onClick={() => setVista("combos")}>
            <Boxes size={26} />
            <span><strong>Mis combos</strong><small>Agrupa servicios y ofrece descuento</small></span>
          </button>
        </div>
        {vista === "combos" ? <CombosProveedor /> : <VistaProveedor categorias={categorias} esAdmin={false} />}
      </>
    );

  return (
    <>
      <div className="sv-tabs sv-tabs-top">
        <button
          type="button"
          className={vista === "servicios" ? "activo" : ""}
          onClick={() => setVista("servicios")}
        >
          Servicios publicados
        </button>
        <button
          type="button"
          className={vista === "paquetes" ? "activo" : ""}
          onClick={() => setVista("paquetes")}
        >
          Paquetes prediseñados
        </button>
      </div>
      {vista === "paquetes" ? (
        <PaquetesAdmin categorias={categorias} />
      ) : (
        <VistaProveedor categorias={categorias} esAdmin />
      )}
    </>
  );
}
