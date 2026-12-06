import { useEffect, useState } from "react";
import { reportesFinancierosApi, tesoreriaApi } from "../services/api";
import { filtrarDigitos } from "../utils/validaciones";
import { Download, FileSpreadsheet, FileText, Search, Eraser } from "lucide-react";
import { useNotificaciones } from "../context/NotificacionesContext";
import "../styles/Tesoreria.css";
import Selector from "../components/Selector";

const REPORTES = [
  ["general", "General financiero"],
  ["liquidaciones", "Liquidaciones por proveedor"],
  ["facturacion", "Facturación y pagos"],
  ["transferencias", "Distribución a proveedores"],
  ["movimientos", "Movimientos y auditoría"],
];

const ESTADOS = {
  general: [],
  liquidaciones: [["PENDIENTE", "Pendiente"], ["PARCIAL", "Parcial"], ["PAGADO", "Pagado"]],
  facturacion: [["PENDIENTE", "En proceso"], ["CONFIRMADO", "Aprobado"], ["RECHAZADO", "No completado"]],
  transferencias: [],
  movimientos: [
    ["PAGO_INICIADO", "Pago iniciado"],
    ["PAGO_APROBADO", "Pago aprobado"],
    ["PAGO_RECHAZADO", "Pago no completado"],
    ["CUENTA_PROVEEDOR", "Cuenta de proveedor"],
  ],
};

const VACIO = { desde: "", hasta: "", proveedor: "", cliente: "", reserva: "", factura: "", estado: "" };

const celda = (v) => {
  if (v === null || v === undefined || v === "") return "—";
  if (typeof v === "number" && !Number.isInteger(v)) return v.toLocaleString("es-CO", { minimumFractionDigits: 2 });
  return String(v);
};

