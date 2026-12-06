import { useEffect, useState } from "react";
import { MapPin } from "lucide-react";
import Selector from "./Selector";
import { API_ORIGIN } from "../config";

const BASE = `${API_ORIGIN}/api/v1/ubicaciones`;

/* Departamento + ciudad de Colombia. Entrega el id de la ciudad elegida.
   `envuelto` pone cada lista dentro de un .campo (formularios de acceso). */
export default function UbicacionCampos({ idCiudad, onChange, envuelto = true, etiqueta = "" }) {
  const [departamentos, setDepartamentos] = useState([]);
  const [ciudades, setCiudades] = useState([]);
  const [departamento, setDepartamento] = useState("");

  useEffect(() => {
    let activo = true;
    fetch(`${BASE}/departamentos`)
      .then((r) => (r.ok ? r.json() : []))
      .then((d) => activo && setDepartamentos(Array.isArray(d) ? d : []))
      .catch(() => activo && setDepartamentos([]));
    return () => { activo = false; };
  }, []);

  useEffect(() => {
    let activo = true;
    if (!departamento) {
      Promise.resolve().then(() => activo && setCiudades([]));
      return () => { activo = false; };
    }
    fetch(`${BASE}/ciudades?idDepartamento=${encodeURIComponent(departamento)}`)
      .then((r) => (r.ok ? r.json() : []))
      .then((d) => activo && setCiudades(Array.isArray(d) ? d : []))
      .catch(() => activo && setCiudades([]));
    return () => { activo = false; };
  }, [departamento]);

  const envolver = (hijo) => (envuelto ? <div className="campo"><MapPin size={22} strokeWidth={1.6} />{hijo}</div> : hijo);

  return (
    <>
      {envolver(
        <Selector
          aria-label={`${etiqueta} Departamento`}
          value={departamento}
          required
          onChange={(e) => { setDepartamento(e.target.value); onChange(""); }}
        >
          <option value="">Departamento</option>
          {departamentos.map((d) => (
            <option key={d.idDepartamento} value={d.idDepartamento}>{d.nombreDepartamento}</option>
          ))}
        </Selector>,
      )}
      {envolver(
        <Selector
          aria-label={`${etiqueta} Ciudad`}
          value={idCiudad === "" || idCiudad == null ? "" : String(idCiudad)}
          required
          disabled={!departamento}
          onChange={(e) => onChange(e.target.value)}
        >
          <option value="">{departamento ? "Ciudad" : "Primero elige el departamento"}</option>
          {ciudades.map((c) => (
            <option key={c.idCiudad} value={c.idCiudad}>{c.nombreCiudad}</option>
          ))}
        </Selector>,
      )}
    </>
  );
}
