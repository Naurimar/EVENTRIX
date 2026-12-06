import { useCallback, useEffect, useState } from "react";
import { Receipt, Clock, XCircle, RefreshCw, AlertCircle, CreditCard, ShieldCheck, Landmark } from "lucide-react";
import { pagosApi } from "../services/api";
import { moneda } from "./servicios/utilidades";
import "../styles/Pagos.css";
import { useNotificaciones } from "../context/NotificacionesContext";

const formatoFecha = (fecha) => {
  if (!fecha) return "Sin fecha";
  const valor = new Date(fecha);
  return Number.isNaN(valor.getTime()) ? String(fecha) : valor.toLocaleString("es-CO", { dateStyle: "medium", timeStyle: "short" });
};
const ETIQUETA = { CONFIRMADO: "Aprobado", PENDIENTE: "En proceso", RECHAZADO: "No completado" };

/** Pagos de una reserva: el cliente paga con tarjeta (Stripe Checkout); proveedor y admin solo consultan. */
function Pagos({ solicitud, rol, onCerrar, onActualizar }) {
  const { notificar } = useNotificaciones();
  const esCliente = rol === "CLIENTE";
  const [datos, setDatos] = useState({ pagos: [], total: 0, pagado: 0, enProceso: 0, saldo: 0 });
  const [cargando, setCargando] = useState(true);
  const [procesando, setProcesando] = useState(false);
  const [error, setError] = useState("");
  const [estadoPasarela, setEstadoPasarela] = useState({});
  useEffect(() => { pagosApi.estado().then(setEstadoPasarela).catch(() => {}); }, []);

  const cargar = useCallback(async () => {
    setCargando(true);
    try {
      await pagosApi.sincronizar().catch(() => null); // por si el webhook aún no llegó
      setDatos(await pagosApi.listar(solicitud.idSolicitud));
      setError("");
    } catch (e) {
      setError(e.message || "No fue posible consultar los pagos.");
    } finally {
      setCargando(false);
    }
  }, [solicitud.idSolicitud]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    cargar();
  }, [cargar]);

  const puedePagar = esCliente && ["CONFIRMADA", "EN_EJECUCION", "FINALIZADA"].includes(datos.estadoReserva || solicitud.estado);
  const total = Number(datos.total || 0), pagado = Number(datos.pagado || 0), saldo = Number(datos.saldo || 0);
  const avance = total > 0 ? Math.min(100, (pagado / total) * 100) : 0;

  const siguiente = Number(datos.siguientePago || 0);
  const etapa = datos.etapa === "SALDO" ? "saldo restante" : `anticipo (${datos.anticipoPorcentaje ?? 50} %)`;

  const minimo = Number(datos.minimoPago || 0);
  // Los precios están en pesos; Stripe de prueba cobra en dólares con una tasa fija configurable.
  const tasa = Number(estadoPasarela.copPorUnidad || 0);
  const cobraEnUsd = String(estadoPasarela.moneda || "").toUpperCase() === "USD" && tasa > 0;
  const usd = (cop) => (Number(cop || 0) / tasa).toLocaleString("en-US", { style: "currency", currency: "USD" });
  const razones = [];
  if (!puedePagar) razones.push("El proveedor aún no confirma esta reserva.");
  else if (datos.proveedorVinculado === false) razones.push("El proveedor aún no vinculó su cuenta de pagos.");
  else if (datos.proveedorListo === false) razones.push("El proveedor aún no terminó su registro en Stripe.");
  if (siguiente > 0 && minimo > 0 && siguiente < minimo) razones.push(`Este valor es menor al mínimo de la pasarela (aprox. ${moneda(minimo)}). El servicio debe costar al menos ${moneda(minimo * 2)}.`);
  if (Number(datos.enProceso) > 0) razones.push("Ya tienes un pago en proceso. Si lo completaste, pulsa actualizar.");

  const pagar = async (medio) => {
    setProcesando(medio);
    try {
      const r = await pagosApi.checkout(solicitud.idSolicitud, medio); // el backend calcula el monto exacto
      if (!r?.url) throw new Error("La pasarela no devolvió el enlace de pago.");
      window.location.assign(r.url); // pantalla segura de Stripe (modo de prueba)
    } catch (err) {
      notificar(err.message || "No fue posible iniciar el pago.", "error");
      setProcesando(false);
    }
  };

  return (
    <div className="pagos-overlay">
      <section className="pagos-modal">
        <header className="pagos-header">
          <div>
            <span className="pagos-eyebrow">EVENTRIX · PAGOS</span>
            <h2>Pagos de la reserva</h2>
            <p>{solicitud.codigo} · {solicitud.servicio}</p>
          </div>
          <button type="button" className="pagos-cerrar" onClick={onCerrar} aria-label="Cerrar"><XCircle size={22} /></button>
        </header>
        {error && <div className="pagos-mensaje error"><AlertCircle size={17} />{error}</div>}
        <div className="pagos-resumen">
          <article><span>Valor del servicio</span><strong>{moneda(total)}</strong></article>
          <article><span>Pagado y aprobado</span><strong>{moneda(pagado)}</strong></article>
          <article><span>Saldo pendiente</span><strong>{moneda(Math.max(0, total - pagado))}</strong></article>
        </div>
        {total > 0 && (
          <div className="pagos-progreso">
            <div><span>Avance de pago</span><strong>{avance.toFixed(0)}%</strong></div>
            <div className="pagos-barra"><span style={{ width: `${avance}%` }} /></div>
          </div>
        )}
        {Number(datos.enProceso) > 0 && <p className="pagos-aviso">Tienes un pago en proceso por {moneda(datos.enProceso)}. Si ya lo completaste, pulsa actualizar.</p>}
        {esCliente && siguiente > 0 && (
          <section className="pagos-formulario">
            <div className="pagos-titulo"><CreditCard size={19} /><h3>Pagar con tarjeta</h3></div>
            <p className="pagos-transferencia-nota">
              El servicio se paga en dos partes: un anticipo del {datos.anticipoPorcentaje ?? 50} % y, después, exactamente lo que resta.
            </p>
            {cobraEnUsd && siguiente > 0 && (
              <p className="pagos-equivalencia">
                <strong>{moneda(siguiente)} ≈ {usd(siguiente)}</strong>
                <span>La pasarela de prueba cobra en dólares. Tasa de referencia: 1 USD = {moneda(tasa)}.</span>
              </p>
            )}
            {razones.length > 0 && (
              <ul className="pagos-razones">{razones.map((r) => <li key={r}><AlertCircle size={14} /> {r}</li>)}</ul>
            )}
            <div className="pagos-metodos">
              <button type="button" className="pagos-boton-principal" disabled={!!procesando || razones.length > 0} onClick={() => pagar("TARJETA")}>
                <CreditCard size={16} />{procesando === "TARJETA" ? "Abriendo pasarela..." : `Tarjeta: pagar ${etapa} · ${moneda(siguiente)}${cobraEnUsd ? ` (≈ ${usd(siguiente)})` : ""}`}
              </button>
              {estadoPasarela.transferenciaDisponible !== false && (
                <button type="button" className="pagos-boton-secundario" disabled={!!procesando || razones.length > 0} onClick={() => pagar("TRANSFERENCIA")}>
                  <Landmark size={16} />{procesando === "TRANSFERENCIA" ? "Abriendo pasarela..." : `Transferencia bancaria (ACH): ${moneda(siguiente)}${cobraEnUsd ? ` (≈ ${usd(siguiente)})` : ""}`}
                </button>
              )}
            </div>
            <p className="pagos-transferencia-nota">
              La transferencia bancaria (ACH) usa una cuenta bancaria de EE. UU. y el banco la confirma en 1 a 4 días hábiles; en la pasarela de prueba elige "Test Institution". La tarjeta se confirma al instante.
            </p>
            <p className="pagos-transferencia-nota">
              <ShieldCheck size={15} /> Pago seguro procesado por Stripe en <strong>modo de prueba</strong>: usa la tarjeta 4242 4242 4242 4242, cualquier fecha futura y cualquier CVC. No se mueve dinero real.
            </p>
          </section>
        )}
        {saldo <= 0 && total > 0 && Number(datos.enProceso) === 0 && <p className="pagos-aviso">El servicio está pagado según los pagos aprobados.</p>}
        <section className="pagos-historial">
          <div className="pagos-titulo">
            <Receipt size={19} /><h3>Historial de pagos</h3>
            <button type="button" className="pagos-recargar" onClick={cargar} disabled={cargando} title="Actualizar"><RefreshCw size={16} /></button>
          </div>
          {cargando ? (
            <div className="pagos-vacio"><Clock size={25} /><p>Consultando pagos...</p></div>
          ) : datos.pagos.length === 0 ? (
            <div className="pagos-vacio"><Receipt size={25} /><p>Aún no hay pagos registrados.</p></div>
          ) : (
            <div className="pagos-lista">
              {datos.pagos.map((p) => (
                <article className="pagos-item" key={p.idPago}>
                  <div className="pagos-item-icono"><CreditCard size={19} /></div>
                  <div className="pagos-item-info">
                    <strong>{moneda(p.monto)}</strong>
                    <span>{p.medio === "TRANSFERENCIA" ? "Transferencia bancaria (ACH) · Stripe" : "Tarjeta · Stripe"}</span>
                    <small>{formatoFecha(p.fechaConfirmacion || p.fechaCreacion)}</small>
                  </div>
                  <div className="pagos-item-acciones">
                    <span className={`pagos-estado ${String(p.estado || "").toLowerCase()}`}>{ETIQUETA[p.estado] || p.estado}</span>
                    {(p.estado === "RECHAZADO" || p.estado === "PENDIENTE") && p.observacion && <small>{p.observacion}</small>}
                  </div>
                </article>
              ))}
            </div>
          )}
        </section>
        <footer className="pagos-footer">
          <button type="button" className="pagos-boton-secundario" onClick={() => { onActualizar?.(); onCerrar(); }}>Cerrar</button>
        </footer>
      </section>
    </div>
  );
}

export default Pagos;
