import { useEffect, useRef, useState } from "react";
import { ShieldCheck, X } from "lucide-react";
import "./PoliticaPrivacidad.css";

/* Texto completo de la política de privacidad y tratamiento de datos personales de EVENTRIX. */
export function TextoPolitica() {
  return (
    <div className="pol-texto">
      <p><em>Última actualización: diciembre de 2026.</em></p>

      <h4>1. Quién es el responsable</h4>
      <p>
        EVENTRIX es una plataforma de gestión de eventos que conecta a clientes que organizan un evento con
        proveedores de servicios (lugares, catering, música, decoración, fotografía y otros). EVENTRIX es el
        responsable del tratamiento de los datos personales que se recogen a través de la plataforma. Puedes
        escribirnos para cualquier asunto sobre tus datos desde la sección «Configuración» de tu cuenta o
        respondiendo a los correos que te enviamos.
      </p>

      <h4>2. Marco legal</h4>
      <p>
        Tratamos tus datos conforme a la Ley 1581 de 2012 (protección de datos personales), el Decreto 1377 de
        2013 (hoy compilado en el Decreto 1074 de 2015) y las demás normas que los modifiquen, así como las
        normas tributarias y de facturación electrónica de la DIAN que nos sean aplicables.
      </p>

      <h4>3. Qué datos recogemos</h4>
      <ul>
        <li><b>Cuenta:</b> nombre, correo electrónico, contraseña (guardada cifrada), rol (cliente o proveedor), departamento y ciudad.</li>
        <li><b>Clientes:</b> teléfono, datos de sus eventos (nombre, fecha, lugar, número de invitados), servicios seleccionados, reservas, pagos y facturas.</li>
        <li><b>Invitados de un evento:</b> nombre, teléfono, confirmación de asistencia, mesa asignada y, de forma opcional, restricciones dietéticas.</li>
        <li><b>Proveedores:</b> teléfono de contacto, tipo de persona, nombre o razón social, tipo y número de documento, NIT con dígito de verificación, datos del representante legal y los documentos que adjuntan para su verificación (cédula, RUT y, si aplica, Cámara de Comercio), además de los servicios, fotos y videos que publican.</li>
        <li><b>Comunicaciones:</b> mensajes del chat de una reserva, visitas coordinadas y notificaciones.</li>
        <li><b>Pagos:</b> los pagos con tarjeta los procesa Stripe. EVENTRIX no almacena números de tarjeta; solo guarda el estado y el valor de cada pago.</li>
      </ul>

      <h4>4. Datos sensibles y de la DIAN</h4>
      <p>
        Los documentos de identidad, el RUT y el NIT son información tributaria y de identificación que
        manejamos con especial cuidado. Se usan únicamente para verificar al proveedor, emitir y conservar
        facturas, calcular y liquidar comisiones y cumplir obligaciones ante la DIAN y otras autoridades.
        Las restricciones dietéticas de los invitados pueden revelar información de salud o creencias, por
        lo que son siempre opcionales y solo se usan para planear el servicio de alimentación del evento.
        Tienes derecho a no responder preguntas sobre datos sensibles.
      </p>

      <h4>5. Para qué usamos tus datos</h4>
      <ul>
        <li>Crear y administrar tu cuenta y verificar a los proveedores.</li>
        <li>Mostrar servicios, gestionar solicitudes, reservas, anticipos (50 %) y pagos.</li>
        <li>Habilitar el chat y las visitas entre cliente y proveedor cuando se completa el anticipo.</li>
        <li>Emitir facturas, liquidar a los proveedores y cumplir obligaciones tributarias.</li>
        <li>Enviar notificaciones y correos del servicio (activación, recuperación de contraseña, estado de reservas).</li>
        <li>Mejorar la seguridad y el funcionamiento de la plataforma y generar reportes administrativos.</li>
      </ul>

      <h4>6. Con quién los compartimos</h4>
      <p>
        No vendemos tus datos. Los compartimos solo cuando es necesario: con el proveedor o el cliente de una
        reserva (nombre y datos de contacto necesarios para prestar el servicio), con Stripe para procesar pagos,
        con el servicio de correo para enviarte mensajes, con Google si decides iniciar sesión con tu cuenta de
        Google, y con autoridades como la DIAN cuando la ley lo exija. La comisión de la plataforma solo la
        ve el proveedor en sus liquidaciones.
      </p>

      <h4>7. Datos de tus invitados</h4>
      <p>
        Si registras invitados, declaras que cuentas con su autorización para tratar su nombre y teléfono con
        el único fin de organizar tu evento. No los usaremos para publicidad.
      </p>

      <h4>8. Tus derechos</h4>
      <p>
        Como titular puedes conocer, actualizar y rectificar tus datos; solicitar prueba de la autorización;
        pedir información sobre el uso que les damos; revocar la autorización y solicitar la supresión de tus
        datos cuando no exista un deber legal o contractual de conservarlos; y presentar quejas ante la
        Superintendencia de Industria y Comercio (SIC). Atenderemos tus solicitudes dentro de los plazos de ley.
      </p>

      <h4>9. Seguridad</h4>
      <p>
        Las contraseñas se almacenan cifradas, el acceso se controla por rol (cliente, proveedor o administrador)
        y los enlaces de activación y recuperación vencen y son de un solo uso. Aun así, ningún sistema es
        infalible: protege tu contraseña y no la compartas.
      </p>

      <h4>10. Cuánto tiempo conservamos los datos</h4>
      <p>
        Conservamos los datos mientras tu cuenta esté activa y durante el tiempo que exijan las normas
        tributarias, contables y comerciales para facturas, pagos y reservas. Después los eliminamos o
        anonimizamos.
      </p>

      <h4>11. Menores de edad</h4>
      <p>
        La plataforma está dirigida a personas mayores de edad. No recogemos de forma intencional datos de
        menores; si registras invitados menores, tú respondes por contar con la autorización de sus representantes.
      </p>

      <h4>12. Cambios a esta política</h4>
      <p>
        Si actualizamos esta política te lo informaremos en la plataforma. Seguir usando EVENTRIX después de ese aviso implica que aceptas
        la política actualizada.
      </p>
    </div>
  );
}

