import { leerSeleccion, guardarSeleccion } from "../../utils/seleccion";
import { useCallback, useEffect, useMemo, useState } from "react";
import {
  ArrowLeft, ArrowRight, CalendarDays, Check, Download, Heart, MapPin, Minus, Plus,
  Search, ShoppingCart, Star, Trash2, Users, FileText, CreditCard, Ticket, Layers,
  Wallet, SlidersHorizontal, Bookmark, Building2, Gift, Music, ConciergeBell, Camera, Volume2,
  CakeSlice, Armchair, Handshake, Hourglass, CheckCircle2, XCircle, X,
} from "lucide-react";
import {
  combosApi, documentosApi, reservasPrivadasApi, serviciosApi,
  solicitudesServicioApi, pagosApi,
} from "../../services/api";
import { Aviso } from "../servicios/comunes";
import { DetalleCombo, TarjetaComboCliente } from "../../components/TarjetasCombo";
import { ORDENES_COMBO, ordenarCombos } from "../../utils/combos";
import { moneda, urlImagen } from "../servicios/utilidades";
import { filtrarDigitos } from "../../utils/validaciones";
import NuevoEventoCliente from "../NuevoEventoCliente";
import ReservaPrivada from "../ReservaPrivada";
import Pagos from "../Pagos";
import EventosPage from "../eventos/EventosPage";
import imgA from "../../assets/images/hero-eventrix.jpg";
import "./cliente.css";
import Selector from "../../components/Selector";
import { AvisosReserva, ModalMotivo, ModalCambioFecha, BotonCambioFecha } from "../../components/PlazosReserva";

/* ---------------- Mi selección (carrito) ---------------- */

const ESTADO_RES = {
  PENDIENTE: ["Pendiente", "amarillo"], CONFIRMADA: ["Confirmada", "verde"], EN_EJECUCION: ["En ejecución", "verde"],
  FINALIZADA: ["Finalizada", "verde"], RECHAZADA: ["Rechazada", "rojo"], CANCELADA: ["Cancelada", "rojo"],
};
const Chip = ({ estado }) => {
  const [t, c] = ESTADO_RES[estado] || [estado, "lila"];
  const Icono = c === "verde" ? CheckCircle2 : c === "rojo" ? XCircle : c === "amarillo" ? Hourglass : null;
  return <span className={`cl-chip ${c}`}>{Icono && <Icono size={14} />}{t}</span>;
};
const fecha = (v) => String(v || "").slice(0, 10);
const diaMes = (v) => {
  const d = new Date(`${String(v || "").slice(0, 10)}T12:00:00`);
  if (Number.isNaN(d.getTime())) return ["–", ""];
  return [String(d.getDate()), d.toLocaleDateString("es-CO", { month: "short" }).replace(".", "")];
};

const iconoCategoria = (nombre = "") => {
  const t = nombre.toLowerCase();
  if (t.includes("lugar") || t.includes("espacio")) return Building2;
  if (t.includes("decora")) return Gift;
  if (t.includes("m\u00fasica") || t.includes("musica") || t.includes("dj")) return Music;
  if (t.includes("catering") || t.includes("aliment")) return ConciergeBell;
  if (t.includes("foto") || t.includes("video")) return Camera;
  if (t.includes("sonido") || t.includes("ilumin")) return Volume2;
  if (t.includes("reposter") || t.includes("mesa")) return CakeSlice;
  if (t.includes("anima") || t.includes("entreten")) return Star;
  if (t.includes("personal") || t.includes("log\u00edstica") || t.includes("logistica")) return Users;
  if (t.includes("mobiliario") || t.includes("alquiler")) return Armchair;
  return Layers;
};
const Cargando = ({ texto = "Cargando…" }) => <p className="cl-vacio">{texto}</p>;

function useEventos() {
  const [eventos, setEventos] = useState(null);
  const [error, setError] = useState("");
  const cargar = useCallback(() =>
    solicitudesServicioApi.misEventos().then((l) => { setEventos(l); setError(""); }).catch((e) => { setEventos([]); setError(e.message); }), []);
  useEffect(() => { cargar(); }, [cargar]);
  return { eventos, error, cargar };
}

