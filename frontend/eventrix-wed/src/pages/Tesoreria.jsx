import { useCallback, useEffect, useState } from "react";
import { pagosApi, tesoreriaApi, documentosApi, reportesFinancierosApi } from "../services/api";
import { moneda } from "./servicios/utilidades";
import { RefreshCw, Wallet, FileText, Download, History, Percent, LayoutDashboard, CreditCard, Users } from "lucide-react";
import "../styles/Tesoreria.css";
import { useNotificaciones } from "../context/NotificacionesContext";
import Selector from "../components/Selector";

const PESTANAS = [
  ["resumen", "Resumen", LayoutDashboard],
  ["pagos", "Pagos recibidos", CreditCard],
  ["facturacion", "Facturación", FileText],
  ["liquidaciones", "Liquidaciones", Wallet],
  ["proveedores", "Cuentas de proveedores", Users],
  ["comisiones", "Comisiones", Percent],
  ["movimientos", "Movimientos", History],
];

const fechaHora = (v) => (v ? new Date(v).toLocaleString("es-CO") : "—");
const ESTADO_PAGO = { PENDIENTE: "En proceso", CONFIRMADO: "Aprobado", RECHAZADO: "No completado" };
const TIPO_MOV = {
  PAGO_INICIADO: "Pago iniciado",
  PAGO_APROBADO: "Pago aprobado",
  PAGO_RECHAZADO: "Pago no completado",
  CUENTA_PROVEEDOR: "Cuenta de proveedor",
};

