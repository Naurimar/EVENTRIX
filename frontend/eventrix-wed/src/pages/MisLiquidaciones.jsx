import { useCallback, useEffect, useState } from "react";
import { pagosApi, documentosApi } from "../services/api";
import { moneda } from "./servicios/utilidades";
import { Wallet, RefreshCw, Download, CreditCard, CheckCircle2, AlertCircle, ShoppingCart, BadgeCheck, Banknote, BarChart3 } from "lucide-react";
import { useNotificaciones } from "../context/NotificacionesContext";
import "../styles/Tesoreria.css";

const fechaHora = (v) => (v ? new Date(v).toLocaleString("es-CO") : "—");
const ESTADO_PAGO = { PENDIENTE: "En proceso", CONFIRMADO: "Aprobado", RECHAZADO: "No completado" };

function Tabla({ columnas, filas, vacio }) {
  if (!filas || filas.length === 0) return <p>{vacio}</p>;
  return (
    <div className="tesoreria-tabla-wrap">
      <table>
        <thead><tr>{columnas.map((c) => <th key={c.t}>{c.t}</th>)}</tr></thead>
        <tbody>
          {filas.map((f, i) => (
            <tr key={f.id ?? f.idLiquidacion ?? i}>{columnas.map((c) => <td key={c.t}>{c.f(f)}</td>)}</tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export default function MisLiquidaciones() {
  const { notificar } = useNotificaciones();
  const [pestana, setPestana] = useState("liquidaciones");
  const [liquidaciones, setLiquidaciones] = useState([]);
  const [pagos, setPagos] = useState([]);
  const [cuenta, setCuenta] = useState(null);
  const [error, setError] = useState("");
  const [cargando, setCargando] = useState(true);
  const [vinculando, setVinculando] = useState(false);
  const [version, setVersion] = useState(0);

  const cargar = useCallback(async () => {
    setCargando(true);
    try {
      const [l, p, c] = await Promise.all([pagosApi.misLiquidaciones(), pagosApi.misPagos(), pagosApi.miCuenta()]);
      setLiquidaciones(Array.isArray(l) ? l : []);
      setPagos(Array.isArray(p) ? p : []);
      setCuenta(c);
      setError("");
    } catch (e) {
      setError(e.message || "No fue posible cargar tu información.");
    } finally {
      setCargando(false);
    }
  }, []);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    cargar();
  }, [cargar, version]);

  const vincular = async () => {
    setVinculando(true);
    try {
      const r = await pagosApi.vincularCuenta();
      if (!r?.url) throw new Error("La pasarela no devolvió el enlace de registro.");
      window.location.assign(r.url);
    } catch (e) {
      notificar(e.message || "No fue posible iniciar el registro de tu cuenta de pagos.", "error");
      setVinculando(false);
    }
  };

  const suma = (lista, campo) => lista.reduce((s, x) => s + Number(x[campo] || 0), 0);
  const vendido = suma(liquidaciones, "totalRecibido");
  const comision = suma(liquidaciones, "comisionEventrix");
  const neto = suma(liquidaciones, "valorProveedor");

  const descargarLiquidacion = async (x) => {
    try {
      await documentosApi.descargar(x.idSolicitud, "PROVEEDOR", `LIQ-${String(x.idSolicitud).padStart(6, "0")}`);
    } catch (e) {
      notificar(e.message, "error");
    }
  };

  const listo = cuenta?.cobrosHabilitados;

  return (
    <main className="tesoreria">
      <header className="tesoreria-head">
        <div className="tesoreria-titulo">
          <span className="tesoreria-icono"><BarChart3 size={26} /></span>
          <div>
          <span>EVENTRIX · PROVEEDOR</span>
          <h1>Mis ventas y pagos</h1>
          <p>Vincula tu cuenta de pagos, y consulta tus ventas, la comisión de EVENTRIX y lo que recibes.</p>
          </div>
        </div>
        <button onClick={() => setVersion((v) => v + 1)} disabled={cargando}><RefreshCw size={16} /> Actualizar</button>
      </header>
      {error && <p className="tesoreria-alerta error">{error}</p>}

      <section className="tesoreria-panel" style={{ marginBottom: 14 }}>
        <h2><CreditCard size={18} /> Cuenta de pagos</h2>
        {cuenta === null ? (
          <p>Consultando...</p>
        ) : listo ? (
          <p><CheckCircle2 size={16} style={{ verticalAlign: "middle", color: "#176b37" }} /> Tu cuenta está lista: los clientes pueden pagarte y recibirás automáticamente tu parte de cada pago (descontada la comisión de EVENTRIX).</p>
        ) : (
          <>
            <p><AlertCircle size={16} style={{ verticalAlign: "middle", color: "#9a6a00" }} /> {cuenta.vinculada
              ? "Tu registro aún no está completo. Termínalo para poder recibir pagos."
              : "Aún no has vinculado tu cuenta. Sin ella los clientes no pueden pagar tus servicios."}</p>
            <div className="tesoreria-acciones">
              <button className="aprobar" onClick={vincular} disabled={vinculando}>
                {vinculando ? "Abriendo..." : cuenta.vinculada ? "Completar registro" : "Vincular mi cuenta"}
              </button>
            </div>
            <small>Entorno de prueba: el formulario de Stripe acepta datos ficticios. No se mueve dinero real.</small>
          </>
        )}
      </section>

      <section className="tesoreria-kpis">
        {[
          [ShoppingCart, "Ventas aprobadas", vendido],
          [BadgeCheck, "Comisión EVENTRIX", comision],
          [Banknote, "Recibido por ti", neto],
        ].map(([Icono, t, v]) => (
          <article key={t}>
            <span className="tesoreria-kpi-ico"><Icono size={26} /></span>
            <div><span>{t}</span><strong>{moneda(v)}</strong></div>
          </article>
        ))}
      </section>
      <nav className="tesoreria-tabs">
        {[["liquidaciones", "Liquidaciones"], ["pagos", "Pagos de clientes"]].map(([k, t]) => (
          <button key={k} className={pestana === k ? "activa" : ""} onClick={() => setPestana(k)}>{t}</button>
        ))}
      </nav>
      <section className="tesoreria-panel">
        <h2><Wallet /> {pestana === "liquidaciones" ? "Liquidaciones por reserva" : "Pagos sobre tus reservas"}</h2>
        {cargando ? (
          <p>Cargando...</p>
        ) : pestana === "liquidaciones" ? (
          <Tabla
            vacio="Aún no tienes liquidaciones. Se generan cuando un cliente paga una de tus reservas."
            columnas={[
              { t: "Reserva", f: (x) => `#${x.idSolicitud}` },
              { t: "Servicio", f: (x) => x.servicio },
              { t: "Evento", f: (x) => x.evento },
              { t: "Venta aprobada", f: (x) => moneda(x.totalRecibido) },
              { t: "Comisión", f: (x) => moneda(x.comisionEventrix) },
              { t: "Recibido", f: (x) => moneda(x.valorProveedor) },
              { t: "Documento", f: (x) => <button onClick={() => descargarLiquidacion(x)}><Download size={14} /> PDF</button> },
            ]}
            filas={liquidaciones}
          />
        ) : (
          <Tabla
            vacio="Aún no hay pagos sobre tus reservas."
            columnas={[
              { t: "Fecha", f: (x) => fechaHora(x.fecha) },
              { t: "Reserva", f: (x) => `#${x.idSolicitud}` },
              { t: "Servicio", f: (x) => x.servicio },
              { t: "Evento", f: (x) => x.evento },
              { t: "Monto", f: (x) => moneda(x.monto) },
              { t: "Estado", f: (x) => ESTADO_PAGO[x.estado] || x.estado },
              { t: "Comisión", f: (x) => (x.comision != null ? moneda(x.comision) : "—") },
              { t: "Recibes", f: (x) => (x.neto != null ? moneda(x.neto) : "—") },
            ]}
            filas={pagos}
          />
        )}
      </section>
    </main>
  );
}
