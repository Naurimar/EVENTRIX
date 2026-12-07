import { useCallback, useEffect, useState } from "react";
import { Boxes, Gift, Layers, Tag as EtiquetaIco, ChevronRight, DollarSign, MapPin, Pencil, Plus, RefreshCw, Save, Sparkles, Star, Tag, Trash2, Users, X } from "lucide-react";
import { combosApi, serviciosApi } from "../services/api";
import { useNotificaciones } from "../context/NotificacionesContext";
import { moneda, urlImagen } from "./servicios/utilidades";
import Selector from "../components/Selector";
import CalendarioFechas from "../components/CalendarioFechas";
import { validarDireccion } from "../utils/validaciones";
import { ArteCalendario, ArteCarpa, ArteLista } from "./ilustracionesCombo";
import { DetalleCombo, TarjetaComboProveedor } from "../components/TarjetasCombo";
import { ORDENES_COMBO, ordenarCombos } from "../utils/combos";
import "../styles/Servicios.css";

const SERVICIO_VACIO = { idServicio: null, nombre: "", idTipo: "", tipoCobro: "EVENTO", precio: "", descripcion: "", incluye: "", imagenUrl: "", capacidad: "", ubicacion: "" };
const COBRO = { EVENTO: "Por evento", PERSONA: "Por persona", HORA: "Por hora" };

function Campo({ etiqueta, icono: Icono, children }) {
  return (
    <label>
      {etiqueta}
      <span className="sv-campo-ico"><Icono size={18} />{children}</span>
    </label>
  );
}