function Tabla({ columnas, filas, vacio = "Sin registros." }) {
  if (!filas || filas.length === 0) return <p>{vacio}</p>;
  return (
    <div className="tesoreria-tabla-wrap">
      <table>
        <thead><tr>{columnas.map((c) => <th key={c.t}>{c.t}</th>)}</tr></thead>
        <tbody>
          {filas.map((f, i) => (
            <tr key={f.id ?? f.idLiquidacion ?? f.idProveedor ?? i}>
              {columnas.map((c) => <td key={c.t}>{c.f ? c.f(f) : (f[c.k] ?? "—")}</td>)}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

const si = (v) => (Number(v) === 1 || v === true ? "Sí" : "No");

export default function Tesoreria() {
  const { notificar } = useNotificaciones();
  const [pestana, setPestana] = useState("resumen");
  const [cargando, setCargando] = useState(false);
  const [error, setError] = useState("");
  const [version, setVersion] = useState(0);

  const [resumen, setResumen] = useState(null);
  const [pagos, setPagos] = useState([]);
  const [filtroEstado, setFiltroEstado] = useState("");
  const [liquidaciones, setLiquidaciones] = useState([]);
  const [proveedores, setProveedores] = useState([]);
  const [movimientos, setMovimientos] = useState([]);
  const [filtroTipoMov, setFiltroTipoMov] = useState("");
  const [comisiones, setComisiones] = useState(null);
  const [documentos, setDocumentos] = useState([]);
  const [tipoDoc, setTipoDoc] = useState("CLIENTE");

  const cargarPestana = useCallback(async () => {
    setCargando(true);
    setError("");
    try {
      if (pestana === "resumen") setResumen(await pagosApi.resumen());
      else if (pestana === "pagos") setPagos(await pagosApi.pagos({ estado: filtroEstado }));
      else if (pestana === "facturacion") { const d = await documentosApi.listar(tipoDoc); setDocumentos(Array.isArray(d) ? d : []); }
      else if (pestana === "liquidaciones") setLiquidaciones(await pagosApi.liquidaciones());
      else if (pestana === "proveedores") setProveedores(await pagosApi.proveedores());
      else if (pestana === "movimientos") setMovimientos(await tesoreriaApi.movimientos({ tipo: filtroTipoMov }));
      else if (pestana === "comisiones") setComisiones(await tesoreriaApi.comisiones());
    } catch (e) {
      setError(e.message || "No fue posible cargar la información.");
    } finally {
      setCargando(false);
    }
  }, [pestana, tipoDoc, filtroEstado, filtroTipoMov]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    cargarPestana();
  }, [cargarPestana, version]);

  const descargarDoc = async (d) => {
    try { await documentosApi.descargar(d.idSolicitud, tipoDoc, d.numero, d.idGrupo); } catch (e) { notificar(e.message, "error"); }
  };
  const exportarLiquidaciones = async (formato) => {
    try { await reportesFinancierosApi.descargar("liquidaciones", formato, {}); } catch (e) { notificar(e.message, "error"); }
  };

  const contenido = () => {
    if (cargando && pestana !== "resumen") return <p>Cargando...</p>;
    switch (pestana) {
      case "resumen":
        return (
          <section className="tesoreria-kpis">
            {[
              ["Total cobrado (aprobado)", moneda(resumen?.recibido || 0)],
              ["Comisión EVENTRIX", moneda(resumen?.comisionEventrix || 0)],
              ["Distribuido a proveedores", moneda(resumen?.proveedores || 0)],
              ["Pagos en proceso", moneda(resumen?.enProceso || 0)],
              ["Pagos aprobados", resumen?.cantidadPagos ?? 0],
              ["Proveedores con cuenta lista", resumen?.proveedoresVinculados ?? 0],
            ].map(([t, v]) => <article key={t}><span>{t}</span><strong>{v}</strong></article>)}
          </section>
        );
      case "pagos":
        return (
          <>
            <div className="tesoreria-acciones" style={{ marginBottom: 12 }}>
              <Selector value={filtroEstado} onChange={(e) => setFiltroEstado(e.target.value)}>
                <option value="">Todos los estados</option>
                {Object.entries(ESTADO_PAGO).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
              </Selector>
            </div>
            <Tabla
              vacio="Aún no hay pagos."
              columnas={[
                { t: "Pago", f: (f) => `#${f.id}` },
                { t: "Fecha", f: (f) => fechaHora(f.fecha) },
                { t: "Reserva", f: (f) => `#${f.idSolicitud}` },
                { t: "Cliente", k: "cliente" },
                { t: "Proveedor", k: "proveedor" },
                { t: "Servicio", k: "servicio" },
                { t: "Medio", f: (f) => (f.medio === "TRANSFERENCIA" ? "Transferencia ACH" : "Tarjeta") },
                { t: "Monto", f: (f) => moneda(f.monto) },
                { t: "Comisión", f: (f) => (f.comision != null ? moneda(f.comision) : "—") },
                { t: "Proveedor", f: (f) => (f.neto != null ? moneda(f.neto) : "—") },
                { t: "Estado", f: (f) => ESTADO_PAGO[f.estado] || f.estado },
                { t: "Referencia pasarela", f: (f) => f.referenciaPasarela || "—" },
              ]}
              filas={pagos}
            />
          </>
        );
      case "facturacion":
        return (
          <>
            <div className="tesoreria-acciones" style={{ marginBottom: 12 }}>
              <button className={tipoDoc === "CLIENTE" ? "activa" : ""} onClick={() => setTipoDoc("CLIENTE")}>Facturas de clientes</button>
              <button className={tipoDoc === "PROVEEDOR" ? "activa" : ""} onClick={() => setTipoDoc("PROVEEDOR")}>Liquidaciones de proveedores</button>
            </div>
            <Tabla
              vacio="No hay documentos para mostrar."
              columnas={[
                { t: "Número", k: "numero" },
                { t: "Evento", k: "evento" },
                { t: "Servicio", k: "servicio" },
                { t: "Valor", f: (f) => moneda(f.valor) },
                { t: "Pagado", f: (f) => moneda(f.pagado) },
                { t: "Saldo", f: (f) => moneda(f.saldo) },
                ...(tipoDoc === "PROVEEDOR" ? [{ t: "Comisión", f: (f) => moneda(f.comisionEventrix) }, { t: "Neto proveedor", f: (f) => moneda(f.netoProveedor) }] : []),
                { t: "Estado", k: "estado" },
                { t: "PDF", f: (f) => <button onClick={() => descargarDoc(f)}><Download size={14} /> Descargar</button> },
              ]}
              filas={documentos}
            />
          </>
        );
      case "liquidaciones":
        return (
          <>
            <div className="tesoreria-acciones" style={{ marginBottom: 12 }}>
              <button onClick={() => exportarLiquidaciones("excel")}><Download size={14} /> Excel</button>
              <button onClick={() => exportarLiquidaciones("pdf")}><Download size={14} /> PDF</button>
            </div>
            <Tabla
              vacio="Aún no hay liquidaciones. Se generan con cada pago aprobado."
              columnas={[
                { t: "Proveedor", k: "proveedor" },
                { t: "Reserva", f: (f) => `#${f.idSolicitud}` },
                { t: "Recibido", f: (f) => moneda(f.totalRecibido) },
                { t: "Comisión", f: (f) => moneda(f.comisionEventrix) },
                { t: "Proveedor", f: (f) => moneda(f.valorProveedor) },
                { t: "Enviado", f: (f) => moneda(f.valorTransferido) },
                { t: "Pendiente", f: (f) => moneda(f.pendiente) },
                { t: "Estado", k: "estado" },
              ]}
              filas={liquidaciones}
            />
          </>
        );
      case "proveedores":
        return (
          <Tabla
            vacio="No hay proveedores registrados."
            columnas={[
              { t: "Proveedor", k: "proveedor" },
              { t: "Correo", k: "correo" },
              { t: "Cuenta creada", f: (f) => si(f.vinculada) },
              { t: "Registro completo", f: (f) => si(f.datosEnviados) },
              { t: "Puede cobrar", f: (f) => si(f.cobrosHabilitados) },
              { t: "Recibe transferencias", f: (f) => si(f.pagosHabilitados) },
            ]}
            filas={proveedores}
          />
        );
      case "comisiones":
        return (
          <>
            <section className="tesoreria-kpis">
              <article><span>Comisiones EVENTRIX acumuladas</span><strong>{moneda(comisiones?.totalComision || 0)}</strong></article>
            </section>
            <Tabla
              vacio="Aún no hay comisiones."
              columnas={[
                { t: "Proveedor", k: "proveedor" },
                { t: "Reservas", k: "reservas" },
                { t: "Recibido", f: (f) => moneda(f.recibido) },
                { t: "Comisión", f: (f) => moneda(f.comision) },
                { t: "Proveedor", f: (f) => moneda(f.proveedorValor) },
              ]}
              filas={comisiones?.proveedores || []}
            />
          </>
        );
      case "movimientos":
        return (
          <>
            <div className="tesoreria-acciones" style={{ marginBottom: 12 }}>
              <Selector value={filtroTipoMov} onChange={(e) => setFiltroTipoMov(e.target.value)}>
                <option value="">Todos los tipos</option>
                {Object.entries(TIPO_MOV).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
              </Selector>
            </div>
            <Tabla
              vacio="Sin movimientos."
              columnas={[
                { t: "Fecha", f: (f) => fechaHora(f.fecha) },
                { t: "Tipo", f: (f) => TIPO_MOV[f.tipo] || f.tipo },
                { t: "Reserva", f: (f) => (f.idSolicitud ? `#${f.idSolicitud}` : "—") },
                { t: "Cliente", k: "cliente" },
                { t: "Proveedor", k: "proveedor" },
                { t: "Monto", f: (f) => (f.monto != null ? moneda(f.monto) : "—") },
                { t: "Detalle", k: "detalle" },
              ]}
              filas={movimientos}
            />
          </>
        );
      default:
        return null;
    }
  };

  return (
    <main className="tesoreria">
      <header className="tesoreria-head">
        <div>
          <span>EVENTRIX · ADMINISTRACIÓN</span>
          <h1>Pagos y comisiones</h1>
          <p>Pagos con tarjeta o transferencia bancaria (Stripe, modo de prueba), comisión de EVENTRIX, liquidaciones y cuentas de proveedores.</p>
        </div>
        <button onClick={() => setVersion((v) => v + 1)} disabled={cargando}><RefreshCw size={16} /> Actualizar</button>
      </header>
      <nav className="tesoreria-tabs">
        {PESTANAS.map(([k, t, Icono]) => (
          <button key={k} className={pestana === k ? "activa" : ""} onClick={() => setPestana(k)}><Icono size={15} /> {t}</button>
        ))}
      </nav>
      {error && <p className="tesoreria-alerta error">{error}</p>}
      <section className="tesoreria-panel">{contenido()}</section>
    </main>
  );
}
