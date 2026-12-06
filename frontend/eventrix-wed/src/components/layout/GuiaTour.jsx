import { useCallback, useEffect, useLayoutEffect, useState } from "react";
import { CircleHelp, X } from "lucide-react";
import "./GuiaTour.css";

const PASOS = {
  CLIENTE: [
    { titulo: "¡Bienvenido a EVENTRIX!", texto: "Te llevamos por cada sección para que veas qué puedes hacer en ella. Usa «Siguiente» y la guía abrirá cada pantalla por ti." },
    { id: "resumen", titulo: "Inicio", texto: "Tu resumen de un vistazo.", puntos: ["Ver cuántos eventos, reservas y pagos tienes", "Consultar lo próximo que viene", "Entrar rápido a las demás secciones"] },
    { id: "catalogo", titulo: "Servicios", texto: "Aquí encuentras todo lo que puedes contratar.", puntos: ["Filtrar por categoría, ciudad, departamento y precio", "Agregar servicios sueltos a tu selección", "Elegir combos de proveedores, con descuento si lo tienen", "Armar un paquete guiado para tu tipo de evento"] },
    { id: "seleccion", titulo: "Mi selección", texto: "Es tu carrito antes de contratar.", puntos: ["Revisar lo que elegiste y el total", "Quitar servicios o un combo completo", "Escoger tu evento y la fecha", "Enviar la solicitud a cada proveedor"] },
    { id: "eventos", titulo: "Mis eventos", texto: "Todo tu evento en una sola vista.", puntos: ["Crear un evento con nombre, fecha, lugar y número de invitados", "Editar o eliminar eventos existentes", "Ver el estado de cada evento"] },
    { id: "reservas", titulo: "Reservas", texto: "El seguimiento de cada servicio contratado.", puntos: ["Ver si el proveedor aceptó o rechazó", "Pagar el anticipo del 50 %", "Con el anticipo se habilita el chat con el proveedor", "Con el anticipo también se programan visitas"] },
    { id: "pagos", titulo: "Mis pagos", texto: "Tus pagos seguros con tarjeta.", puntos: ["Pagar anticipos y saldos pendientes", "Consultar tu historial de pagos", "Ver qué falta por pagar de cada reserva"] },
    { id: "invitados", titulo: "Invitados", texto: "Organiza a tus invitados y mesas.", puntos: ["Agregar invitados uno por uno", "Asignarlos a mesas (puedes crear más mesas y cambiar su capacidad)", "Ver cuántos confirmaron", "Descargar el reporte de invitados"] },
    { id: "facturas", titulo: "Facturas", texto: "Tus comprobantes.", puntos: ["Ver las facturas de tus pagos", "Descargarlas cuando las necesites"] },
    { titulo: "¡Todo listo!", texto: "Si en algún momento te pierdes, toca el botón de ayuda abajo a la derecha para ver esta guía otra vez." },
  ],
  PROVEEDOR: [
    { titulo: "¡Bienvenido a EVENTRIX!", texto: "Te llevamos por cada sección para que veas qué puedes hacer en ella. Usa «Siguiente» y la guía abrirá cada pantalla por ti." },
    { id: "resumen", titulo: "Inicio", texto: "El resumen de tu negocio.", puntos: ["Ver tus reservas y tus ingresos", "Revisar lo pendiente por atender"] },
    { id: "servicios", titulo: "Servicios y combos", texto: "Aquí publicas lo que ofreces. Arriba tienes dos pestañas grandes.", puntos: ["«Mis servicios»: crear un servicio con foto, precio, descripción y lo que incluye", "Solo puedes publicar en las categorías que elegiste", "«Mis combos»: crear un paquete con servicios propios (cada uno con su foto y precio)", "En un combo, el descuento es opcional", "Activar, editar o eliminar lo que ya publicaste"] },
    { id: "reservas", titulo: "Reservas", texto: "Las solicitudes de tus clientes.", puntos: ["Aceptar o rechazar cada solicitud", "Ver el estado del anticipo del 50 %", "Con el anticipo se habilita el chat y las visitas con el cliente"] },
    { id: "mis-liquidaciones", titulo: "Mis liquidaciones", texto: "Lo que recibes por tu trabajo.", puntos: ["Ver cuánto te corresponde por cada reserva (90 % del valor)", "La comisión de la plataforma ya viene descontada", "Consultar el estado de cada liquidación"] },
    { id: "configuracion", titulo: "Configuración", texto: "Tu perfil y tu cuenta.", puntos: ["Actualizar tus datos y tu contraseña", "Cambiar entre modo claro y oscuro", "Revisar tu cuenta de cobro"] },
    { titulo: "¡Todo listo!", texto: "Si lo necesitas, toca el botón de ayuda abajo a la derecha para ver esta guía otra vez." },
  ],
};

