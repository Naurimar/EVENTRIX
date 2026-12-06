import { useEffect, useState } from "react";
import { Check } from "lucide-react";
import { API_ORIGIN } from "../config";

/* El proveedor elige las categorías de servicios que ofrecerá.
   Solo podrá crear servicios en las categorías que marque aquí. */
export default function CategoriasProveedor({ elegidas, onChange }) {
  const [categorias, setCategorias] = useState([]);

  useEffect(() => {
    let activo = true;
    fetch(`${API_ORIGIN}/api/servicios/categorias`)
      .then((r) => (r.ok ? r.json() : []))
      .then((d) => activo && setCategorias(Array.isArray(d) ? d : []))
      .catch(() => activo && setCategorias([]));
    return () => { activo = false; };
  }, []);

  const todas = categorias.length > 0 && elegidas.length === categorias.length;

  function alternar(id) {
    onChange(elegidas.includes(id) ? elegidas.filter((x) => x !== id) : [...elegidas, id]);
  }

  return (
    <fieldset className="registro-categorias">
      <legend>¿Qué servicios ofrecerás?</legend>
      <p>Solo podrás publicar servicios en las categorías que elijas aquí.</p>
      <div className="registro-categorias-lista">
        <button
          type="button"
          className={todas ? "activa" : ""}
          aria-pressed={todas}
          onClick={() => onChange(todas ? [] : categorias.map((c) => c.idTipo))}
        >
          {todas && <Check size={14} />} Todas
        </button>
        {categorias.map((c) => (
          <button
            type="button"
            key={c.idTipo}
            className={elegidas.includes(c.idTipo) ? "activa" : ""}
            aria-pressed={elegidas.includes(c.idTipo)}
            onClick={() => alternar(c.idTipo)}
          >
            {elegidas.includes(c.idTipo) && <Check size={14} />} {c.nombre}
          </button>
        ))}
      </div>
    </fieldset>
  );
}
