import { useEffect, useMemo, useState } from "react";
import { apiFetch, eventosApi, solicitudesServicioApi } from "../services/api";
import {
  CalendarDays,
  Ticket,
  Store,
  Users,
  ChartNoAxesCombined,
  RefreshCw,
  Download,
  TrendingUp,
  PieChart,
  ArrowUpRight,
} from "lucide-react";

import { API_ORIGIN } from "../config";
const API_REPORTES = `${API_ORIGIN}/api/reportes/resumen`;
const API_PDF = `${API_ORIGIN}/api/reportes/pdf`;

const COLORES = [
  "#7B1FA2",
  "#F0C24B",
  "#C58BE0",
  "#D0364B",
  "#3FA7A0",
  "#8E8AF0",
];

const num = (v) => Number(v || 0).toLocaleString("es-CO");
const moneda = (v) =>
  new Intl.NumberFormat("es-CO", {
    style: "currency",
    currency: "COP",
    maximumFractionDigits: 0,
  }).format(Number(v || 0));

function etiquetaMes(clave) {
  const texto = String(clave);
  const m = texto.match(/(\d{4})-(\d{2})/);
  if (m) {
    return new Date(Number(m[1]), Number(m[2]) - 1, 1)
      .toLocaleDateString("es-CO", { month: "short" })
      .replace(".", "");
  }
  return texto.length > 4 ? texto.slice(0, 3) : texto;
}

function fechaCorta(valor) {
  if (!valor) return "—";
  const d = new Date(`${String(valor).slice(0, 10)}T00:00:00`);
  return Number.isNaN(d.getTime())
    ? "—"
    : d
        .toLocaleDateString("es-CO", {
          day: "2-digit",
          month: "short",
          year: "numeric",
        })
        .replace(".", "");
}

function claseEstado(estado = "") {
  const e = estado.toLowerCase();
  if (e.includes("confirm") || e.includes("aprob") || e.includes("complet"))
    return "ok";
  if (e.includes("cancel") || e.includes("rechaz")) return "mal";
  return "pend";
}

function Kpi({ titulo, valor, nota, icono: Icono }) {
  return (
    <article className="rpt-kpi">
      <span className="rpt-kpi-icono">
        <Icono size={26} strokeWidth={1.6} />
      </span>
      <div>
        <small>{titulo}</small>
        <strong>{valor}</strong>
        <em>{nota}</em>
      </div>
    </article>
  );
}

function GraficoLinea({ datos }) {
  const puntos = Object.entries(datos || {}).map(([k, v]) => [
    k,
    Number(v) || 0,
  ]);

  if (puntos.length === 0) {
    return <p className="rpt-vacio">Aún no hay datos para graficar.</p>;
  }

  const W = 400,
    H = 190,
    izq = 30,
    abajo = 26,
    arriba = 12,
    der = 10;
  const max = Math.max(...puntos.map(([, v]) => v), 1);
  const tope = Math.ceil(max / 10) * 10 || 10;
  const paso = puntos.length > 1 ? (W - izq - der) / (puntos.length - 1) : 0;
  const xy = puntos.map(([k, v], i) => [
    izq + (puntos.length > 1 ? i * paso : (W - izq - der) / 2),
    arriba + (1 - v / tope) * (H - arriba - abajo),
    k,
    v,
  ]);
  const linea = xy.map(([x, y], i) => `${i ? "L" : "M"}${x},${y}`).join(" ");
  const area = `${linea} L${xy[xy.length - 1][0]},${H - abajo} L${xy[0][0]},${H - abajo} Z`;

  return (
    <svg
      className="rpt-grafico"
      viewBox={`0 0 ${W} ${H}`}
      role="img"
      aria-label="Gráfico por mes"
    >
      {[0, 0.25, 0.5, 0.75, 1].map((f) => {
        const y = arriba + (1 - f) * (H - arriba - abajo);
        return (
          <g key={f}>
            <line className="rejilla" x1={izq} x2={W - der} y1={y} y2={y} />
            <text x={izq - 6} y={y + 4} textAnchor="end">
              {Math.round(tope * f)}
            </text>
          </g>
        );
      })}
      <path className="area" d={area} />
      <path className="linea" d={linea} />
      {xy.map(([x, y, k, v]) => (
        <g key={k}>
          <circle className="punto" cx={x} cy={y} r="4">
            <title>{`${k}: ${v}`}</title>
          </circle>
          <text x={x} y={H - 8} textAnchor="middle">
            {etiquetaMes(k)}
          </text>
        </g>
      ))}
    </svg>
  );
}