export default function ReportesFinancieros() {
  const { notificar } = useNotificaciones();
  const [tipo, setTipo] = useState("general");
  const [filtros, setFiltros] = useState(VACIO);
  const [aplicados, setAplicados] = useState(VACIO);
  const [datos, setDatos] = useState(null);
  const [cargando, setCargando] = useState(false);
  const [error, setError] = useState("");
  const [errores, setErrores] = useState({});
  const [actores, setActores] = useState({ proveedores: [], clientes: [] });

  useEffect(() => {
    let activo = true;
    tesoreriaApi.actores().then((a) => activo && setActores(a || { proveedores: [], clientes: [] })).catch(() => {});
    return () => { activo = false; };
  }, []);

  useEffect(() => {
    let activo = true;
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setCargando(true);
    setError("");
    reportesFinancierosApi
      .ver(tipo, aplicados)
      .then((d) => activo && setDatos(d))
      .catch((e) => { if (activo) { setDatos(null); setError(e.message || "No fue posible generar el reporte."); } })
      .finally(() => activo && setCargando(false));
    return () => { activo = false; };
  }, [tipo, aplicados]);

  const set = (campo, valor) => {
    setFiltros((f) => ({ ...f, [campo]: valor }));
    setErrores((e) => ({ ...e, [campo]: "" }));
  };

  const aplicar = (ev) => {
    ev.preventDefault();
    const e = {};
    if (filtros.desde && filtros.hasta && filtros.desde > filtros.hasta) e.hasta = "La fecha final no puede ser anterior a la inicial.";
    if (filtros.reserva && !/^\d{1,9}$/.test(filtros.reserva)) e.reserva = "Solo números.";
    if (filtros.factura && !/^(FAC-|LIQ-)?\d{1,9}$/i.test(filtros.factura.trim())) e.factura = "Use el formato FAC-000123 o solo el número.";
    setErrores(e);
    if (Object.keys(e).length === 0) setAplicados(filtros);
  };

  const limpiar = () => { setFiltros(VACIO); setAplicados(VACIO); setErrores({}); };

  const cambiarTipo = (t) => { setTipo(t); setFiltros((f) => ({ ...f, estado: "" })); setAplicados((f) => ({ ...f, estado: "" })); };

  const descargar = async (formato) => {
    try {
      await reportesFinancierosApi.descargar(tipo, formato, aplicados);
      notificar(`Reporte ${formato === "excel" ? "Excel" : "PDF"} generado.`, "success");
    } catch (e) {
      notificar(e.message || "No fue posible descargar el reporte.", "error");
    }
  };

  const estados = ESTADOS[tipo] || [];

  return (
    <main className="tesoreria">
      <header className="tesoreria-head">
        <div>
          <span>EVENTRIX · ADMINISTRACIÓN</span>
          <h1>Reportes financieros</h1>
          <p>Consulta, filtra y exporta la información financiera a Excel o PDF.</p>
        </div>
      </header>

      <nav className="tesoreria-tabs">
        {REPORTES.map(([k, t]) => (
          <button key={k} className={tipo === k ? "activa" : ""} onClick={() => cambiarTipo(k)}>{t}</button>
        ))}
      </nav>

      <form className="tesoreria-panel rf-filtros" onSubmit={aplicar} noValidate>
        <label>Desde<input type="date" value={filtros.desde} onChange={(e) => set("desde", e.target.value)} /></label>
        <label>Hasta<input type="date" value={filtros.hasta} onChange={(e) => set("hasta", e.target.value)} />{errores.hasta && <small className="tesoreria-error">{errores.hasta}</small>}</label>
        <label>Proveedor
          <Selector value={filtros.proveedor} onChange={(e) => set("proveedor", e.target.value)}>
            <option value="">Todos</option>
            {actores.proveedores.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
          </Selector>
        </label>
        <label>Cliente
          <Selector value={filtros.cliente} onChange={(e) => set("cliente", e.target.value)}>
            <option value="">Todos</option>
            {actores.clientes.map((p) => <option key={p.id} value={p.id}>{p.nombre}</option>)}
          </Selector>
        </label>
        <label>N.º de reserva<input inputMode="numeric" value={filtros.reserva} onChange={(e) => set("reserva", filtrarDigitos(e.target.value, 9))} />{errores.reserva && <small className="tesoreria-error">{errores.reserva}</small>}</label>
        <label>Factura<input placeholder="FAC-000123" value={filtros.factura} onChange={(e) => set("factura", e.target.value.replace(/[^A-Za-z0-9-]/g, "").slice(0, 14))} />{errores.factura && <small className="tesoreria-error">{errores.factura}</small>}</label>
        {estados.length > 0 && (
          <label>{tipo === "movimientos" ? "Tipo de movimiento" : "Estado"}
            <Selector value={filtros.estado} onChange={(e) => set("estado", e.target.value)}>
              <option value="">Todos</option>
              {estados.map(([v, t]) => <option key={v} value={v}>{t}</option>)}
            </Selector>
          </label>
        )}
        <div className="tesoreria-acciones rf-botones">
          <button type="submit"><Search size={15} /> Consultar</button>
          <button type="button" onClick={limpiar}><Eraser size={15} /> Limpiar</button>
          <button type="button" className="aprobar" onClick={() => descargar("excel")} disabled={!datos}><FileSpreadsheet size={15} /> Excel</button>
          <button type="button" className="rechazar" onClick={() => descargar("pdf")} disabled={!datos}><FileText size={15} /> PDF</button>
        </div>
      </form>

      {error && <p className="tesoreria-alerta error">{error}</p>}
      {cargando && <p>Generando reporte...</p>}

      {datos && !cargando && (
        <section className="tesoreria-panel">
          <h2><Download size={18} /> {datos.titulo}</h2>
          <ul className="rf-resumen">
            {datos.resumen.map(([k, v]) => <li key={k}><span>{k}</span><strong>{v}</strong></li>)}
          </ul>
          {datos.filas.length === 0 ? (
            <p>No hay datos para los filtros seleccionados.</p>
          ) : (
            <div className="tesoreria-tabla-wrap">
              <table>
                <thead><tr>{datos.columnas.map((c) => <th key={c}>{c}</th>)}</tr></thead>
                <tbody>
                  {datos.filas.map((f, i) => (
                    <tr key={i}>{f.map((v, j) => <td key={j}>{celda(v)}</td>)}</tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}
    </main>
  );
}
