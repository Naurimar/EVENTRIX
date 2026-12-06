// Guardia global de campos EVENTRIX.
// Impide escribir caracteres no permitidos en TODOS los formularios:
//   - números: cédula, documento, NIT, teléfono, cantidades, invitados, mesas, capacidad
//   - letras (con tildes y ñ) y espacios: nombres y apellidos
//   - decimales: precios, montos, valores, presupuesto, tarifa, abonos
// El tipo se deduce del nombre / etiqueta / placeholder del campo. Para forzarlo en un campo
// concreto se puede usar el atributo  data-validar="numeros|letras|decimal|libre".
// Esto NO reemplaza la validación del backend (que sigue siendo obligatoria).

const LIBRE = /(buscar|search|contrase|clave|correo|email|mensaje|motivo|nota|descrip|direcci|ubicaci|referencia|comprobante|url|banco|observaci|tem[aá]tica|restricci|comentario)/i;
const TEXTO_MIXTO = /(servicio|evento|paquete|espacio|empresa|plantilla|tipo|proveedor|usuario|banco|raz[oó]n)/i;
const NUMEROS = /(tel[eé]fono|celular|c[eé]dula|documento|\bnit\b|d[ií]gito|invitados|cantidad|\bcant\b|capacidad|n[uú]mero de mesa|\bmesa\b|[uú]ltimos 4|id del)/i;
const DECIMAL = /(precio|monto|valor|presupuesto|tarifa|abono|saldo)/i;
const LETRAS = /(nombre|apellido|titular|representante)/i;

function textoDelCampo(el) {
  let etiqueta = "";
  if (el.id) {
    const l = document.querySelector(`label[for="${CSS.escape(el.id)}"]`);
    if (l) etiqueta = l.textContent;
  }
  if (!etiqueta) {
    const padre = el.closest("label");
    if (padre) etiqueta = padre.textContent;
  }
  return `${el.name || ""} ${el.id || ""} ${el.placeholder || ""} ${el.getAttribute("aria-label") || ""} ${String(etiqueta).slice(0, 90)}`;
}

export function tipoDeCampo(el) {
  if (!(el instanceof HTMLInputElement)) return "libre";
  const forzado = el.dataset.validar;
  if (forzado) return forzado;
  const t = el.type;
  if (["password", "email", "search", "file", "checkbox", "radio", "date", "time", "datetime-local", "hidden", "url", "color", "range"].includes(t)) return "libre";
  const txt = textoDelCampo(el);
  if (LIBRE.test(txt)) return "libre";
  if (NUMEROS.test(txt) || t === "tel") return "numeros";
  if (DECIMAL.test(txt)) return "decimal";
  if (LETRAS.test(txt) && !TEXTO_MIXTO.test(txt)) return "letras";
  return "libre";
}

function limpiar(tipo, v) {
  if (tipo === "numeros") return v.replace(/\D/g, "");
  if (tipo === "letras") return v.replace(/[^A-Za-zÁÉÍÓÚÜÑáéíóúüñ ]/g, "").replace(/ {2,}/g, " ");
  if (tipo === "decimal") {
    let s = v.replace(",", ".").replace(/[^0-9.]/g, "");
    const i = s.indexOf(".");
    if (i !== -1) s = s.slice(0, i + 1) + s.slice(i + 1).replace(/\./g, "").slice(0, 2);
    return s;
  }
  return v;
}

// ---------------------------------------------------------------------------
// Aviso flotante: cuando se bloquea un carácter, se muestra una señal junto al campo
// para que quien escribe sepa por qué no aparece lo que tecleó.
// ---------------------------------------------------------------------------
const MENSAJES = {
  numeros: "Solo se permiten números en este campo.",
  letras: "Solo se permiten letras y espacios en este campo.",
  decimal: "Solo se permiten números (usa punto para los decimales, máximo 2).",
};

let avisoActual = null;
let avisoTemporizador = null;

function mostrarAviso(el, mensaje) {
  if (!avisoActual) {
    avisoActual = document.createElement("div");
    avisoActual.className = "evx-aviso-tecla";
    avisoActual.setAttribute("role", "status");
    document.body.appendChild(avisoActual);
  }
  avisoActual.textContent = "⚠ " + mensaje;
  const caja = el.getBoundingClientRect();
  avisoActual.style.left = Math.max(8, caja.left) + "px";
  // Debajo del campo; si no cabe, encima.
  const debajo = caja.bottom + 6;
  avisoActual.style.top = (debajo + 34 > window.innerHeight ? Math.max(8, caja.top - 36) : debajo) + "px";
  avisoActual.classList.add("visible");
  el.classList.remove("evx-sacudir");
  void el.offsetWidth;
  el.classList.add("evx-sacudir");
  clearTimeout(avisoTemporizador);
  avisoTemporizador = setTimeout(() => {
    avisoActual?.classList.remove("visible");
    el.classList.remove("evx-sacudir");
  }, 2400);
}

const asignar = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;

function alEscribir(e) {
  const el = e.target;
  if (!(el instanceof HTMLInputElement) || e.isComposing || el.type === "number") return;
  const tipo = tipoDeCampo(el);
  if (tipo === "libre") return;
  const actual = el.value;
  const limpio = limpiar(tipo, actual);
  if (limpio === actual) return;
  mostrarAviso(el, MENSAJES[tipo] || "Carácter no permitido.");
  // Se corrige el valor antes de que React lo vea.
  e.stopImmediatePropagation();
  const pos = Math.max(0, (el.selectionStart ?? actual.length) - (actual.length - limpio.length));
  asignar.call(el, limpio);
  try { el.setSelectionRange(pos, pos); } catch { /* algunos tipos no admiten selección */ }
  el.dispatchEvent(new Event("input", { bubbles: true }));
}