export default function GuiaTour({ rol, usuarioId, navegar }) {
  const pasos = PASOS[rol];
  const clave = `eventrix_guia_${rol}_${usuarioId}`;
  const [abierta, setAbierta] = useState(false);
  const [paso, setPaso] = useState(0);
  const [caja, setCaja] = useState(null);

  // Primera vez: se abre sola (esperando a que cierre el modal de bienvenida).
  useEffect(() => {
    if (!pasos) return undefined;
    let visto = false;
    try { visto = localStorage.getItem(clave) === "1"; } catch { /* sin almacenamiento */ }
    if (visto) return undefined;
    const t = setInterval(() => {
      if (!document.querySelector(".eventrix-bienvenida-overlay")) {
        clearInterval(t);
        setPaso(0);
        setAbierta(true);
      }
    }, 800);
    return () => clearInterval(t);
  }, [clave, pasos]);

  const actual = pasos?.[paso];

  useEffect(() => {
    if (abierta && actual?.id && navegar) {
      navegar(actual.id);
      window.scrollTo({ top: 0, behavior: "smooth" });
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [abierta, paso]);

  const medir = useCallback(() => {
    if (!actual?.id) { setCaja(null); return; }
    const el = document.querySelector(`[data-guia="${actual.id}"]`);
    const r = el?.getBoundingClientRect();
    setCaja(r && r.width > 0 && r.height > 0 ? { x: r.left, y: r.top, w: r.width, h: r.height } : null);
  }, [actual]);

  useLayoutEffect(() => {
    if (!abierta) return undefined;
    const t = setTimeout(medir, 350);
    window.addEventListener("resize", medir);
    return () => { clearTimeout(t); window.removeEventListener("resize", medir); };
  }, [abierta, medir]);

  if (!pasos) return null;

  function cerrar() {
    try { localStorage.setItem(clave, "1"); } catch { /* sin almacenamiento */ }
    setAbierta(false);
  }

  const ultimo = paso === pasos.length - 1;
  const margen = 6;
  return (
    <>
      {abierta && (
        <div className="evx-guia" role="dialog" aria-modal="true" aria-label="Guía de uso">
          {caja && actual.id ? (
            <div
              className="evx-guia-foco"
              style={{ top: caja.y - margen, left: caja.x - margen, width: caja.w + margen * 2, height: caja.h + margen * 2 }}
            />
          ) : (
            <div className="evx-guia-fondo" />
          )}
          <div className={`evx-guia-tarjeta ${actual.id ? "lateral" : "centro"}`}>
            <button type="button" className="evx-guia-x" onClick={cerrar} aria-label="Cerrar guía"><X size={16} /></button>
            <small>Paso {paso + 1} de {pasos.length}</small>
            <h3>{actual.titulo}</h3>
            <p>{actual.texto}</p>
            {actual.puntos && (
              <ul className="evx-guia-puntos-lista">
                {actual.puntos.map((t) => <li key={t}>{t}</li>)}
              </ul>
            )}
            <div className="evx-guia-puntos" aria-hidden="true">
              {pasos.map((_, i) => <i key={i} className={i === paso ? "on" : ""} />)}
            </div>
            <div className="evx-guia-botones">
              {!ultimo && <button type="button" className="evx-guia-saltar" onClick={cerrar}>Saltar</button>}
              {paso > 0 && <button type="button" className="evx-guia-ant" onClick={() => setPaso(paso - 1)}>Anterior</button>}
              <button type="button" className="evx-guia-sig" onClick={() => (ultimo ? cerrar() : setPaso(paso + 1))}>
                {ultimo ? "Entendido" : "Siguiente"}
              </button>
            </div>
          </div>
        </div>
      )}
      {!abierta && (
        <button
          type="button"
          className="evx-guia-ayuda"
          title="Ver la guía de uso"
          aria-label="Ver la guía de uso"
          onClick={() => { setPaso(0); setAbierta(true); }}
        >
          <CircleHelp size={26} />
        </button>
      )}
    </>
  );
}