function Dona({ datos }) {
  const items = Object.entries(datos || {})
    .map(([k, v]) => [k, Number(v) || 0])
    .filter(([, v]) => v > 0);
  const total = items.reduce((t, [, v]) => t + v, 0);

  if (total === 0)
    return <p className="rpt-vacio">Aún no hay reservas registradas.</p>;

  const r = 54,
    c = 2 * Math.PI * r;
  let acumulado = 0;

  return (
    <div className="rpt-dona-caja">
      <div className="rpt-dona">
        <svg
          viewBox="0 0 140 140"
          width="138"
          height="138"
          role="img"
          aria-label="Estado de reservas"
        >
          <circle
            cx="70"
            cy="70"
            r={r}
            fill="none"
            stroke="rgba(150,100,190,.15)"
            strokeWidth="22"
          />
          {items.map(([k, v], i) => {
            const largo = (v / total) * c;
            const el = (
              <circle
                key={k}
                cx="70"
                cy="70"
                r={r}
                fill="none"
                stroke={COLORES[i % COLORES.length]}
                strokeWidth="22"
                strokeDasharray={`${largo} ${c - largo}`}
                strokeDashoffset={-acumulado}
              />
            );
            acumulado += largo;
            return el;
          })}
        </svg>
        <div className="rpt-dona-centro">
          <strong>{num(total)}</strong>
          <small>Reservas</small>
        </div>
      </div>
      <ul className="rpt-leyenda">
        {items.map(([k, v], i) => (
          <li key={k}>
            <i style={{ background: COLORES[i % COLORES.length] }} />
            {k
              .replaceAll("_", " ")
              .toLowerCase()
              .replace(/^./, (s) => s.toUpperCase())}
            <b>
              {Math.round((v / total) * 100)}% ({v})
            </b>
          </li>
        ))}
      </ul>
    </div>
  );
}

function Distribucion({ datos }) {
  const items = Object.entries(datos || {})
    .map(([k, v]) => [k, Number(v) || 0])
    .filter(([, v]) => v > 0);
  const max = Math.max(...items.map(([, v]) => v), 1);

  if (items.length === 0)
    return <p className="rpt-vacio">Sin datos registrados.</p>;

  return (
    <div className="rpt-lista">
      {items.map(([k, v]) => (
        <div className="rpt-lista-item" key={k}>
          <div className="cab">
            <span>{k.replaceAll("_", " ")}</span>
            <b>{num(v)}</b>
          </div>
          <div className="pista">
            <i style={{ width: `${(v / max) * 100}%` }} />
          </div>
        </div>
      ))}
    </div>
  );
}

