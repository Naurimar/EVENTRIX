import { useState } from "react";
import { Boxes, Check, Gift, Heart, Layers, Pencil, Sparkles, Trash2 } from "lucide-react";
import { moneda, urlImagen } from "../pages/servicios/utilidades";
import { categoriasDeCombo, fotoDeCombo } from "../utils/combos";

function Miniatura({ s }) {
  return s.imagenUrl
    ? <img src={urlImagen(s.imagenUrl)} alt={s.nombre} loading="lazy" />
    : <i className="cmb-mini-vacia"><Sparkles size={16} /></i>;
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
export function TarjetaComboProveedor({ c, onEditar, onEliminar }) {
  const pct = Number(c.descuentoPct) || 0;
  const foto = fotoDeCombo(c);
  return (
    <article className="cmb-card">
      <div className="cmb-portada">
        {foto ? <img src={urlImagen(foto)} alt={c.nombre} loading="lazy" /> : <span className="cmb-sinfoto"><Gift size={44} /></span>}
        {pct > 0 && <span className="cmb-pct">-{pct}%</span>}
      </div>
      <div className="cmb-cuerpo">
        <h3><Boxes size={18} /> {c.nombre}</h3>
        {c.descripcion && <p className="cmb-desc">{c.descripcion}</p>}
        <strong className="cmb-sub"><Layers size={14} /> Servicios incluidos ({c.servicios.length})</strong>
        <div className="cmb-chips">
          {c.servicios.map((s) => (
            <span className="cmb-chip" key={s.idServicio}><Miniatura s={s} /><em>{s.nombre}</em></span>
          ))}
        </div>
        <div className="cmb-pie">
          <Precio c={c} />
          <div className="cmb-acciones">
            <button type="button" className="cmb-link" onClick={() => onEditar(c)}><Pencil size={15} /> Editar</button>
            <button type="button" className="cmb-link mal" onClick={() => onEliminar(c)}><Trash2 size={15} /> Eliminar</button>
          </div>
        </div>
      </div>
    </article>
  );
}

/* Tarjeta destacada del combo en el catálogo del cliente. */
export function TarjetaComboCliente({ c, yaEsta, choca, onAgregar }) {
  const [abierto, setAbierto] = useState(false);
  const [favorito, setFavorito] = useState(false);
  const pct = Number(c.descuentoPct) || 0;
  const foto = fotoDeCombo(c);
  const categorias = categoriasDeCombo(c);
  return (
    <article className={`cmb-card cliente${abierto ? " abierto" : ""}`}>
      <div className="cmb-portada">
        {foto ? <img src={urlImagen(foto)} alt={c.nombre} loading="lazy" /> : <span className="cmb-sinfoto"><Gift size={44} /></span>}
        <span className="cmb-etiqueta"><Gift size={13} /> Combo</span>
        {pct > 0 && <span className="cmb-pct">-{pct}%</span>}
        <button type="button" className={`cmb-fav${favorito ? " activo" : ""}`} aria-label="Marcar como favorito" aria-pressed={favorito}
          onClick={() => setFavorito((v) => !v)}><Heart size={16} /></button>
      </div>
      <div className="cmb-cuerpo">
        <h3>{c.nombre}</h3>
        <small className="cmb-prov">Por {c.proveedor}{c.ciudad ? ` · ${c.ciudad}` : ""}</small>
        <div className="cmb-cats">
          {categorias.slice(0, 3).map((k) => <span key={k}><Check size={12} /> {k}</span>)}
        </div>
        <strong className="cmb-sub">Incluye {c.servicios.length} servicios:</strong>
        <div className="cmb-minis">
          {c.servicios.slice(0, 3).map((s) => <Miniatura key={s.idServicio} s={s} />)}
        </div>
        {abierto && (
          <div className="cmb-detalle">
            {c.descripcion && <p>{c.descripcion}</p>}
            <ul>
              {c.servicios.map((s) => (
                <li key={s.idServicio}><Check size={13} /> <span>{s.nombre}</span> <small>{moneda(s.precio)}</small></li>
              ))}
            </ul>
            <button type="button" className="cmb-agregar" disabled={yaEsta || choca} onClick={() => onAgregar(c)}>
              {yaEsta ? "Combo en tu selección" : choca ? "Ya elegiste uno de sus servicios" : "Agregar combo"}
            </button>
          </div>
        )}
        <div className="cmb-pie">
          <Precio c={c} />
          <button type="button" className="cmb-ver" aria-expanded={abierto} onClick={() => setAbierto((v) => !v)}>
            {abierto ? "Ocultar" : "Ver detalles"}
          </button>
        </div>
      </div>
    </article>
  );
}
