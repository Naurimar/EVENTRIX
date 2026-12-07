import { useState } from "react";
import {
  Boxes, Check, ChevronLeft, ChevronRight, Eye, Gift, Heart, Home, ListChecks, Pencil,
  Receipt, ShieldCheck, Sparkles, Trash2, Layers,
} from "lucide-react";
import { moneda, urlImagen } from "../pages/servicios/utilidades";
import { categoriasDeCombo, fotoDeCombo, fotosDeCombo, incluyeDeCombo } from "../utils/combos";

function Miniatura({ s }) {
  return s.imagenUrl
    ? <img src={urlImagen(s.imagenUrl)} alt={s.nombre} loading="lazy" />
    : <i className="cmb-mini-vacia"><Sparkles size={16} /></i>;
}

function Portada({ c, children }) {
  const foto = fotoDeCombo(c);
  const pct = Number(c.descuentoPct) || 0;
  return (
    <div className="cmb-portada">
      {foto ? <img src={urlImagen(foto)} alt={c.nombre} loading="lazy" /> : <span className="cmb-sinfoto"><Gift size={44} /></span>}
      {pct > 0 && <span className="cmb-pct">-{pct}%</span>}
      {children}
    </div>
  );
}

function Precio({ c }) {
  const pct = Number(c.descuentoPct) || 0;
  return (
    <div className="cmb-precio">
      {pct > 0 && <s>{moneda(c.precioBase)}</s>}
      <strong>{moneda(c.precioFinal)}</strong>
    </div>
  );
}

/* Tarjeta del combo en «Mis combos» (vista del proveedor). */
export function TarjetaComboProveedor({ c, onVer, onEditar, onEliminar }) {
  const extra = c.servicios.length - 3;
  return (
    <article className="cmb-card">
      <Portada c={c} />
      <div className="cmb-cuerpo">
        <h3><Boxes size={18} /> {c.nombre}</h3>
        <div className="cmb-minis">
          {c.servicios.slice(0, 3).map((s) => <Miniatura key={s.idServicio} s={s} />)}
          {extra > 0 && <span className="cmb-mas">+{extra}</span>}
        </div>
        {c.descripcion && <p className="cmb-desc">{c.descripcion}</p>}
        <Precio c={c} />
        <div className="cmb-botones">
          <button type="button" className="cmb-btn" onClick={() => onVer(c)}><Eye size={15} /> Ver</button>
          <button type="button" className="cmb-btn" onClick={() => onEditar(c)}><Pencil size={15} /> Editar</button>
          <button type="button" className="cmb-btn mal" onClick={() => onEliminar(c)}><Trash2 size={15} /> Eliminar</button>
        </div>
      </div>
    </article>
  );
}

/* Tarjeta del combo en el catálogo del cliente. */
export function TarjetaComboCliente({ c, onVer, activa }) {
  return (
    <article className={`cmb-card cliente${activa ? " activa" : ""}`}>
      <Portada c={c} />
      <div className="cmb-cuerpo">
        <h3>{c.nombre}</h3>
        <Precio c={c} />
        <button type="button" className="cmb-ver" onClick={() => onVer(c)}>Ver detalles <ChevronRight size={16} /></button>
      </div>
    </article>
  );
}