// Campos type="number": se bloquean e, E, +, - y (si no son decimales) . y ,
function alPresionar(e) {
  const el = e.target;
  if (!(el instanceof HTMLInputElement) || el.type !== "number" || e.ctrlKey || e.metaKey) return;
  const txt = textoDelCampo(el);
  const decimal = DECIMAL.test(txt) && !NUMEROS.test(txt);
  const prohibidas = ["e", "E", "+", "-"];
  if (!decimal) prohibidas.push(".", ",");
  if (prohibidas.includes(e.key)) {
    e.preventDefault();
    mostrarAviso(el, decimal ? MENSAJES.decimal : MENSAJES.numeros);
  }
}

// ---------------------------------------------------------------------------
// Validación al enviar: muestra el mensaje DEBAJO de cada campo inválido y bloquea el envío.
// Solo revisa formato (los campos opcionales vacíos se aceptan; los obligatorios llevan "required").
// ---------------------------------------------------------------------------
const CORREO = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;
const LETRAS_OK = /^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+(?:[ '-][A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)*$/;
const DECIMAL_OK = /^\d+(\.\d{1,2})?$/;

function mensajeDeError(el) {
  const valor = (el.value ?? "").trim();
  const requerido = el.required || el.getAttribute("aria-required") === "true";
  if (el instanceof HTMLSelectElement) return requerido && !valor ? "Selecciona una opción." : "";
  if (el instanceof HTMLTextAreaElement) return requerido && !valor ? "Este campo es obligatorio." : "";
  if (!(el instanceof HTMLInputElement) || ["checkbox", "radio", "file", "hidden", "submit", "button"].includes(el.type)) return "";
  if (!valor) return requerido ? "Este campo es obligatorio." : "";
  const txt = textoDelCampo(el);
  if (el.type === "email" || /correo|e-?mail/i.test(el.name || "")) return CORREO.test(valor) ? "" : "Escribe un correo válido, por ejemplo nombre@dominio.com.";
  const tipo = tipoDeCampo(el);
  if (tipo === "numeros") {
    if (!/^\d+$/.test(valor)) return "Este campo solo admite números.";
    if (/tel[eé]fono|celular/i.test(txt) && (valor.length < 7 || valor.length > 15)) return "El teléfono debe tener entre 7 y 15 dígitos.";
    if (/c[eé]dula|documento|\bnit\b/i.test(txt) && (valor.length < 5 || valor.length > 15)) return "El documento debe tener entre 5 y 15 dígitos.";
    return "";
  }
  if (tipo === "letras") return LETRAS_OK.test(valor) && valor.length >= 2 ? "" : "Este campo solo admite letras y espacios (mínimo 2).";
  if (tipo === "decimal") return DECIMAL_OK.test(valor) ? "" : "Escribe un valor numérico válido (máximo 2 decimales).";
  return "";
}

function ponerError(el, mensaje) {
  let aviso = el.nextElementSibling;
  if (!(aviso && aviso.dataset && aviso.dataset.evxError)) {
    aviso = document.createElement("small");
    aviso.dataset.evxError = "1";
    aviso.className = "evx-error-campo";
    aviso.setAttribute("role", "alert");
    el.insertAdjacentElement("afterend", aviso);
  }
  aviso.textContent = mensaje;
  el.setAttribute("aria-invalid", "true");
}

function quitarError(el) {
  const aviso = el.nextElementSibling;
  if (aviso && aviso.dataset && aviso.dataset.evxError) aviso.remove();
  el.removeAttribute("aria-invalid");
}

function alEnviar(e) {
  const form = e.target;
  if (!(form instanceof HTMLFormElement) || form.dataset.sinGuardia) return;
  let primero = null;
  form.querySelectorAll("input, select, textarea").forEach((el) => {
    if (el.disabled || el.type === "hidden") return;
    const msg = mensajeDeError(el);
    if (msg) {
      ponerError(el, msg);
      if (!primero) primero = el;
    } else {
      quitarError(el);
    }
  });
  if (primero) {
    e.preventDefault();
    e.stopImmediatePropagation();
    primero.focus();
  }
}

function alCorregir(e) {
  const el = e.target;
  if (el instanceof HTMLElement && el.getAttribute("aria-invalid") === "true") {
    const msg = el instanceof HTMLInputElement || el instanceof HTMLSelectElement || el instanceof HTMLTextAreaElement ? mensajeDeError(el) : "";
    if (!msg) quitarError(el);
  }
}

let instalada = false;
export function instalarGuardiaCampos() {
  if (instalada || typeof document === "undefined") return;
  instalada = true;
  document.addEventListener("input", alEscribir, true);
  document.addEventListener("keydown", alPresionar, true);
  document.addEventListener("submit", alEnviar, true);
  document.addEventListener("input", alCorregir, false);
  document.addEventListener("change", alCorregir, false);
  const estilo = document.createElement("style");
  estilo.textContent = ".evx-aviso-tecla{position:fixed;z-index:99999;max-width:320px;padding:7px 12px;border-radius:10px;background:#3b0a56;color:#fff;font:600 12px/1.3 Inter,Arial,sans-serif;box-shadow:0 6px 18px rgba(40,5,60,.3);opacity:0;pointer-events:none;transition:opacity .15s}.evx-aviso-tecla.visible{opacity:1}@keyframes evx-sacudir{0%,100%{transform:translateX(0)}25%{transform:translateX(-3px)}75%{transform:translateX(3px)}}.evx-sacudir{animation:evx-sacudir .25s;border-color:#d9a21b!important}.evx-error-campo{display:block;color:#b3261e;font-size:12px;margin-top:4px;line-height:1.3}[aria-invalid=true]{border-color:#b3261e!important}";
  document.head.appendChild(estilo);
}