export default function Reportes() {
  const [resumen, setResumen] = useState(null);
  const [eventos, setEventos] = useState([]);
  const [servicios, setServicios] = useState(null);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState("");
  const [descargandoPdf, setDescargandoPdf] = useState(false);
  const [errorPdf, setErrorPdf] = useState("");

  const consultarReportes = async () => {
    try {
      setCargando(true);
      setError("");

      const [respuesta, lista, resumenServicios] = await Promise.all([
        apiFetch(API_REPORTES),
        eventosApi.listar().catch(() => []),
        solicitudesServicioApi.resumen().catch(() => null),
      ]);
      setServicios(resumenServicios);

      if (!respuesta.ok)
        throw new Error(`Error del servidor: ${respuesta.status}`);

      setResumen(await respuesta.json());
      setEventos(Array.isArray(lista) ? lista : []);
    } catch (err) {
      console.error("Error al consultar los reportes:", err);
      setError(
        "No fue posible consultar los reportes. Verifica que el backend esté funcionando.",
      );
    } finally {
      setCargando(false);
    }
  };

  const descargarReportePdf = async () => {
    try {
      setDescargandoPdf(true);
      setErrorPdf("");

      const respuesta = await apiFetch(API_PDF);
      if (!respuesta.ok)
        throw new Error(
          `No fue posible generar el PDF. Código: ${respuesta.status}`,
        );

      if (
        !(respuesta.headers.get("content-type") || "").includes(
          "application/pdf",
        )
      ) {
        throw new Error("El servidor no devolvió un archivo PDF válido.");
      }

      const archivo = await respuesta.blob();
      if (archivo.size === 0) throw new Error("El archivo PDF está vacío.");

      const url = window.URL.createObjectURL(archivo);
      const enlace = document.createElement("a");
      enlace.href = url;
      enlace.download = "reporte-eventrix.pdf";
      document.body.appendChild(enlace);
      enlace.click();
      enlace.remove();
      window.setTimeout(() => window.URL.revokeObjectURL(url), 1000);
    } catch (err) {
      console.error("Error al descargar el PDF:", err);
      setErrorPdf(err.message || "No fue posible descargar el reporte PDF.");
    } finally {
      setDescargandoPdf(false);
    }
  };

  useEffect(() => {
    let activo = true;

    const cargarInicial = async () => {
      try {
        const [respuesta, lista, resumenServicios] = await Promise.all([
          apiFetch(API_REPORTES),
          eventosApi.listar().catch(() => []),
          solicitudesServicioApi.resumen().catch(() => null),
        ]);

        if (!respuesta.ok) {
          throw new Error(`Error del servidor: ${respuesta.status}`);
        }

        const datos = await respuesta.json();

        if (activo) {
          setServicios(resumenServicios);
          setResumen(datos);
          setEventos(Array.isArray(lista) ? lista : []);
          setError("");
        }
      } catch (err) {
        if (activo) {
          console.error("Error al consultar los reportes:", err);
          setError(
            "No fue posible consultar los reportes. Verifica que el backend esté funcionando.",
          );
        }
      } finally {
        if (activo) {
          setCargando(false);
        }
      }
    };

    cargarInicial();

    return () => {
      activo = false;
    };
  }, []);

  const datos = resumen || {};
  const reservas = datos.reservas || {};
  const proveedores = datos.proveedores || {};
  const invitados = datos.invitados || {};

  // Estimación simple: promedio de los últimos 3 meses con datos.
  const prediccion = useMemo(() => {
    const valores = Object.values(datos.eventosPorMes || {})
      .map(Number)
      .filter((v) => !Number.isNaN(v));
    if (valores.length < 2) return null;
    const ultimos = valores.slice(-3);
    const estimado = Math.round(
      ultimos.reduce((t, v) => t + v, 0) / ultimos.length,
    );
    const ultimo = valores[valores.length - 1];
    return {
      estimado,
      pct: ultimo > 0 ? Math.round(((estimado - ultimo) / ultimo) * 100) : null,
      barras: valores.slice(-6),
    };
  }, [datos.eventosPorMes]);

  const recientes = useMemo(
    () =>
      [...eventos]
        .sort((a, b) =>
          String(b.fecha || "").localeCompare(String(a.fecha || "")),
        )
        .slice(0, 5),
    [eventos],
  );

  if (cargando) {
    return (
      <section className="rpt">
        <div className="rpt-card rpt-vacio">
          <RefreshCw size={28} /> <h3>Cargando reportes...</h3>
          <p>Estamos consultando los indicadores de EVENTRIX.</p>
        </div>
      </section>
    );
  }

  if (error) {
    return (
      <section className="rpt">
        <div className="rpt-card rpt-vacio">
          <ChartNoAxesCombined size={32} />
          <h3>No se pudieron cargar los reportes</h3>
          <p>{error}</p>
          <button type="button" className="rpt-btn" onClick={consultarReportes}>
            <RefreshCw size={17} /> Intentar nuevamente
          </button>
        </div>
      </section>
    );
  }

  const maxBarra = prediccion ? Math.max(...prediccion.barras, 1) : 1;

  return (
    <section className="rpt">
      <div className="rpt-cabecera">
        <div>
          <h2>
            <ChartNoAxesCombined size={32} /> Reportes
          </h2>
          <p>Análisis, estadísticas y predicciones de tus eventos</p>
        </div>
        <div className="rpt-acciones">
          <button type="button" className="rpt-btn" onClick={consultarReportes}>
            <RefreshCw size={17} /> Actualizar
          </button>
          <button
            type="button"
            className="rpt-btn oro"
            onClick={descargarReportePdf}
            disabled={descargandoPdf}
          >
            <Download size={17} />{" "}
            {descargandoPdf ? "Generando..." : "Generar reporte"}
          </button>
        </div>
      </div>

      {errorPdf && <p className="error-message">{errorPdf}</p>}

      <div className="rpt-kpis">
        <Kpi
          titulo="Eventos"
          valor={num(datos.totalEventos)}
          nota="Eventos registrados"
          icono={CalendarDays}
        />
        <Kpi
          titulo="Reservas"
          valor={num(reservas.totalReservas)}
          nota="Reservas registradas"
          icono={Ticket}
        />
        <Kpi
          titulo="Proveedores"
          valor={num(proveedores.totalProveedores)}
          nota={`${num(proveedores.proveedoresActivos)} activos`}
          icono={Store}
        />
        <Kpi
          titulo="Invitados"
          valor={num(datos.totalInvitados)}
          nota="Invitados estimados"
          icono={Users}
        />
      </div>

      <div className="rpt-rejilla">
        <article className="rpt-card">
          <h3>
            <ChartNoAxesCombined size={20} /> Eventos por mes
          </h3>
          <GraficoLinea datos={datos.eventosPorMes} />
        </article>

        <article className="rpt-card">
          <h3>
            <PieChart size={20} /> Estado de reservas
          </h3>
          <Dona datos={reservas.reservasPorEstado} />
        </article>

        <article className="rpt-card rpt-prediccion">
          <h3>
            <TrendingUp size={20} /> Predicción de eventos
          </h3>
          {prediccion ? (
            <>
              <div className="num">
                <strong>≈ {prediccion.estimado}</strong>
                <span>eventos el próximo mes</span>
              </div>
              <p>
                {prediccion.pct !== null && (
                  <>
                    <ArrowUpRight size={13} /> {prediccion.pct >= 0 ? "+" : ""}
                    {prediccion.pct}% frente al último mes.{" "}
                  </>
                )}
                Estimación basada en el promedio de tus últimos meses.
              </p>
              <div className="rpt-barras" aria-hidden="true">
                {prediccion.barras.map((v, i) => (
                  <i
                    key={i}
                    style={{ height: `${Math.max(12, (v / maxBarra) * 100)}%` }}
                  />
                ))}
              </div>
            </>
          ) : (
            <p className="rpt-vacio">
              Se necesitan al menos 2 meses de datos para estimar.
            </p>
          )}
        </article>
      </div>

      <article className="rpt-card">
        <h3>
          <CalendarDays size={20} /> Eventos recientes
        </h3>
        {recientes.length === 0 ? (
          <p className="rpt-vacio">No hay eventos registrados.</p>
        ) : (
          <div style={{ overflowX: "auto" }}>
            <table>
              <thead>
                <tr>
                  <th>Evento</th>
                  <th>Fecha</th>
                  <th>Invitados</th>
                  <th>Tipo</th>
                  <th>Estado</th>
                </tr>
              </thead>
              <tbody>
                {recientes.map((e) => (
                  <tr key={e.idEvento}>
                    <td>{e.nombre}</td>
                    <td>{fechaCorta(e.fecha)}</td>
                    <td>{num(e.numInvitados)}</td>
                    <td>{e.tipo || "—"}</td>
                    <td>
                      <span className={`evx-pildora ${claseEstado(e.estado)}`}>
                        {String(e.estado || "")
                          .replaceAll("_", " ")
                          .toLowerCase()
                          .replace(/^./, (s) => s.toUpperCase())}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </article>

      <div
        className="rpt-rejilla"
        style={{ gridTemplateColumns: "repeat(auto-fit, minmax(260px, 1fr))" }}
      >
        <article className="rpt-card">
          <h3>Eventos por estado</h3>
          <Distribucion datos={datos.eventosPorEstado} />
        </article>
        <article className="rpt-card">
          <h3>Eventos por tipo</h3>
          <Distribucion datos={datos.eventosPorTipo} />
        </article>
        <article className="rpt-card">
          <h3>Proveedores por categoría</h3>
          <Distribucion datos={proveedores.proveedoresPorCategoria} />
        </article>
        <article className="rpt-card">
          <h3>Invitados por estado</h3>
          <Distribucion datos={invitados.invitadosPorEstado} />
        </article>
      </div>

      {servicios && (
        <div
          className="rpt-rejilla"
          style={{
            gridTemplateColumns: "repeat(auto-fit, minmax(260px, 1fr))",
          }}
        >
          <article className="rpt-card">
            <h3>
              <Store size={20} /> Servicios contratados
            </h3>
            <div className="rpt-prediccion">
              <div className="num">
                <strong>{moneda(servicios.totalContratado)}</strong>
              </div>
              <p>Total en servicios confirmados, en ejecución y finalizados.</p>
            </div>
          </article>
          <article className="rpt-card">
            <h3>Solicitudes por estado</h3>
            <Distribucion
              datos={Object.fromEntries(
                (servicios.porEstado || []).map((x) => [x.estado, x.cantidad]),
              )}
            />
          </article>
          <article className="rpt-card">
            <h3>Contratado por categoría</h3>
            <Distribucion
              datos={Object.fromEntries(
                (servicios.porCategoria || []).map((x) => [
                  x.categoria,
                  x.cantidad,
                ]),
              )}
            />
          </article>
        </div>
      )}

      <div className="rpt-pie">
        <ChartNoAxesCombined size={17} />
        Última actualización:{" "}
        {datos.fechaGeneracion
          ? new Date(datos.fechaGeneracion).toLocaleString("es-CO")
          : "Fecha no disponible"}
      </div>
    </section>
  );
}