/* Página de detalle completa del combo (cliente y proveedor). */
export function DetalleCombo({
  c, modo = "cliente", yaEsta = false, choca = false, favorito = false, relacionados = [],
  onVolver, onAgregar, onFavorito, onAbrir, onEditar, onEliminar,
}) {
  const [indice, setIndice] = useState(0);
  const fotos = fotosDeCombo(c);
  const pct = Number(c.descuentoPct) || 0;
  const base = Number(c.precioBase) || 0;
  const final = Number(c.precioFinal) || 0;
  const categorias = categoriasDeCombo(c);
  const actual = fotos.length ? fotos[((indice % fotos.length) + fotos.length) % fotos.length] : null;
  const mover = (d) => setIndice((i) => (fotos.length ? (i + d + fotos.length) % fotos.length : 0));

  return (
    <section className="cmb-detalle-pagina">
      <nav className="cmb-migas" aria-label="Ruta">
        <button type="button" onClick={onVolver}><Home size={14} /> {modo === "cliente" ? "Servicios" : "Mis combos"}</button>
        {modo === "cliente" && <><ChevronRight size={14} /><button type="button" onClick={onVolver}>Combos</button></>}
        <ChevronRight size={14} /><span>{c.nombre}</span>
      </nav>

      <div className="cmb-det-top">
        <div className="cmb-galeria">
          <div className="cmb-galeria-principal">
            {actual ? <img src={urlImagen(actual)} alt={c.nombre} /> : <span className="cmb-sinfoto"><Gift size={56} /></span>}
            {pct > 0 && <span className="cmb-pct">-{pct}%</span>}
            {fotos.length > 1 && (
              <>
                <button type="button" className="cmb-flecha izq" aria-label="Anterior" onClick={() => mover(-1)}><ChevronLeft size={18} /></button>
                <button type="button" className="cmb-flecha der" aria-label="Siguiente" onClick={() => mover(1)}><ChevronRight size={18} /></button>
              </>
            )}
          </div>
          {fotos.length > 1 && (
            <div className="cmb-galeria-minis">
              {fotos.slice(0, 4).map((f, i) => (
                <button type="button" key={`${f}-${i}`} className={i === indice ? "activa" : ""} onClick={() => setIndice(i)} aria-label={`Imagen ${i + 1}`}>
                  <img src={urlImagen(f)} alt="" loading="lazy" />
                </button>
              ))}
              {fotos.length > 4 && <span className="cmb-mas">+{fotos.length - 4}</span>}
            </div>
          )}
        </div>

        <div className="cmb-det-info">
          <h2>{c.nombre}</h2>
          {c.proveedor && (
            <p className="cmb-det-prov">Por <strong>{c.proveedor}</strong>{c.ciudad ? ` · ${c.ciudad}` : ""}
              <span className="cmb-verificado"><ShieldCheck size={14} /> Proveedor verificado</span></p>
          )}
          <div className="cmb-cats">
            {categorias.map((k) => <span key={k}><Check size={12} /> {k}</span>)}
          </div>
          {c.descripcion && <p className="cmb-desc">{c.descripcion}</p>}
        </div>

        <aside className="cmb-caja-precio">
          {pct > 0 && <><small>Total sin descuento</small><s>{moneda(base)}</s></>}
          <small>{pct > 0 ? `Total con descuento (-${pct}%)` : "Total del combo"}</small>
          <strong>{moneda(final)}</strong>
          {modo === "cliente" ? (
            <>
              <button type="button" className="cmb-agregar" disabled={yaEsta || choca} onClick={() => onAgregar(c)}>
                {yaEsta ? "Combo en tu selección" : choca ? "Ya elegiste uno de sus servicios" : "Agregar combo"}
              </button>
              <button type="button" className={`cmb-guardar${favorito ? " activo" : ""}`} aria-pressed={favorito} onClick={() => onFavorito(c.idCombo)}>
                <Heart size={15} /> {favorito ? "Guardado en favoritos" : "Guardar en favoritos"}
              </button>
            </>
          ) : (
            <>
              <button type="button" className="cmb-agregar" onClick={() => onEditar(c)}><Pencil size={15} /> Editar combo</button>
              <button type="button" className="cmb-guardar mal" onClick={() => onEliminar(c)}><Trash2 size={15} /> Eliminar combo</button>
            </>
          )}
        </aside>
      </div>

      <div className="cmb-det-paneles">
        <div className="cmb-panel">
          <h4><Layers size={16} /> Servicios incluidos ({c.servicios.length})</h4>
          <ul className="cmb-servicios">
            {c.servicios.map((s) => (
              <li key={s.idServicio}><Miniatura s={s} /><span>{s.nombre}<small>{s.categoria}</small></span></li>
            ))}
          </ul>
        </div>
        <div className="cmb-panel">
          <h4><ListChecks size={16} /> ¿Qué incluye?</h4>
          <ul className="cmb-incluye">
            {incluyeDeCombo(c).map((t) => <li key={t}><Check size={14} /> {t}</li>)}
          </ul>
        </div>
        <div className="cmb-panel">
          <h4><Receipt size={16} /> Precios por servicio</h4>
          <table className="cmb-precios">
            <tbody>
              {c.servicios.map((s) => <tr key={s.idServicio}><td>{s.nombre}</td><td>{moneda(s.precio)}</td></tr>)}
              {pct > 0 && (
                <>
                  <tr className="sub"><td>Total sin descuento</td><td>{moneda(base)}</td></tr>
                  <tr className="desc"><td>Descuento ({pct}%)</td><td>-{moneda(base - final)}</td></tr>
                </>
              )}
              <tr className="total"><td>Total del combo</td><td>{moneda(final)}</td></tr>
            </tbody>
          </table>
        </div>
      </div>

      {relacionados.length > 0 && (
        <div className="cmb-relacionados">
          <h4><Gift size={16} /> Combos relacionados <small>Otras opciones que también podrían interesarte.</small></h4>
          <div className="cmb-rel-fila">
            {relacionados.map((r) => (
              <button type="button" key={r.idCombo} className="cmb-rel" onClick={() => onAbrir(r)}>
                {fotoDeCombo(r) ? <img src={urlImagen(fotoDeCombo(r))} alt="" loading="lazy" /> : <i className="cmb-mini-vacia"><Gift size={18} /></i>}
                <span><strong>{r.nombre}</strong><em>{moneda(r.precioFinal)}</em></span>
                {Number(r.descuentoPct) > 0 && <b>-{Number(r.descuentoPct)}%</b>}
              </button>
            ))}
          </div>
        </div>
      )}
    </section>
  );
}