/* ---------------- 1. Inicio ---------------- */
export function Inicio({ nombre, seleccion, irA }) {
  const { eventos, error } = useEventos();
  const { mapa, cargando } = useReservas(eventos);
  const [docs, setDocs] = useState([]);
  useEffect(() => { documentosApi.listar().then(setDocs).catch(() => setDocs([])); }, []);
  const lista = eventos || [];
  const reservas = lista
    .flatMap((e) => filasDe(mapa[e.idEvento]).map((s) => ({ ...s, evento: e.nombre })))
    .sort((a, b) => Number(b.idSolicitud) - Number(a.idSolicitud));
  const activas = reservas.filter((s) => !["RECHAZADA", "CANCELADA"].includes(s.estado));
  const porPagar = activas.filter((s) => Number(s.saldo) > 0);
  const totalPorPagar = porPagar.reduce((a, s) => a + Number(s.saldo), 0);
  const stats = [
    [CalendarDays, lista.length, "Mis eventos", "Ver mis eventos", "eventos"],
    [Layers, seleccion.length, "Servicios seleccionados", "Ver mi selección", "seleccion"],
    [Ticket, activas.length, "Reservas realizadas", "Ver mis reservas", "reservas"],
    [CreditCard, porPagar.length, "Pagos pendientes", "Ir a mis pagos", "pagos"],
    [FileText, docs.length, "Facturas disponibles", "Ver mis facturas", "facturas"],
  ];
  return (
    <div className="evx-inicio">
      <section className="evx-banner">
        <div className="evx-banner-icono"><CalendarDays size={38} strokeWidth={1.5} /></div>
        <div className="evx-banner-texto">
          <h1>¡Hola{nombre ? `, ${nombre}` : ""}! Bienvenido a EVENTRIX <span aria-hidden="true">👋</span></h1>
          <p>Organiza tu evento soñado con EVENTRIX</p>
        </div>
        <div className="evx-banner-imagen" style={{ backgroundImage: `url(${imgA})` }} />
      </section>

      <section className="evx-stats">
        {stats.map(([Icono, n, t, pie, destino]) => (
          <button type="button" className="evx-stat" key={t} onClick={() => irA(destino)}>
            <span className="evx-stat-icono"><Icono size={26} strokeWidth={1.6} /></span>
            <span className="evx-stat-datos">
              <small>{t}</small>
              <strong>{n}</strong>
              <em><ArrowRight size={14} /> {pie}</em>
            </span>
          </button>
        ))}
      </section>
      <Aviso aviso={error ? { tipo: "error", texto: error } : null} />

      <div className="evx-doble">
        <article className="evx-panel">
          <header>
            <h2><span className="evx-panel-icono"><Ticket size={18} /></span> Reservas recientes</h2>
            <button type="button" onClick={() => irA("reservas")}>Ver todas <ArrowRight size={15} /></button>
          </header>
          {eventos === null || cargando ? (
            <p className="evx-vacio">Cargando…</p>
          ) : lista.length === 0 ? (
            <p className="evx-vacio">Aún no tienes eventos. <button type="button" className="cl-link" onClick={() => irA("eventos")}>Crea el primero</button></p>
          ) : reservas.length === 0 ? (
            <p className="evx-vacio">Todavía no has reservado servicios. <button type="button" className="cl-link" onClick={() => irA("catalogo")}>Explorar servicios</button></p>
          ) : (
            <ul className="evx-linea">
              {reservas.slice(0, 4).map((s) => (
                <li key={s.idSolicitud}>
                  <span className="evx-linea-icono"><Ticket size={17} /></span>
                  <div>
                    <strong>{s.servicio}</strong>
                    <small>{s.evento} · <Chip estado={s.estado} /></small>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </article>

        <article className="evx-panel cl-panel-pagos">
          <header>
            <h2><span className="evx-panel-icono"><Wallet size={18} /></span> Pagos por hacer</h2>
            <button type="button" onClick={() => irA("pagos")}>Ir a mis pagos <ArrowRight size={15} /></button>
          </header>
          {eventos === null || cargando ? (
            <p className="evx-vacio">Cargando…</p>
          ) : porPagar.length === 0 ? (
            <p className="evx-vacio">No tienes pagos pendientes. ¡Todo al día!</p>
          ) : (
            <>
              <ul className="evx-linea">
                {porPagar.slice(0, 3).map((s) => (
                  <li key={s.idSolicitud}>
                    <span className="evx-linea-icono"><CreditCard size={17} /></span>
                    <div>
                      <strong>{s.servicio} · {moneda(s.saldo)}</strong>
                      <small>{s.evento}</small>
                    </div>
                  </li>
                ))}
              </ul>
              <div className="cl-saldo-caja"><Wallet size={28} /><span>Saldo total pendiente: <b>{moneda(totalPorPagar)}</b></span></div>
              <svg className="cl-pagos-ilustra" viewBox="0 0 170 120" width="170" height="120" aria-hidden="true">
                <g transform="rotate(-10 60 60)"><rect x="10" y="22" width="104" height="68" rx="10" fill="#6a1b9a" /><rect x="22" y="40" width="34" height="8" rx="4" fill="#c9a0e6" /><rect x="22" y="56" width="52" height="7" rx="3.5" fill="#e3cbf3" /></g>
                <g transform="rotate(8 110 70)"><rect x="62" y="42" width="98" height="64" rx="10" fill="#e6b93c" /><rect x="74" y="62" width="30" height="7" rx="3.5" fill="#fff3c4" /><rect x="74" y="76" width="48" height="6" rx="3" fill="#fff3c4" /></g>
                <circle cx="148" cy="96" r="14" fill="#6a1b9a" /><path d="M141 96l5 5 9-10" fill="none" stroke="#fff" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" />
              </svg>
            </>
          )}
        </article>
      </div>

      <section className="cl-accesos">
        <button type="button" onClick={() => irA("catalogo")}><Search size={20} /> Explorar servicios</button>
        <button type="button" onClick={() => irA("eventos")}><Plus size={20} /> Crear un evento</button>
        <button type="button" onClick={() => irA("facturas")}><Download size={20} /> Mis facturas</button>
      </section>
    </div>
  );
}

export function Catalogo({ seleccion, agregar, agregarCombo, idPlantilla, setIdPlantilla, irA }) {
  const [cats, setCats] = useState([]);
  const [lista, setLista] = useState(null);
  const [cat, setCat] = useState("");
  const [q, setQ] = useState("");
  const [detalle, setDetalle] = useState(null);
  const [aviso, setAviso] = useState(null);
  const [verFiltros, setVerFiltros] = useState(false);
  const [orden, setOrden] = useState("");
  const [plantillas, setPlantillas] = useState([]);
  const [combos, setCombos] = useState([]);
  const [comboAbierto, setComboAbierto] = useState(null);
  const [ordenCombos, setOrdenCombos] = useState("recientes");
  const [favCombos, setFavCombos] = useState(() => leerSeleccion("eventrix_favoritos_combos"));
  const alternarFavCombo = (id) => {
    const nuevo = favCombos.includes(id) ? favCombos.filter((x) => x !== id) : [...favCombos, id];
    setFavCombos(nuevo); guardarSeleccion("eventrix_favoritos_combos", nuevo);
  };
  const [ciudadFiltro, setCiudadFiltro] = useState("");
  const [precioMax, setPrecioMax] = useState("");
  const [filtrosBorrador, setFiltrosBorrador] = useState({
    orden: "", ciudad: "", precio: "", favoritos: false
  });

  const [soloFav, setSoloFav] = useState(false);
  const [favoritos, setFavoritos] = useState(() => leerSeleccion("eventrix_favoritos"));
  const alternarFav = (id) => {
    const nuevo = favoritos.includes(id) ? favoritos.filter((x) => x !== id) : [...favoritos, id];
    setFavoritos(nuevo); guardarSeleccion("eventrix_favoritos", nuevo);
  };

  useEffect(() => { serviciosApi.categorias().then(setCats).catch(() => setCats([])); }, []);
  useEffect(() => {
    serviciosApi.plantillas(true).then((l) => setPlantillas(Array.isArray(l) ? l : [])).catch(() => setPlantillas([]));
    combosApi.catalogo().then((l) => setCombos(Array.isArray(l) ? l : [])).catch(() => setCombos([]));
  }, []);
  const paquete = plantillas.find((p) => String(p.idPlantilla) === String(idPlantilla));
  const cubierta = (item) => seleccion.some((x) => String(x.idTipo) === String(item.idTipo));
  const elegidas = paquete ? paquete.items.filter(cubierta).length : 0;
  const faltanObligatorias = paquete ? paquete.items.filter((i) => i.obligatorio && !cubierta(i)).length : 0;
  useEffect(() => {
    const t = setTimeout(() => {
      serviciosApi.catalogo().then(setLista).catch((e) => { setLista([]); setAviso({ tipo: "error", texto: e.message }); });
    }, 0);
    return () => clearTimeout(t);
  }, []);

  const filtrados = useMemo(() => {
    const r = (lista || []).filter((s) =>
      (!cat || (cat !== "COMBOS" && String(s.idTipo) === String(cat))) &&
      (!ciudadFiltro || String(s.idCiudad) === String(ciudadFiltro)) &&
      (!soloFav || favoritos.some(id => String(id) === String(s.idServicio))) &&
      (!precioMax || Number(s.precio) <= Number(precioMax)) &&
      (!q.trim() || `${capitalizarNombre(s.nombre)} ${s.proveedor} ${s.categoria}`.toLowerCase().includes(q.trim().toLowerCase())));
    if (orden === "menor") r.sort((a, b) => Number(a.precio) - Number(b.precio));
    if (orden === "mayor") r.sort((a, b) => Number(b.precio) - Number(a.precio));
    if (orden === "mejor") r.sort((a, b) => Number(b.calificacion || 0) - Number(a.calificacion || 0));
    return r;
  }, [lista, cat, q, orden, precioMax, soloFav, favoritos, ciudadFiltro]);

  const normalizar = (v) => String(v ?? "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").trim().toLowerCase();
  const ciudadesDisponibles = useMemo(() => {
    const mapa = new Map();
    [...(lista || []), ...combos].forEach(s => {
      if (s.idCiudad && s.ciudad) mapa.set(String(s.idCiudad), `${s.ciudad}${s.departamento ? ` (${s.departamento})` : ""}`);
    });
    return [...mapa.entries()].sort((a,b) => a[1].localeCompare(b[1], "es"));
  }, [lista, combos]);

  const combosVisibles = useMemo(() => {
    const categoria = cats.find(c => String(c.idTipo) === String(cat));
    const resultados = combos.filter(c => {
      const items = c.servicios || [];
      const coincideCat = !cat || cat === "COMBOS" || items.some(x =>
        String(x.idTipo ?? "") === String(cat) ||
        (categoria?.nombre && normalizar(x.categoria) === normalizar(categoria.nombre)));
      return coincideCat &&
        (!ciudadFiltro || String(c.idCiudad ?? "") === String(ciudadFiltro)) &&
        (!precioMax || (c.precioFinal != null && Number(c.precioFinal) <= Number(precioMax))) &&
        (!soloFav || favCombos.some(id => String(id) === String(c.idCombo))) &&
        (!q.trim() || normalizar(`${capitalizarNombre(c.nombre)} ${c.proveedor} ${items.map(x => `${x.nombre} ${x.categoria || ""}`).join(" ")}`).includes(normalizar(q)));
    });
    if (orden === "mejor") return resultados.sort((a,b) => Number(b.calificacion || 0) - Number(a.calificacion || 0));
    return ordenarCombos(resultados, ["menor", "mayor"].includes(orden) ? orden : ordenCombos);
  }, [combos, cats, cat, q, ordenCombos, orden, ciudadFiltro, precioMax, soloFav, favCombos]);

  const irResultados = () => requestAnimationFrame(() => document.getElementById("evx-resultados-catalogo")?.scrollIntoView({behavior: "smooth", block: "start"}));
  const elegirCategoria = (id) => { setCat(id); irResultados(); };
  const filtrosActivos = Boolean(orden || ciudadFiltro || precioMax || soloFav || q.trim());

  if (comboAbierto) {
    const yaEsta = seleccion.some((x) => x.idCombo === comboAbierto.idCombo);
    const choca = !yaEsta && comboAbierto.servicios.some((sv) => seleccion.some((x) => x.idServicio === sv.idServicio));
    return (
      <section className="cl-pagina">
        <DetalleCombo
          key={comboAbierto.idCombo}
          c={comboAbierto}
          yaEsta={yaEsta}
          choca={choca}
          favorito={favCombos.includes(comboAbierto.idCombo)}
          relacionados={combos.filter((x) => x.idCombo !== comboAbierto.idCombo).slice(0, 3)}
          onVolver={() => setComboAbierto(null)}
          onAgregar={agregarCombo}
          onFavorito={alternarFavCombo}
          onAbrir={setComboAbierto}
        />
      </section>
    );
  }

  if (detalle) return <DetalleServicio s={detalle} volver={() => setDetalle(null)} agregar={agregar} yaEsta={seleccion.some((x) => x.idServicio === detalle.idServicio)} />;

  return (
    <section className="cl-pagina">
      <header className="cl-encabezado cl-enc-icono"><span className="cl-enc-badge"><CalendarDays size={26} /></span><div><h2>Servicios para tu evento</h2><p>Descubre, compara y elige los mejores proveedores</p></div></header>
      <Aviso aviso={aviso} />
      <div className="cl-buscar"><Search size={16} />
        <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Buscar servicios o proveedores…" maxLength={80} />
        <button type="button" className="cl-btn-borde pequeno" onClick={() => setVerFiltros(!verFiltros)}>Filtros <SlidersHorizontal size={14} /></button>
      </div>
      {verFiltros && (
        <div className="cl-tarjeta cl-filtros">
          <label>Ordenar por
            <select value={filtrosBorrador.orden} onChange={(e) => { const valor = e.target.value; setFiltrosBorrador(f => ({...f, orden: valor})); }} style={{appearance: "auto", WebkitAppearance: "menulist"}}>
              <option value="">Relevancia</option><option value="menor">Precio: menor a mayor</option>
              <option value="mayor">Precio: mayor a menor</option><option value="mejor">Mejor calificados</option>
            </select>
          </label>
          <label>Ciudad
            <select value={filtrosBorrador.ciudad} onChange={(e) => { const valor = e.target.value; setFiltrosBorrador(f => ({...f, ciudad: valor})); }} style={{appearance: "auto", WebkitAppearance: "menulist"}}>
              <option value="">Todas las ciudades</option>
              {ciudadesDisponibles.map(([id, nombre]) => <option key={id} value={id}>{nombre}</option>)}
            </select>
          </label>
          <label>Precio máximo (COP)
            <input data-validar="decimal" inputMode="decimal" value={filtrosBorrador.precio} placeholder="Sin límite" onChange={(e) => setFiltrosBorrador(f => ({...f, precio: filtrarDigitos(e.target.value, 12)}))} />
          </label>
          <label className="cl-check"><input type="checkbox" checked={filtrosBorrador.favoritos} onChange={(e) => setFiltrosBorrador(f => ({...f, favoritos: e.target.checked}))} /> Solo favoritos</label>
          
          <div className="evx-acciones-filtros">
            <button type="button" className="cl-link"
              onClick={() => {
                setFiltrosBorrador({
                  orden: "", ciudad: "", precio: "", favoritos: false
                });
                setOrden("");
                setOrdenCombos("recientes");
                setCiudadFiltro("");
                setPrecioMax("");
                setSoloFav(false);
              }}>
              Limpiar filtros
            </button>

            <button type="button" className="cl-btn-oro"
              onClick={() => {
                setOrden(filtrosBorrador.orden);
                setCiudadFiltro(filtrosBorrador.ciudad);
                setPrecioMax(filtrosBorrador.precio);
                setSoloFav(filtrosBorrador.favoritos);
                setVerFiltros(false);
                irResultados();
              }}>
              <Search size={18} /> Buscar
            </button>
          </div>

        </div>
      )}
      {plantillas.length > 0 && (
        <div className="cl-paquetes">
          <div className="cl-paquetes-cab">
            <strong><Layers size={18} /> Arma tu evento con un paquete</strong>
            <small>Elige un paquete y te guiamos categoría por categoría, con los proveedores que prefieras.</small>
          </div>
          <div className="cl-paquetes-lista">
            {plantillas.map((p) => (
              <button type="button" key={p.idPlantilla} className={String(idPlantilla) === String(p.idPlantilla) ? "activo" : ""}
                onClick={() => setIdPlantilla(String(idPlantilla) === String(p.idPlantilla) ? "" : String(p.idPlantilla))}>
                {p.nombre}
              </button>
            ))}
          </div>
          {paquete && (
            <div className="cl-paquete-pasos">
              <p>{paquete.descripcion || `Paquete ${paquete.nombre}`} · <b>{elegidas} de {paquete.items.length}</b> categorías elegidas</p>
              <ul>
                {paquete.items.map((i) => (
                  <li key={i.idTipo} className={cubierta(i) ? "hecho" : ""}>
                    <span className="cl-paso-icono">{cubierta(i) ? <Check size={14} /> : null}</span>
                    <span>{i.categoria} <small>({i.obligatorio ? "obligatorio" : "opcional"})</small></span>
                    {cubierta(i)
                      ? <small className="cl-paso-ok">Elegido</small>
                      : <button type="button" className="cl-btn-borde pequeno" onClick={() => elegirCategoria(i.idTipo)}>Elegir</button>}
                  </li>
                ))}
              </ul>
              {faltanObligatorias === 0 && elegidas > 0 && (
                <button type="button" className="cl-btn-oro" onClick={() => irA("seleccion")}>Paquete listo: ir a mi selección <ArrowRight size={16} /></button>
              )}
            </div>
          )}
        </div>
      )}
      <div className="cl-cats">
        <button type="button" className={!cat ? "activo" : ""} onClick={() => elegirCategoria("")}>Todos</button>
        {combos.length > 0 && <button type="button" className={cat === "COMBOS" ? "activo" : ""} onClick={() => elegirCategoria("COMBOS")}><Gift size={18} />Combos</button>}
        {cats.map((c) => (
          <button type="button" key={c.idTipo} className={String(cat) === String(c.idTipo) ? "activo" : ""} onClick={() => elegirCategoria(c.idTipo)}>{(() => { const Icono = iconoCategoria(c.nombre); return <Icono size={18} />; })()}{capitalizarNombre(c.nombre)}</button>
        ))}
      </div>
      <div id="evx-resultados-catalogo" className="evx-resultados-catalogo" aria-live="polite">
        <strong>{lista === null ? "Cargando servicios…" : `${filtrados.length} servicios · ${combosVisibles.length} combos`}</strong>
        {orden && <small>{({menor:"Precio: menor a mayor", mayor:"Precio: mayor a menor", mejor:"Mejor calificados"})[orden]}</small>}
        {filtrosActivos && <button type="button" className="cl-link" onClick={() => {
          setOrden(""); setOrdenCombos("recientes"); setCiudadFiltro(""); setPrecioMax(""); setSoloFav(false); setQ("");
          setFiltrosBorrador({orden:"", ciudad:"", precio:"", favoritos:false});
        }}>Quitar filtros activos</button>}
      </div>
      {combos.length > 0 && (cat === "" || cat === "COMBOS" || combosVisibles.length > 0) && (
        <div className="cl-combos">
          <div className="cl-combos-cab">
            <strong><Gift size={18} /> Combos disponibles ({combosVisibles.length})</strong>
            <span className="cl-combos-acciones">
              <label className="cmb-orden">Ordenar por:
                <select value={["menor", "mayor"].includes(orden) ? orden : ordenCombos} onChange={(e) => { const v = e.target.value; setOrdenCombos(v); setOrden(["menor", "mayor"].includes(v) ? v : ""); setFiltrosBorrador(f => ({...f, orden: ["menor", "mayor"].includes(v) ? v : ""})); }}>
                  {Object.entries(ORDENES_COMBO).map(([v, t]) => <option key={v} value={v}>{t}</option>)}
                </select>
              </label>
              {cat === "" && combosVisibles.length > 3 && (
                <button type="button" className="cl-combos-todos" onClick={() => elegirCategoria("COMBOS")}>Ver todos los combos <ArrowRight size={15} /></button>
              )}
            </span>
          </div>
          {combosVisibles.length === 0 ? <p className="cl-vacio">No hay combos que coincidan con tu búsqueda.</p> : (
            <div className="cmb-lista">
              {(cat || filtrosActivos ? combosVisibles : combosVisibles.slice(0, 3)).map((c) => (
                <TarjetaComboCliente key={c.idCombo} c={c} onVer={setComboAbierto} />
              ))}
            </div>
          )}
        </div>
      )}
      {cat === "COMBOS" ? null : lista === null ? <Cargando /> : filtrados.length === 0 ? <p className="cl-vacio">{combosVisibles.length ? "No hay servicios individuales para estos filtros. Consulta los combos disponibles." : "No hay servicios publicados que coincidan con tu búsqueda. Prueba otra categoría o limpia los filtros."}</p> : (
        <div className="cl-servicios-grid">
          {filtrados.map((s) => (
            <article className="cl-servicio-card" key={s.idServicio}>
              <div className="cl-servicio-img">
                {s.imagenUrl ? <img src={urlImagen(s.imagenUrl)} alt={capitalizarNombre(s.nombre)} loading="lazy" /> : <span>🎉</span>}
                <button type="button" className="cl-corazon" aria-label="Favorito" aria-pressed={favoritos.includes(s.idServicio)} onClick={() => alternarFav(s.idServicio)}>
                  <Heart size={15} fill={favoritos.includes(s.idServicio) ? "currentColor" : "none"} />
                </button>
              </div>
              <h4>{capitalizarNombre(s.nombre)}</h4>
              <small className="cl-prov">{s.proveedor}</small>
              {s.ciudad && <small className="cl-ciudad"><MapPin size={13} /> {s.ciudad}{s.departamento ? `, ${s.departamento}` : ""}</small>}
              {s.calificacion ? <span className="cl-estrella"><Star size={13} fill="currentColor" /> {Number(s.calificacion).toFixed(1)} ({s.resenas} {Number(s.resenas) === 1 ? "reseña" : "reseñas"})</span> : <span className="cl-estrella sin">Sin reseñas</span>}
              <div className="cl-precio-fila">
                <span>Desde <b>{moneda(s.precio)}</b></span>
              </div>
              <button type="button" className="cl-btn-ver" onClick={() => setDetalle(s)}>Ver detalle <ArrowRight size={14} /></button>
            </article>
          ))}
        </div>
      )}
    </section>
  );
}

function DetalleServicio({ s, volver, agregar, yaEsta }) {
  const [media, setMedia] = useState([]);
  const [foto, setFoto] = useState(s.imagenUrl || "");
  useEffect(() => { reservasPrivadasApi.media(s.idServicio).then(setMedia).catch(() => setMedia([])); }, [s.idServicio]);
  const fotos = [s.imagenUrl, ...media.filter((x) => x.tipo === "FOTO").map((m) => m.url)].filter(Boolean);
  const videos = media.filter((x) => x.tipo === "VIDEO");
  const [pctAnticipo, setPctAnticipo] = useState(50);
  useEffect(() => { pagosApi.estado().then((e) => setPctAnticipo(Number(e.anticipoPorcentaje ?? 50))).catch(() => {}); }, []);
  const anticipo = `${pctAnticipo} %`;
  const [dias, setDias] = useState(null);
  useEffect(() => {
    serviciosApi.disponibilidad(s.idServicio)
      .then((d) => setDias({ libres: d.habilitadas || [], ocupadas: d.bloqueadas || [] }))
      .catch(() => setDias({ libres: [], ocupadas: [] }));
  }, [s.idServicio]);
  const porMes = (lista) => {
    const grupos = new Map();
    lista.forEach((f) => {
      const [a, m, d] = String(f).slice(0, 10).split("-").map(Number);
      const clave = new Date(a, m - 1, 1).toLocaleDateString("es-CO", { month: "long", year: "numeric" });
      if (!grupos.has(clave)) grupos.set(clave, []);
      grupos.get(clave).push(d);
    });
    return [...grupos.entries()];
  };
  return (
    <section className="cl-pagina">
      <button type="button" className="cl-volver" onClick={volver}><ArrowLeft size={18} /> Detalle del servicio</button>
      <div className="cl-detalle">
        <div>
          <div className="cl-detalle-img">{foto ? <img src={urlImagen(foto)} alt={capitalizarNombre(s.nombre)} /> : <span>🎉</span>}</div>
          {fotos.length > 1 && (
            <div className="cl-miniaturas">{fotos.slice(0, 5).map((f) => (
              <button type="button" key={f} onClick={() => setFoto(f)} className={f === foto ? "activo" : ""}><img src={urlImagen(f)} alt="" /></button>
            ))}</div>
          )}
          {videos.length > 0 && (
            <div className="cl-videos">
              {videos.map((v) => <video key={v.idMedia} src={urlImagen(v.url)} controls preload="metadata" title={v.descripcion || "Video del servicio"} />)}
            </div>
          )}
        </div>
        <div className="cl-detalle-info">
          <h2>{capitalizarNombre(s.nombre)}</h2>
          <p className="cl-prox"><CalendarDays size={13} /> {s.proximaFecha ? `Próxima fecha libre: ${fecha(s.proximaFecha)}` : "Sin fechas publicadas"}</p>
          <p className="cl-prov">{s.proveedor} {s.calificacion ? <span className="cl-estrella"><Star size={13} fill="currentColor" /> {Number(s.calificacion).toFixed(1)} ({s.resenas} {Number(s.resenas) === 1 ? "reseña" : "reseñas"})</span> : null}</p>
          <p className="cl-precio-grande">Desde <b>{moneda(s.precio)}</b></p>
          {s.descripcion && <p>{s.descripcion}</p>}
          <h4>Incluye</h4>
          <ul className="cl-incluye">
            {(s.incluye || "").split("\n").map((l) => l.trim()).filter(Boolean).map((l) => (
              <li key={l}><Check size={14} /> {l}</li>
            ))}
            <li><Check size={14} /> Categoría: {s.categoria}</li>
            {s.capacidad ? <li><Check size={14} /> Capacidad: {s.capacidad} personas</li> : null}
            {s.ubicacion ? <li><MapPin size={14} /> {s.ubicacion}</li> : null}
            <li><Check size={14} /> Pago en 2 partes: anticipo {anticipo} y el resto antes del evento</li>
          </ul>
          <div className="cl-fechas">
            <h4><CalendarDays size={15} /> Fechas disponibles</h4>
            {dias === null ? <small>Cargando fechas…</small> : dias.libres.length === 0 ? (
              <p className="cl-fechas-vacio">El proveedor aún no ha publicado fechas disponibles para este servicio.</p>
            ) : (
              porMes(dias.libres).map(([mes, lista]) => (
                <div className="cl-fechas-mes" key={mes}>
                  <strong>{mes}</strong>
                  <div className="cl-fechas-dias">{lista.map((d) => <span key={d} className="cl-dia libre">{d}</span>)}</div>
                </div>
              ))
            )}
            {dias && dias.ocupadas.length > 0 && (
              <small className="cl-fechas-ocupadas">
                Ya reservadas: {dias.ocupadas.map((f) => new Date(`${String(f).slice(0, 10)}T00:00:00`).toLocaleDateString("es-CO", { day: "numeric", month: "short" })).join(", ")}
              </small>
            )}
            <small className="cl-fechas-nota">Elige para tu evento una de estas fechas. El proveedor confirma la reserva.</small>
          </div>
          <button type="button" className="cl-btn-oro" disabled={yaEsta} onClick={() => agregar(s)}>
            {yaEsta ? "Ya está en tu selección" : <>Agregar a mi selección <ShoppingCart size={16} /></>}
          </button>
        </div>
      </div>
    </section>
  );
}

/* ---------------- 4. Mi selección ---------------- */
const precioDe = (s) => Number(s.precio) * (1 - (Number(s.descuentoPct) || 0) / 100);
const cantidadDe = (s) => (s.tipoCobro && s.tipoCobro !== "EVENTO" ? Math.max(1, Number(s.cantidad) || 1) : 1);

export function Seleccion({ seleccion, cambiarCantidad, quitar, vaciar, irA, idPlantilla }) {
  const { eventos, cargar } = useEventos();
  const [asignando, setAsignando] = useState(false);
  const [idEvento, setIdEvento] = useState("");
  const [creando, setCreando] = useState(false);
  const [aviso, setAviso] = useState(null);
  const [enviando, setEnviando] = useState(false);
  const total = seleccion.reduce((a, s) => a + precioDe(s) * cantidadDe(s), 0);
  const [pctAnt, setPctAnt] = useState(50);
  useEffect(() => { pagosApi.estado().then((e) => setPctAnt(Number(e.anticipoPorcentaje ?? 50))).catch(() => {}); }, []);

  const [disp, setDisp] = useState({ clave: "", mapa: {} });
  const diaEvento = String((eventos || []).find((e) => String(e.idEvento) === String(idEvento))?.fecha || "").slice(0, 10);
  const claveDisp = `${diaEvento}|${seleccion.map((s) => s.idServicio).join(",")}`;
  useEffect(() => {
    if (!diaEvento) return undefined;
    let vigente = true;
    Promise.all(seleccion.map((s) => serviciosApi.disponibilidad(s.idServicio).then((r) => [s.idServicio, r]).catch(() => [s.idServicio, null]))).then((rs) => {
      if (!vigente) return;
      const p = {};
      rs.forEach(([id, r]) => {
        if (!r) return;
        if ((r.bloqueadas || []).includes(diaEvento)) p[id] = `Ya tiene una reserva que ocupa el ${fecha(diaEvento)}`;
        else if (!(r.habilitadas || []).includes(diaEvento)) p[id] = `No está disponible el ${fecha(diaEvento)}`;
      });
      setDisp({ clave: claveDisp, mapa: p });
    });
    return () => { vigente = false; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [claveDisp]);
  const problemas = disp.clave === claveDisp && diaEvento ? disp.mapa : {};

  const asignar = async () => {
    if (!idEvento) { setAviso({ tipo: "error", texto: "Selecciona un evento." }); return; }
    if (Object.keys(problemas).length > 0) { setAviso({ tipo: "error", texto: "Quita o cambia los servicios que no están disponibles en la fecha de tu evento." }); return; }
    setEnviando(true);
    try {
      await solicitudesServicioApi.crear({ idEvento: Number(idEvento), idPlantilla: idPlantilla ? Number(idPlantilla) : null, items: seleccion.map((s) => ({ idServicio: s.idServicio, cantidad: cantidadDe(s), ...(s.idCombo ? { idCombo: s.idCombo } : {}) })) });
      vaciar(); irA("reservas");
    } catch (e) { setAviso({ tipo: "error", texto: e.message }); }
    finally { setEnviando(false); }
  };

  return (
    <section className="cl-pagina">
      <header className="cl-encabezado cl-enc-icono"><span className="cl-enc-badge"><Bookmark size={26} /></span><div><h2>Mi selección de servicios</h2><p>Servicios elegidos para tu evento</p></div></header>
      <Aviso aviso={aviso} />
      {seleccion.length === 0 ? (
        <div className="cl-vacio-ilustrado">
          <svg viewBox="0 0 200 170" width="220" height="187" aria-hidden="true">
            <path d="M28 160a72 72 0 0 1 144 0z" fill="#e6d3f7" />
            <ellipse cx="100" cy="162" rx="78" ry="7" fill="#d9c3f0" />
            <path d="M58 70h84l8 80a8 8 0 0 1-8 9H58a8 8 0 0 1-8-9z" fill="#7a35b8" />
            <path d="M58 70h84l8 80a8 8 0 0 1-8 9H58a8 8 0 0 1-8-9z" fill="url(#cl-brillo)" opacity=".35" />
            <path d="M78 74V58a22 22 0 0 1 44 0v16" fill="none" stroke="#4f2480" strokeWidth="9" strokeLinecap="round" />
            <path d="M100 96l6.5 13.4 14.6 2.1-10.6 10.3 2.5 14.6L100 129.6l-13 6.8 2.5-14.6-10.6-10.3 14.6-2.1z" fill="#fff" />
            <path d="M40 40l4 9 9 4-9 4-4 9-4-9-9-4 9-4z" fill="#d9b45a" />
            <path d="M162 28l3 7 7 3-7 3-3 7-3-7-7-3 7-3z" fill="#d9b45a" />
            <defs><linearGradient id="cl-brillo" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stopColor="#fff" /><stop offset="1" stopColor="#7a35b8" stopOpacity="0" /></linearGradient></defs>
          </svg>
          <h3>Aún no has seleccionado servicios</h3>
          <p>Explora nuestros servicios y guarda tus favoritos.</p>
          <button type="button" className="cl-btn-morado" onClick={() => irA("catalogo")}>Explorar servicios <ArrowRight size={16} /></button>
        </div>
      ) : (
        <div className="cl-seleccion">
          <div className="cl-tarjeta">
            {seleccion.map((s) => (
              <div className="cl-sel-fila" key={s.idServicio}>
                <div className="cl-mini">{s.imagenUrl ? <img src={urlImagen(s.imagenUrl)} alt="" /> : "🎉"}</div>
                <div className="cl-sel-nombre"><strong>{capitalizarNombre(s.nombre)}</strong><small>{s.proveedor}</small>{problemas[s.idServicio] && <small className="cl-no-disp">{problemas[s.idServicio]}</small>}{s.idCombo && <small className="cl-etiqueta-combo">Combo «{s.nombreCombo}»{Number(s.descuentoPct) > 0 ? ` (-${Number(s.descuentoPct)}%)` : ""}</small>}</div>
                <strong className="cl-sel-precio">{moneda(precioDe(s) * cantidadDe(s))}</strong>
                {s.tipoCobro && s.tipoCobro !== "EVENTO" ? (
                  <div className="cl-cant-bloque">
                    <small>{s.tipoCobro === "PERSONA" ? "Personas" : "Horas"}</small>
                  <div className="cl-cant">
                  <button type="button" aria-label="Menos" onClick={() => cambiarCantidad(s.idServicio, Math.max(1, Number(s.cantidad) - 1))}><Minus size={13} /></button>
                  <input inputMode="numeric" value={s.cantidad} onChange={(e) => { const v = filtrarDigitos(e.target.value, 4); cambiarCantidad(s.idServicio, v === "" ? "" : Math.max(1, Number(v))); }} onBlur={() => !s.cantidad && cambiarCantidad(s.idServicio, 1)} />
                  <button type="button" aria-label="Más" onClick={() => cambiarCantidad(s.idServicio, Number(s.cantidad || 0) + 1)}><Plus size={13} /></button>
                </div>
                  </div>
                ) : (
                  <span className="cl-uno-evento">1 por evento</span>
                )}
                <button type="button" className="cl-icono-mal" aria-label="Quitar" onClick={() => quitar(s.idServicio)}><Trash2 size={16} /></button>
              </div>
            ))}
          </div>
          <aside className="cl-tarjeta cl-resumen">
            <h3>Resumen</h3>
            <div><span>Subtotal</span><span>{moneda(total)}</span></div>
            <div><span>Impuestos (0%)</span><span>$ 0</span></div>
            <div className="total"><span>Total estimado</span><span>{moneda(total)}</span></div>
            <p className="cl-anticipo-nota"><Check size={14} /> Pagas en 2 partes: anticipo de <b>{moneda(total * pctAnt / 100)}</b> ({pctAnt} %) y el resto antes del evento.</p>
            {!asignando ? (
              <button type="button" className="cl-btn-oro" onClick={() => setAsignando(true)}>Asignar a un evento <ArrowRight size={15} /></button>
            ) : (
              <div className="cl-asignar">
                <label>Evento
                  <Selector value={idEvento} onChange={(e) => { setIdEvento(e.target.value); setAviso(null); }}>
                    <option value="">Selecciona…</option>
                    {(eventos || []).map((e) => <option key={e.idEvento} value={e.idEvento}>{e.nombre} · {fecha(e.fecha)}</option>)}
                  </Selector>
                </label>
                <button type="button" className="cl-link" onClick={() => setCreando(true)}>+ Crear nuevo evento</button>
                <button type="button" className="cl-btn-oro" disabled={enviando} onClick={asignar}>{enviando ? "Enviando…" : "Confirmar y reservar"}</button>
              </div>
            )}
            <button type="button" className="cl-btn-borde" onClick={() => irA("catalogo")}>Seguir explorando</button>
          </aside>
        </div>
      )}
      {creando && (
        <div className="cl-modal"><div className="cl-modal-caja">
          <NuevoEventoCliente onCancelar={() => setCreando(false)} onCreado={(n) => { setCreando(false); cargar().then(() => n?.idEvento && setIdEvento(String(n.idEvento))); }} />
        </div></div>
      )}
    </section>
  );
}

/* ---------------- 5. Mis eventos ---------------- */
export function MisEventos({ rol }) {
  return <EventosPage rol={rol} incrustado />;
}

/* ---------------- datos por evento (reservas) ---------------- */
function useReservas(eventos) {
  const [mapa, setMapa] = useState({});
  const [cargando, setCargando] = useState(false);
  const recargar = useCallback(async () => {
    if (!eventos || eventos.length === 0) { setMapa({}); return; }
    setCargando(true);
    const res = await Promise.all(eventos.map((e) => solicitudesServicioApi.deEvento(e.idEvento).then((d) => [e.idEvento, d]).catch(() => [e.idEvento, null])));
    const m = {}; res.forEach(([id, d]) => { m[id] = d; });
    setMapa(m); setCargando(false);
  }, [eventos]);
  useEffect(() => { const t = setTimeout(recargar, 0); return () => clearTimeout(t); }, [recargar]);
  return { mapa, cargando, recargar };
}
const filasDe = (d) => (Array.isArray(d) ? d : d?.solicitudes || d?.items || []);

/* ---------------- 6. Mis reservas ---------------- */
export function MisReservas() {
  const { eventos } = useEventos();
  const { mapa, cargando, recargar } = useReservas(eventos);
  const [filtro, setFiltro] = useState("");
  const [privada, setPrivada] = useState(null);
  const [pagandoReserva, setPagandoReserva] = useState(null);
  const [cancelando, setCancelando] = useState(null);
  const [aviso, setAviso] = useState(null);

  // Un bloque por evento (paquete): cada servicio aparece solo dentro del evento al que pertenece.
  const grupos = (eventos || []).filter((e) => !filtro || String(e.idEvento) === filtro)
    .map((e) => ({ idEvento: e.idEvento, nombre: e.nombre, filas: filasDe(mapa[e.idEvento]).map((s) => ({ ...s, evento: e.nombre })) }))
    .filter((g) => g.filas.length > 0);
  const filas = grupos.flatMap((g) => g.filas);

  const [pidiendoMotivo, setPidiendoMotivo] = useState(null);
  const [motivoTexto, setMotivoTexto] = useState("");
  const [cambiandoFecha, setCambiandoFecha] = useState(null);
  const [rechazandoCancelacion, setRechazandoCancelacion] = useState(null);
  const cancelar = (s) => { setMotivoTexto(""); setPidiendoMotivo(s); };
  const confirmarCancelacion = async () => {
    const s = pidiendoMotivo;
    const motivo = motivoTexto.trim();
    const aceptada = ["CONFIRMADA", "EN_EJECUCION"].includes(s.estado);
    if (aceptada && motivo.length < 10) return;
    setPidiendoMotivo(null);
    setCancelando(s.idSolicitud);
    try {
      if (aceptada) {
        await solicitudesServicioApi.solicitarCancelacion(s.idSolicitud, motivo);
        setAviso({ tipo: "ok", texto: "Solicitud de cancelación enviada. Te avisaremos cuando sea respondida." });
      } else {
        await solicitudesServicioApi.cancelar(s.idSolicitud, motivo || null);
        setAviso({ tipo: "ok", texto: "Reserva cancelada." });
      }
      recargar();
    }
    catch (e) { setAviso({ tipo: "error", texto: e.message }); } finally { setCancelando(null); }
  };
  const resolverCancelacion = async (s, accion, motivo = null) => {
    // Rechazar una cancelación exige explicar el motivo a la otra parte.
    if (accion !== "ACEPTAR" && motivo === null) { setRechazandoCancelacion(s); return false; }
    setCancelando(s.idSolicitud);
    try {
      await solicitudesServicioApi.resolverCancelacion(s.idSolicitud, accion, motivo);
      setAviso({ tipo: "ok", texto: accion === "ACEPTAR" ? "Cancelación aceptada." : "Cancelación rechazada." });
      recargar();
      return true;
    } catch (e) { setAviso({ tipo: "error", texto: e.message }); return false; } finally { setCancelando(null); }
  };
  const pedirCambioFecha = async (s, fecha, motivo) => {
    try {
      await solicitudesServicioApi.pedirCambioFecha(s.idSolicitud, fecha, motivo);
      setAviso({ tipo: "ok", texto: "Le enviamos tu solicitud de cambio de fecha al proveedor. Te avisaremos su respuesta." });
      recargar();
      return true;
    } catch (e) { setAviso({ tipo: "error", texto: e.message }); return false; }
  };

  return (
    <section className="cl-pagina">
      <header className="cl-encabezado cl-encabezado-fila">
        <div className="cl-banner-textos"><span className="cl-banner-icono"><Handshake size={34} strokeWidth={1.6} /></span><div><h2>Mis reservas</h2><p>Servicios contratados y su estado</p></div></div>
        <label className="cl-select">Evento:
          <Selector value={filtro} onChange={(e) => setFiltro(e.target.value)}>
            <option value="">Todos</option>
            {(eventos || []).map((e) => <option key={e.idEvento} value={e.idEvento}>{e.nombre}</option>)}
          </Selector>
        </label>
      </header>
      <Aviso aviso={aviso} />
      {cambiandoFecha && <ModalCambioFecha reserva={cambiandoFecha} onCerrar={() => setCambiandoFecha(null)} onEnviar={pedirCambioFecha} />}
      {rechazandoCancelacion && (
        <ModalMotivo
          titulo="Rechazar cancelación"
          texto={`Cuéntale a la otra parte por qué no aceptas la cancelación de «${rechazandoCancelacion.servicio}».`}
          placeholder="Razón del rechazo (mínimo 10 caracteres)"
          boton="Rechazar cancelación"
          onCerrar={() => setRechazandoCancelacion(null)}
          onEnviar={(motivo) => resolverCancelacion(rechazandoCancelacion, "RECHAZAR", motivo)}
        />
      )}
      {pidiendoMotivo && (
        <div className="eventrix-modal-overlay" role="presentation">
          <form className="eventrix-modal" role="dialog" aria-modal="true" onSubmit={(e) => { e.preventDefault(); confirmarCancelacion(); }}>
            <div className="eventrix-modal-icono"><X size={30} /></div>
            <h3>{["CONFIRMADA", "EN_EJECUCION"].includes(pidiendoMotivo.estado) ? "Solicitar cancelación" : "Cancelar reserva"}</h3>
            <p>{["CONFIRMADA", "EN_EJECUCION"].includes(pidiendoMotivo.estado)
              ? `«${pidiendoMotivo.servicio}» ya fue aceptado, así que la cancelación debe ser aprobada por el administrador o aceptada por la otra parte. Cuéntanos la razón.`
              : `¿Deseas cancelar «${pidiendoMotivo.servicio}»? Si quieres, cuéntanos el motivo.`}</p>
            <textarea value={motivoTexto} onChange={(e) => setMotivoTexto(e.target.value)} rows={4} maxLength={300} placeholder={["CONFIRMADA", "EN_EJECUCION"].includes(pidiendoMotivo.estado) ? "Razón de la cancelación (mínimo 10 caracteres)" : "Motivo de la cancelación (opcional)"} aria-label="Motivo de la cancelación" />
            <small className="evx-contador">{["CONFIRMADA", "EN_EJECUCION"].includes(pidiendoMotivo.estado) && motivoTexto.trim().length < 10 ? `Escribe al menos 10 caracteres (${motivoTexto.trim().length}/10)` : `${motivoTexto.length}/300`}</small>
            <div className="eventrix-modal-acciones">
              <button type="button" className="eventrix-modal-cancelar" onClick={() => setPidiendoMotivo(null)}>Volver</button>
              <button type="submit" className="reservas-modal-eliminar" disabled={["CONFIRMADA", "EN_EJECUCION"].includes(pidiendoMotivo.estado) && motivoTexto.trim().length < 10}>{["CONFIRMADA", "EN_EJECUCION"].includes(pidiendoMotivo.estado) ? "Enviar solicitud" : "Cancelar reserva"}</button>
            </div>
          </form>
        </div>
      )}
      {eventos === null || cargando ? <Cargando /> : filas.length === 0 ? <p className="cl-vacio">Aún no tienes reservas. Elige servicios y asígnalos a un evento.</p> : (
        <>
        {grupos.map((g) => (
        <div className="cl-tarjeta cl-lista cl-paquete" key={g.idEvento}>
          <div className="cl-fila-titulo">
            <h3>{g.nombre}</h3>
            <small>{g.filas.length} {g.filas.length === 1 ? "servicio" : "servicios"} · Total {moneda(g.filas.filter((x) => !["RECHAZADA", "CANCELADA"].includes(x.estado)).reduce((a, x) => a + Number(x.subtotal || 0), 0))}</small>
          </div>
          {g.filas.map((s) => (
            <div className="cl-fila" key={s.idSolicitud}>
              <div className="cl-mini">{s.imagenUrl ? <img src={urlImagen(s.imagenUrl)} alt="" /> : "🎉"}</div>
              <div className="cl-fila-texto">
                <strong>{s.servicio}</strong><small>Evento: {s.evento} · {s.proveedor}</small>
                {s.estado === "RECHAZADA" && s.motivo && <small>Motivo: {s.motivo}</small>}
                <AvisosReserva r={s} vista="cliente" estilo="cl" />
              </div>
              <Chip estado={s.estado} />
              <div className="cl-acciones">
                {["CONFIRMADA", "EN_EJECUCION", "FINALIZADA"].includes(s.estado) && <button type="button" className="cl-btn-borde pequeno" onClick={() => setPrivada(s)}>Chat y visitas</button>}
                {s.estado === "PENDIENTE" && <button type="button" className="cl-btn-borde pequeno" disabled={cancelando === s.idSolicitud} onClick={() => cancelar(s)}>Cancelar</button>}
                {["CONFIRMADA", "EN_EJECUCION"].includes(s.estado) && s.cancelacionEstado !== "SOLICITADA" && s.modificable !== false && <button type="button" className="cl-btn-borde pequeno" disabled={cancelando === s.idSolicitud} onClick={() => cancelar(s)}>Solicitar cancelación</button>}
                <BotonCambioFecha r={s} estilo="cl" onPedir={setCambiandoFecha} />
                {["CONFIRMADA", "EN_EJECUCION"].includes(s.estado) && s.cancelacionEstado === "SOLICITADA" && (
                  s.cancelacionPorRol && s.cancelacionPorRol !== "CLIENTE"
                    ? <>
                        <small>Cancelación solicitada por el {String(s.cancelacionPorRol).toLowerCase()}: {s.cancelacionMotivo}</small>
                        <button type="button" className="cl-btn-borde pequeno" disabled={cancelando === s.idSolicitud} onClick={() => resolverCancelacion(s, "ACEPTAR")}>Aceptar cancelación</button>
                        <button type="button" className="cl-btn-borde pequeno" disabled={cancelando === s.idSolicitud} onClick={() => resolverCancelacion(s, "RECHAZAR")}>Rechazar</button>
                      </>
                    : <small>Cancelación solicitada. Esperando respuesta…</small>
                )}
              </div>
            </div>
          ))}
        </div>
        ))}
        </>
      )}
      {privada && <ReservaPrivada solicitud={privada} rol="CLIENTE" onCerrar={() => setPrivada(null)} onPagar={() => { setPagandoReserva(privada); setPrivada(null); }} />}
      {pagandoReserva && <Pagos solicitud={pagandoReserva} rol="CLIENTE" onCerrar={() => setPagandoReserva(null)} onActualizar={recargar} />}
    </section>
  );
}

/* ---------------- 7. Mis pagos ---------------- */
export function MisPagos() {
  const { eventos } = useEventos();
  const { mapa, cargando, recargar } = useReservas(eventos);
  const [idEvento, setIdEvento] = useState("");
  const [pagando, setPagando] = useState(null);
  const [comprobantes, setComprobantes] = useState(null);
  const conSaldo = (eventos || []).find((e) => filasDe(mapa[e.idEvento]).some((s) => !["RECHAZADA", "CANCELADA"].includes(s.estado) && Number(s.saldo) > 0));
  const id = idEvento || (conSaldo ? String(conSaldo.idEvento) : eventos && eventos[0] ? String(eventos[0].idEvento) : "");
  const filas = filasDe(mapa[id]).filter((s) => !["RECHAZADA", "CANCELADA"].includes(s.estado));
  const total = filas.reduce((a, s) => a + Number(s.subtotal), 0);
  const pagado = filas.reduce((a, s) => a + Number(s.pagado), 0);
  const saldo = Math.max(0, total - pagado);
  const pct = total > 0 ? Math.min(100, Math.round((pagado / total) * 100)) : 0;
  const [verTodos, setVerTodos] = useState(false);
  const [pend, setPend] = useState(null);
  const [elegidos, setElegidos] = useState([]);
  const [medio, setMedio] = useState("TARJETA");
  const [enviando, setEnviando] = useState(false);
  const [avisoPago, setAvisoPago] = useState(null);

  useEffect(() => {
    if (!id) return undefined;
    let vivo = true;
    pagosApi.pendientesDeEvento(id)
      .then((r) => { if (vivo) { setPend(r); setElegidos((r?.items || []).filter((i) => i.puedePagar).map((i) => i.idSolicitud)); } })
      .catch(() => { if (vivo) setPend({ items: [] }); });
    return () => { vivo = false; };
  }, [id, mapa]);
  const items = pend?.items || [];
  const totalElegido = items.filter((i) => elegidos.includes(i.idSolicitud)).reduce((a, i) => a + Number(i.siguientePago), 0);
  const alternar = (idS) => setElegidos((a) => (a.includes(idS) ? a.filter((x) => x !== idS) : [...a, idS]));
  const pagarSeleccion = async () => {
    setEnviando(true); setAvisoPago(null);
    try {
      const r = await pagosApi.checkoutGrupo(elegidos, medio);
      if (r?.url) window.location.href = r.url; else setAvisoPago({ tipo: "error", texto: "No se pudo abrir la pantalla de pago." });
    } catch (e) { setAvisoPago({ tipo: "error", texto: e.message }); } finally { setEnviando(false); }
  };

  const verComprobantes = async () => {
    const todos = await Promise.all(filas.map((s) => pagosApi.listar(s.idSolicitud).then((r) => (r?.pagos || []).map((p) => ({ ...p, servicio: s.servicio }))).catch(() => [])));
    setComprobantes(todos.flat());
  };

  // El historial se muestra junto al resumen sin tener que pulsar nada.
  useEffect(() => {
    if (!id || cargando) return undefined;
    let vivo = true;
    const lista = filasDe(mapa[id]).filter((s) => !["RECHAZADA", "CANCELADA"].includes(s.estado));
    Promise.all(lista.map((s) => pagosApi.listar(s.idSolicitud).then((r) => (r?.pagos || []).map((p) => ({ ...p, servicio: s.servicio }))).catch(() => [])))
      .then((todos) => { if (vivo) setComprobantes(todos.flat()); });
    return () => { vivo = false; };
  }, [id, cargando, mapa]);

  // Al volver de la pantalla de pago, se consulta el resultado (el webhook puede tardar unos segundos).
  useEffect(() => { pagosApi.sincronizar().then((r) => { if (r?.confirmados > 0) recargar(); }).catch(() => {}); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  return (
    <section className="cl-pagina">
      <header className="cl-encabezado cl-encabezado-fila">
        <div className="cl-banner-textos"><span className="cl-banner-icono"><CreditCard size={34} strokeWidth={1.6} /></span><div><h2>Mis pagos</h2><p>Consulta tus abonos y saldo por evento</p></div></div>
        <label className="cl-select">Evento:
          <Selector value={id} onChange={(e) => { setIdEvento(e.target.value); setComprobantes(null); }}>
            {(eventos || []).map((e) => <option key={e.idEvento} value={e.idEvento}>{e.nombre}</option>)}
          </Selector>
        </label>
      </header>
      {eventos === null || cargando ? <Cargando /> : !id ? <p className="cl-vacio">Crea un evento para ver tus pagos.</p> : (
        <div className="cl-pagos-grid">
        <div className="cl-tarjeta cl-pagos">
          <div className="cl-dona" style={{ background: `conic-gradient(#6d1f93 ${pct * 3.6}deg, #ead3f5 0deg)` }}><div><strong>{pct}%</strong><small>Pagado</small></div></div>
          <dl>
            <div><dt>Total del evento</dt><dd>{moneda(total)}</dd></div>
            <div><dt>Pagado (aprobado)</dt><dd className="verde">{moneda(pagado)}</dd></div>
            <div><dt>Saldo pendiente</dt><dd className="morado">{moneda(saldo)}</dd></div>
          </dl>
          <div className="cl-pagos-acc">
            {items.length > 0 ? (
              <>
                <p className="cl-nota">Elige los servicios que quieres pagar ahora. Haces un solo pago y EVENTRIX lo reparte entre los proveedores.</p>
                <ul className="cl-seleccion-pago">
                  {items.map((i) => (
                    <li key={i.idSolicitud}>
                      <label>
                        <input type="checkbox" disabled={!i.puedePagar} checked={elegidos.includes(i.idSolicitud)} onChange={() => alternar(i.idSolicitud)} />
                        <span><strong>{i.servicio}</strong> <small>{i.proveedor} · {i.etapa === "ANTICIPO" ? `Anticipo ${pend?.anticipoPorcentaje ?? 50} %` : "Saldo restante"}</small>
                          {!i.puedePagar && i.motivo && <small className="cl-nota"> — {i.motivo}</small>}</span>
                        <b>{moneda(i.siguientePago)}</b>
                      </label>
                    </li>
                  ))}
                </ul>
                <label className="cl-select">Medio de pago:
                  <Selector value={medio} onChange={(e) => setMedio(e.target.value)}>
                    <option value="TARJETA">Tarjeta</option>
                    <option value="TRANSFERENCIA">Transferencia bancaria</option>
                  </Selector>
                </label>
                {avisoPago && <Aviso aviso={avisoPago} />}
                <button type="button" className="cl-btn-oro" disabled={enviando || elegidos.length === 0} onClick={pagarSeleccion}>
                  {enviando ? "Abriendo pago…" : `Pagar ${elegidos.length} ${elegidos.length === 1 ? "servicio" : "servicios"} · ${moneda(totalElegido)}`}
                </button>
              </>
            ) : <p className="cl-nota">{saldo > 0 ? "Tus servicios aún no están listos para pago." : "No tienes saldo pendiente."}</p>}
            <button type="button" className="cl-btn-borde" onClick={verComprobantes}>Actualizar historial</button>
          </div>
        </div>
        <div className="cl-tarjeta cl-historial">
          <div className="cl-fila-titulo">
            <h3>Historial de pagos</h3>
            {comprobantes && comprobantes.length > 3 && (
              <button type="button" className="cl-link" onClick={() => setVerTodos(!verTodos)}>{verTodos ? "Ver menos" : "Ver todos"} <ArrowRight size={14} /></button>
            )}
          </div>
          {comprobantes === null ? <Cargando /> : comprobantes.length === 0 ? <p className="cl-vacio">Aún no has realizado pagos.</p> : (verTodos ? comprobantes : comprobantes.slice(0, 3)).map((p) => (
            <div className="cl-fila" key={p.idPago}>
              <span className="cl-fecha-caja"><b>{diaMes(p.fechaConfirmacion || p.fechaCreacion)[0]}</b><small>{diaMes(p.fechaConfirmacion || p.fechaCreacion)[1]}</small></span>
              <div className="cl-fila-texto"><strong>{p.servicio}</strong><small>{p.medio === "TRANSFERENCIA" ? "Transferencia" : "Pago con tarjeta"}</small></div>
              <strong className="cl-fila-monto">{moneda(p.monto)}</strong>
              <span className={`cl-chip ${p.estado === "CONFIRMADO" ? "verde" : p.estado === "RECHAZADO" ? "rojo" : "amarillo"}`}>{p.estado === "CONFIRMADO" ? "Exitoso" : p.estado === "RECHAZADO" ? "No completado" : "En proceso"}</span>
            </div>
          ))}
        </div>
        </div>
      )}
      {pagando && <Pagos solicitud={pagando} rol="CLIENTE" onCerrar={() => setPagando(null)} onActualizar={recargar} />}
    </section>
  );
}

/* ---------------- 8. Facturas ---------------- */
export function Facturas() {
  const [docs, setDocs] = useState(null);
  const [aviso, setAviso] = useState(null);
  useEffect(() => { documentosApi.listar().then(setDocs).catch((e) => { setDocs([]); setAviso({ tipo: "error", texto: e.message }); }); }, []);
  const bajar = async (d) => { try { await documentosApi.descargar(d.idSolicitud, null, d.numero, d.idGrupo); } catch (e) { setAviso({ tipo: "error", texto: e.message }); } };
  return (
    <section className="cl-pagina">
      <header className="cl-encabezado cl-encabezado-fila">
        <div className="cl-enc-icono"><span className="cl-enc-badge"><FileText size={26} /></span><div><h2>Facturas</h2><p>Consulta y descarga tus facturas</p></div></div>
        {docs && docs.length > 0 && (
          <button type="button" className="cl-btn-morado" onClick={async () => { if (docs.length > 1) setAviso({ tipo: "info", texto: `Descargando ${docs.length} facturas. Si el navegador lo pide, presiona «Permitir».` }); for (const d of docs) { await bajar(d); } }}><Download size={16} /> Descargar todas</button>
        )}
      </header>
      <Aviso aviso={aviso} />
      {docs === null ? <Cargando /> : docs.length === 0 ? <p className="cl-vacio">Aún no tienes facturas.</p> : (
        <div className="cl-tarjeta cl-tabla-wrap">
          <table className="cl-tabla">
            <thead><tr><th>N° Factura</th><th>Evento</th><th>Fecha</th><th>Valor</th><th>Estado</th><th>Acciones</th></tr></thead>
            <tbody>{docs.map((d) => (
              <tr key={d.idGrupo ? `g${d.idGrupo}` : d.idSolicitud}>
                <td>{d.numero}</td><td>{d.evento}</td><td>{fecha(d.fecha)}</td><td>{moneda(d.valor)}</td>
                <td><span className={`cl-chip ${d.estado === "Pagada" ? "verde" : "amarillo"}`}>{d.estado}</span></td>
                <td><button type="button" className="cl-icono" aria-label={`Descargar ${d.numero}`} onClick={() => bajar(d)}><Download size={17} /></button></td>
              </tr>))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

function capitalizarNombre(valor) {
    if (typeof valor !== "string") return valor;
    
    const tildes = {
        fotografia: "fotografía",
        fotografias: "fotografías",
        decoracion: "decoración",
        musica: "música",
        organizacion: "organización",
        animacion: "animación",
        salon: "salón",
        alimentacion: "alimentación",
        iluminacion: "iluminación",
        peluqueria: "peluquería",
        reposteria: "repostería",
        recreacion: "recreación",
        celebracion: "celebración",
        confiteria: "confitería",
        coordinacion: "coordinación",
        planeacion: "planeación",
        recepcion: "recepción",
        produccion: "producción",
        filmacion: "filmación",
        edicion: "edición",
        sesion: "sesión",
        tematica: "temática",
        basico: "básico",
        basica: "básica",
        clasico: "clásico",
        clasica: "clásica",
        romantico: "romántico",
        romantica: "romántica",
        personalizado: "personalizado",
        atencion: "atención",
        gastronomia: "gastronomía",
        pasteleria: "pastelería"
    };

    const texto = valor.trim().replace(
        /\p{L}+/gu,
        palabra => {
            const corregida = tildes[palabra.toLowerCase()];
            if (!corregida) return palabra;
            if (palabra === palabra.toUpperCase()) {
                return corregida.toUpperCase();
            }
            return palabra[0] === palabra[0].toUpperCase()
                ? corregida[0].toUpperCase() + corregida.slice(1)
                : corregida;
        }
    );

    return texto.charAt(0).toLocaleUpperCase("es-CO") + texto.slice(1);
}