/* Combos del proveedor: servicios que existen solo dentro del combo, con descuento opcional. */
export default function CombosProveedor() {
  const { notificar, confirmar } = useNotificaciones();
  const [combos, setCombos] = useState(null);
  const [categorias, setCategorias] = useState([]);
  const [form, setForm] = useState(null);
  const [subiendo, setSubiendo] = useState(null);
  const [bloqueadas, setBloqueadas] = useState([]);
  const [orden, setOrden] = useState("recientes");
  const [viendo, setViendo] = useState(null);

  const cargar = useCallback(() => {
    combosApi.mios().then(setCombos).catch((e) => { setCombos([]); notificar(e.message, "error"); });
  }, [notificar]);

  useEffect(() => {
    const t = setTimeout(cargar, 0);
    Promise.all([serviciosApi.categorias(), serviciosApi.misCategorias()])
      .then(([todas, mias]) => setCategorias(todas.filter((c) => mias.includes(c.idTipo))))
      .catch(() => setCategorias([]));
    return () => clearTimeout(t);
  }, [cargar]);

  const base = (form?.servicios || []).reduce((a, s) => a + (Number(s.precio) || 0), 0);
  const pct = form?.conDescuento ? Math.min(50, Math.max(0, Number(form.descuentoPct) || 0)) : 0;
  const final = base * (1 - pct / 100);

  function cambiarServicio(i, campo, valor) {
    setForm((f) => ({ ...f, servicios: f.servicios.map((s, k) => (k === i ? { ...s, [campo]: valor } : s)) }));
  }

  const esLugar = (idTipo) =>
    categorias.find((c) => String(c.idTipo) === String(idTipo))?.nombre?.startsWith("Lugares");

  async function subirImagen(i, e) {
    const archivo = e.target.files?.[0];
    e.target.value = "";
    if (!archivo) return;
    if (!["image/jpeg", "image/png", "image/webp"].includes(archivo.type)) { notificar("Solo se aceptan imágenes JPG, PNG o WEBP.", "error"); return; }
    if (archivo.size > 5 * 1024 * 1024) { notificar("La imagen no puede pesar más de 5 MB.", "error"); return; }
    setSubiendo(i);
    try {
      const r = await serviciosApi.subirImagen(archivo);
      cambiarServicio(i, "imagenUrl", r.url);
    } catch (err) {
      notificar(err.message, "error");
    } finally {
      setSubiendo(null);
    }
  }

  function nuevo() {
    setForm({ id: null, nombre: "", descripcion: "", conDescuento: false, descuentoPct: "10", fechas: [],
      servicios: [{ ...SERVICIO_VACIO }, { ...SERVICIO_VACIO }] });
  }

  function editar(c) {
    setBloqueadas([]);
    Promise.all(c.servicios.map((s) => serviciosApi.disponibilidad(s.idServicio)))
      .then((rs) => setBloqueadas([...new Set(rs.flatMap((r) => r.bloqueadas || []))]))
      .catch(() => {});
    const d = Number(c.descuentoPct) || 0;
    setForm({
      id: c.idCombo, nombre: c.nombre, descripcion: c.descripcion || "",
      conDescuento: d > 0, descuentoPct: d > 0 ? String(d) : "10", fechas: c.fechas || [],
      servicios: c.servicios.map((s) => ({
        idServicio: s.idServicio, nombre: s.nombre, idTipo: s.idTipo, tipoCobro: s.tipoCobro || "EVENTO",
        precio: String(Number(s.precio)), descripcion: s.descripcion || "", incluye: s.incluye || "",
        imagenUrl: s.imagenUrl || "", capacidad: s.capacidad ? String(s.capacidad) : "", ubicacion: s.ubicacion || "",
      })),
    });
  }

  async function guardar(e) {
    e.preventDefault();
    if (form.servicios.length < 2) { notificar("Un combo necesita al menos 2 servicios.", "error"); return; }
    if (form.servicios.some((s) => !s.idTipo)) { notificar("Elige la categoría de cada servicio.", "error"); return; }
    const malaDireccion = form.servicios.map((s) => (esLugar(s.idTipo) ? validarDireccion(s.ubicacion) : "")).find(Boolean);
    if (malaDireccion) { notificar(malaDireccion, "error"); return; }
    const datos = {
      nombre: form.nombre,
      descripcion: form.descripcion,
      descuentoPct: pct,
      fechas: form.fechas,
      servicios: form.servicios.map((s) => ({
        ...s, idTipo: Number(s.idTipo), precio: Number(s.precio),
        capacidad: esLugar(s.idTipo) && s.capacidad ? Number(s.capacidad) : null,
        ubicacion: esLugar(s.idTipo) ? s.ubicacion : "",
      })),
    };
    try {
      if (form.id) await combosApi.actualizar(form.id, datos);
      else await combosApi.crear(datos);
      notificar("Combo guardado correctamente.", "success");
      setForm(null);
      cargar();
    } catch (err) {
      notificar(err.message, "error");
    }
  }

  async function eliminar(c) {
    const ok = await confirmar({
      titulo: "Eliminar combo",
      mensaje: `¿Deseas eliminar el combo «${c.nombre}»? También se retiran los servicios que contiene.`,
      confirmarTexto: "Eliminar",
      tipo: "danger",
    });
    if (!ok) return;
    try {
      await combosApi.eliminar(c.idCombo);
      notificar("Combo eliminado correctamente.", "success");
      cargar();
    } catch (err) {
      notificar(err.message, "error");
    }
  }

  if (viendo && !form) {
    return (
      <section className="sv-seccion">
        <DetalleCombo
          key={viendo.idCombo}
          c={viendo}
          modo="proveedor"
          onVolver={() => setViendo(null)}
          onEditar={(c) => { setViendo(null); editar(c); }}
          onEliminar={async (c) => { await eliminar(c); setViendo(null); }}
        />
      </section>
    );
  }

  return (
    <section className="sv-seccion">
      <div className="cmb-banner">
        <div>
          <h2><span className="cmb-ico"><Boxes size={26} /></span> Mis combos</h2>
          <p>Agrupa varios de tus servicios en paquetes completos, con montaje y desmontaje incluidos, y ofrece descuentos atractivos.</p>
          {!form && (
            <button type="button" className="sv-btn oro" disabled={categorias.length === 0} onClick={nuevo}>
              <Plus size={18} /> Crear combo
            </button>
          )}
        </div>
        <svg className="cmb-banner-arte" viewBox="0 0 160 130" aria-hidden="true">
          <rect x="30" y="52" width="100" height="68" rx="8" fill="#b46be0" />
          <rect x="22" y="38" width="116" height="24" rx="7" fill="#9b45d0" />
          <rect x="72" y="38" width="16" height="82" fill="#f7d774" />
          <path d="M80 38C58 10 34 24 52 38zM80 38C102 10 126 24 108 38z" fill="#f7d774" />
          <rect x="104" y="74" width="40" height="30" rx="6" transform="rotate(-12 124 89)" fill="#fff" stroke="#e3a91f" strokeWidth="3" />
          <text x="124" y="95" textAnchor="middle" fontSize="18" fontWeight="800" fill="#7b1fa2" transform="rotate(-12 124 89)">%</text>
        </svg>
      </div>

      {categorias.length === 0 && !form && (
        <p className="sv-vacio">Primero elige tus categorías en la pestaña «Mis servicios» para poder crear combos.</p>
      )}

      {form && (
        <form className="sv-combo-form" onSubmit={guardar}>
          <div className="sv-combo-titulo">
            <span><Plus size={26} /></span>
            <div>
              <h3>{form.id ? "Editar combo" : "Nuevo combo"}</h3>
              <p>Completa la información para {form.id ? "actualizar tu" : "crear un nuevo"} combo de servicios.</p>
            </div>
          </div>

          <div className="sv-combo-bloque">
            <div className="sv-combo-arte"><ArteCarpa /></div>
            <div className="sv-combo-cuerpo">
              <h4><span>1</span> Datos del combo</h4>
              <div className="sv-combo-fila">
                <Campo etiqueta="Nombre del combo *" icono={Star}>
                  <input value={form.nombre} maxLength={120} required placeholder="Ej: Boda completa"
                    onChange={(e) => setForm({ ...form, nombre: e.target.value })} />
                </Campo>
                <Campo etiqueta="Descripción (opcional)" icono={Pencil}>
                  <input value={form.descripcion} maxLength={500} placeholder="Qué incluye y por qué lo recomiendas..."
                    onChange={(e) => setForm({ ...form, descripcion: e.target.value })} />
                </Campo>
              </div>
            </div>
          </div>

          <div className="sv-combo-seccion">
            <h4><span>2</span> Servicios del combo</h4>
            <p className="sv-combo-sub">Crea los servicios que incluirá este combo (mínimo 2). Solo existen dentro de él.</p>
            {form.servicios.map((s, i) => (
              <div className="sv-combo-bloque sv-combo-item" key={i}>
                <div className="sv-combo-arte"><ArteLista /></div>
                <div className="sv-combo-cuerpo">
                <div className="sv-combo-servicio-cab">
                  <strong>Servicio {i + 1}</strong>
                  {form.servicios.length > 2 && (
                    <button type="button" className="sv-btn mal" onClick={() => setForm({ ...form, servicios: form.servicios.filter((_, k) => k !== i) })}>
                      <Trash2 size={14} /> Quitar
                    </button>
                  )}
                </div>
                <div className="sv-combo-fila">
                  <Campo etiqueta="Nombre del servicio *" icono={Sparkles}>
                    <input value={s.nombre} maxLength={120} required placeholder="Ej: Salón principal"
                      onChange={(e) => cambiarServicio(i, "nombre", e.target.value)} />
                  </Campo>
                  <label>Categoría *
                    <Selector value={String(s.idTipo)} required onChange={(e) => cambiarServicio(i, "idTipo", e.target.value)}>
                      <option value="">Elige una categoría</option>
                      {categorias.map((c) => <option key={c.idTipo} value={c.idTipo}>{c.nombre}</option>)}
                    </Selector>
                  </label>
                </div>
                <div className="sv-combo-fila">
                  <Campo etiqueta="Precio (COP) *" icono={DollarSign}>
                    <input type="number" min="0" step="1" required value={s.precio} placeholder="0"
                      onChange={(e) => cambiarServicio(i, "precio", e.target.value)} />
                  </Campo>
                  <label>Se cobra
                    <Selector value={s.tipoCobro} onChange={(e) => cambiarServicio(i, "tipoCobro", e.target.value)}>
                      {Object.entries(COBRO).map(([v, t]) => <option key={v} value={v}>{t}</option>)}
                    </Selector>
                  </label>
                </div>
                {esLugar(s.idTipo) && (
                  <div className="sv-combo-fila">
                    <Campo etiqueta="Capacidad (personas)" icono={Users}>
                      <input type="number" min="1" step="1" value={s.capacidad}
                        onChange={(e) => cambiarServicio(i, "capacidad", e.target.value)} />
                    </Campo>
                    <Campo etiqueta="Dirección del lugar *" icono={MapPin}>
                      <input value={s.ubicacion} maxLength={150} required placeholder="Ej: Calle 72 # 45-30, Barranquilla"
                        onChange={(e) => cambiarServicio(i, "ubicacion", e.target.value)} />
                    </Campo>
                  </div>
                )}
                <label>Descripción
                  <textarea rows={3} value={s.descripcion} maxLength={1000} placeholder="Detalles de este servicio"
                    onChange={(e) => cambiarServicio(i, "descripcion", e.target.value)} />
                </label>
                <label>Qué incluye (un elemento por línea)
                  <textarea rows={3} value={s.incluye} maxLength={1000} placeholder={"Montaje y desmontaje\nPersonal de apoyo"}
                    onChange={(e) => cambiarServicio(i, "incluye", e.target.value)} />
                </label>
                <div className="sv-imagen">
                  <span>Imagen del servicio</span>
                  {s.imagenUrl && <img src={urlImagen(s.imagenUrl)} alt="Vista previa" />}
                  <div className="sv-acciones sv-izq">
                    <label className="sv-btn sv-subir">
                      {subiendo === i ? "Subiendo..." : s.imagenUrl ? "Cambiar imagen" : "Subir imagen"}
                      <input type="file" accept="image/jpeg,image/png,image/webp" hidden
                        disabled={subiendo !== null} onChange={(e) => subirImagen(i, e)} />
                    </label>
                    {s.imagenUrl && (
                      <button type="button" className="sv-btn mal" onClick={() => cambiarServicio(i, "imagenUrl", "")}>Quitar</button>
                    )}
                  </div>
                  <small>JPG, PNG o WEBP, máximo 5 MB.</small>
                </div>
                </div>
              </div>
            ))}
            <button type="button" className="sv-btn sv-combo-agregar" onClick={() => setForm({ ...form, servicios: [...form.servicios, { ...SERVICIO_VACIO }] })}>
              <Plus size={15} /> Agregar otro servicio al combo
            </button>
          </div>

          <div className="sv-combo-bloque">
            <div className="sv-combo-arte"><ArteCalendario /></div>
            <div className="sv-combo-cuerpo">
              <h4><span>3</span> Fechas, descuento y precio</h4>
              <p className="sv-combo-sub">Fechas en las que el combo está activo. Si aceptas una reserva para el 12, ese día queda ocupado hasta que se apruebe una cancelación.</p>
              <CalendarioFechas valor={form.fechas} bloqueadas={bloqueadas} onChange={(fechas) => setForm({ ...form, fechas })} />
              <p className="sv-combo-sub">El descuento es opcional. Si no lo activas, el cliente no verá ningún porcentaje.</p>
              <label className="sv-interruptor">
                <input type="checkbox" checked={form.conDescuento} onChange={(e) => setForm({ ...form, conDescuento: e.target.checked })} />
                <span>Quiero ofrecer un descuento por contratar el combo completo</span>
              </label>
              {form.conDescuento && (
                <Campo etiqueta="Porcentaje de descuento (1 a 50 %)" icono={Tag}>
                  <input type="number" min="1" max="50" step="1" value={form.descuentoPct}
                    onChange={(e) => setForm({ ...form, descuentoPct: e.target.value })} />
                </Campo>
              )}
              <p className="sv-combo-total">
                {pct > 0
                  ? <>Precio normal: <s>{moneda(base)}</s> → Precio del combo: <strong>{moneda(final)}</strong></>
                  : <>Precio del combo: <strong>{moneda(base)}</strong></>}
              </p>
            </div>
          </div>

          <div className="sv-combo-pie">
            <button type="button" className="sv-combo-limpiar" onClick={() => (form.id ? setForm(null) : nuevo())}>
              {form.id ? <><X size={18} /> Cancelar</> : <><RefreshCw size={18} /> Limpiar formulario</>}
            </button>
            <button type="submit" className="sv-combo-guardar"><Save size={18} /> Guardar combo <ChevronRight size={18} /></button>
          </div>
        </form>
      )}

      {combos === null ? <p className="sv-vacio">Cargando combos...</p> : combos.length === 0 && !form ? (
        <p className="sv-vacio">Todavía no has creado combos.</p>
      ) : combos.length > 0 && (
        <>
          <div className="cmb-stats">
            <div className="cmb-stat"><Boxes size={22} /><div><strong>{combos.filter((c) => c.activo !== false).length}</strong><small>Combos activos</small></div></div>
            <div className="cmb-stat"><EtiquetaIco size={22} /><div><strong>{combos.filter((c) => Number(c.descuentoPct) > 0).length}</strong><small>Con descuento</small></div></div>
            <div className="cmb-stat"><Layers size={22} /><div><strong>{combos.reduce((a, c) => a + c.servicios.length, 0)}</strong><small>Servicios en combos</small></div></div>
          </div>
          <div className="cmb-barra">
            <h3><Gift size={18} /> Mis combos ({combos.length})</h3>
            <label className="cmb-orden">Ordenar por:
              <Selector value={orden} onChange={(e) => setOrden(e.target.value)}>
                {Object.entries(ORDENES_COMBO).map(([v, t]) => <option key={v} value={v}>{t}</option>)}
              </Selector>
            </label>
          </div>
          <div className="cmb-lista">
            {ordenarCombos(combos, orden).map((c) => (
              <TarjetaComboProveedor key={c.idCombo} c={c} onVer={setViendo} onEditar={editar} onEliminar={eliminar} />
            ))}
          </div>
        </>
      )}
    </section>
  );
}