/** Casilla obligatoria de política: al tocarla se abre la política completa y, al aceptarla, queda marcada. */
export function CasillaPolitica({ aceptada, onCambio }) {
  const [abierta, setAbierta] = useState(false);

  return (
    <>
      <label className={`pol-check pol-check-registro ${aceptada ? "marcada" : ""}`}>
        <input
          type="checkbox"
          required
          checked={aceptada}
          aria-label="Política de privacidad"
          onClick={(e) => {
            if (!aceptada) {
              e.preventDefault();
              setAbierta(true);
            }
          }}
          onChange={(e) => onCambio(e.target.checked)}
        />
        <span>
          He leído y acepto la{" "}
          <button
            type="button"
            className="pol-enlace-pie"
            onClick={(e) => {
              e.preventDefault();
              setAbierta(true);
            }}
          >
            política de privacidad y tratamiento de datos
          </button>
          .
        </span>
      </label>
      {abierta && (
        <ModalPolitica
          requiereLeer
          onCerrar={() => setAbierta(false)}
          onAceptar={() => {
            onCambio(true);
            setAbierta(false);
          }}
        />
      )}
    </>
  );
}

/** Ventana flotante con la política completa. */
export function ModalPolitica({ onCerrar, onAceptar = null, requiereLeer = false }) {
  const caja = useRef(null);
  const [leida, setLeida] = useState(!requiereLeer);

  useEffect(() => {
    const el = caja.current;
    if (el && el.scrollHeight <= el.clientHeight + 4) setTimeout(() => setLeida(true), 0);
  }, []);

  function alDesplazar(e) {
    const el = e.currentTarget;
    if (el.scrollTop + el.clientHeight >= el.scrollHeight - 12) setLeida(true);
  }

  return (
    <div className="pol-fondo" role="presentation">
      <div className="pol-ventana" role="dialog" aria-modal="true" aria-labelledby="pol-titulo">
        <header className="pol-cab">
          <span><ShieldCheck size={22} /></span>
          <h3 id="pol-titulo">Política de privacidad y tratamiento de datos</h3>
          <button type="button" onClick={onCerrar} aria-label="Cerrar"><X size={18} /></button>
        </header>
        <div className="pol-cuerpo" ref={caja} onScroll={alDesplazar}>
          <TextoPolitica />
        </div>
        <footer className="pol-pie">
          {onAceptar ? (
            <>
              {!leida && <small>Desplázate hasta el final para poder aceptar.</small>}
              <button type="button" className="pol-btn sec" onClick={onCerrar}>Volver</button>
              <button type="button" className="pol-btn" disabled={!leida} onClick={onAceptar}>
                He leído y acepto
              </button>
            </>
          ) : (
            <button type="button" className="pol-btn" onClick={onCerrar}>Entendido</button>
          )}
        </footer>
      </div>
    </div>
  );
}

/** Pantalla flotante que aparece al enviar el registro: hay que aceptar la política para continuar. */
export function ConsentimientoPoliticas({ onCancelar, onContinuar, etiquetaBoton = "Aceptar y enviar" }) {
  const [aceptada, setAceptada] = useState(false);
  const [leyendo, setLeyendo] = useState(false);

  return (
    <>
      <div className="pol-fondo" role="presentation">
        <div className="pol-ventana pol-consent" role="dialog" aria-modal="true" aria-labelledby="pol-consent-titulo">
          <header className="pol-cab">
            <span><ShieldCheck size={22} /></span>
            <h3 id="pol-consent-titulo">Antes de continuar</h3>
            <button type="button" onClick={onCancelar} aria-label="Cerrar"><X size={18} /></button>
          </header>
          <div className="pol-consent-cuerpo">
            <p>
              Para crear tu cuenta en EVENTRIX necesitamos tratar tus datos personales, incluidos datos de
              identificación y tributarios (como el RUT y el NIT ante la DIAN). Lee la política y acéptala para
              continuar.
            </p>
            <label className="pol-check">
              <input
                type="checkbox"
                checked={aceptada}
                onChange={() => {
                  if (aceptada) setAceptada(false);
                  else setLeyendo(true);
                }}
              />
              <span>
                Acepto la <b>política de privacidad y el tratamiento de mis datos personales</b>.
              </span>
            </label>
            <button type="button" className="pol-enlace" onClick={() => setLeyendo(true)}>
              Leer la política completa
            </button>
          </div>
          <footer className="pol-pie">
            <button type="button" className="pol-btn sec" onClick={onCancelar}>Cancelar</button>
            <button type="button" className="pol-btn" disabled={!aceptada} onClick={onContinuar}>
              {etiquetaBoton}
            </button>
          </footer>
        </div>
      </div>
      {leyendo && (
        <ModalPolitica
          requiereLeer
          onCerrar={() => setLeyendo(false)}
          onAceptar={() => { setAceptada(true); setLeyendo(false); }}
        />
      )}
    </>
  );
}
