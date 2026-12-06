// Validaciones reutilizables de formularios EVENTRIX.
// Aplicar también validación equivalente en los DTO/servicios del backend.
export const patronesCampo = {
  soloNumeros: /^[0-9]+$/,
  letras: /^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+(?:[ '-][A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)*$/,
  alfanumerico: /^[A-Za-z0-9ÁÉÍÓÚÜÑáéíóúüñ .,'#/-]+$/,
  telefono: /^[0-9+()\- ]{7,20}$/,
  correo: /^[^\s@]+@[^\s@]+\.[^\s@]+$/,
};

export function filtrarDigitos(valor, maximo = 20) {
  return String(valor ?? "")
    .replace(/\D/g, "")
    .slice(0, maximo);
}

export function filtrarLetras(valor, maximo = 120) {
  return String(valor ?? "")
    .replace(/[^A-Za-zÁÉÍÓÚÜÑáéíóúüñ '-]/g, "")
    .slice(0, maximo);
}

export function validarCampo(tipo, valor) {
  const texto = String(valor ?? "").trim();
  if (!texto) return { valido: false, mensaje: "Este campo es obligatorio." };
  const patron = patronesCampo[tipo];
  if (!patron) return { valido: true, mensaje: "" };
  const valido = patron.test(texto);
  const mensajes = {
    soloNumeros: "Ingresa únicamente números.",
    letras: "Ingresa únicamente letras y espacios.",
    alfanumerico: "El campo contiene caracteres no permitidos.",
    telefono: "Ingresa un teléfono válido.",
    correo: "Ingresa un correo electrónico válido.",
  };
  return { valido, mensaje: valido ? "" : mensajes[tipo] };
}

export function filtrarDecimal(valor, maximo = 14) {
  let texto = String(valor ?? "")
    .replace(",", ".")
    .replace(/[^0-9.]/g, "");
  const punto = texto.indexOf(".");
  if (punto !== -1) {
    texto =
      texto.slice(0, punto + 1) +
      texto
        .slice(punto + 1)
        .replace(/\./g, "")
        .slice(0, 2);
  }
  return texto.slice(0, maximo);
}

export function validarMonto(
  valor,
  { obligatorio = true, maximo = 999999999 } = {},
) {
  const texto = String(valor ?? "").trim();
  if (!texto) return obligatorio ? "Ingresa un valor." : "";
  if (!/^\d+(\.\d{1,2})?$/.test(texto))
    return "Ingresa un valor numérico válido (máximo 2 decimales).";
  if (Number(texto) <= 0 && obligatorio)
    return "El valor debe ser mayor que cero.";
  if (Number(texto) > maximo) return "El valor es demasiado alto.";
  return "";
}

export function validarTexto(
  valor,
  {
    etiqueta = "Este campo",
    min = 1,
    max = 120,
    patron = "alfanumerico",
    obligatorio = true,
  } = {},
) {
  const texto = String(valor ?? "").trim();
  if (!texto) return obligatorio ? `${etiqueta} es obligatorio.` : "";
  if (texto.length < min)
    return `${etiqueta} debe tener al menos ${min} caracteres.`;
  if (texto.length > max)
    return `${etiqueta} no puede superar ${max} caracteres.`;

  const patrones = {
    letras: /^[\p{L}]+(?:[ '-][\p{L}]+)*$/u,
    alfanumerico: /^[\p{L}\p{N} .,'#/()-]+$/u,
  };
  const regla = patrones[patron] || patronesCampo[patron];
  if (regla && !regla.test(texto)) {
    return patron === "letras"
      ? `${etiqueta} solo admite letras y espacios.`
      : `${etiqueta} contiene caracteres no permitidos.`;
  }
  return "";
}

export function validarEnteroPositivo(
  valor,
  { etiqueta = "El valor", obligatorio = true, maximo = 100000 } = {},
) {
  const texto = String(valor ?? "").trim();
  if (!texto) return obligatorio ? `${etiqueta} es obligatorio.` : "";
  if (!/^\d+$/.test(texto)) return `${etiqueta} solo admite numeros.`;
  if (Number(texto) > maximo) return `${etiqueta} es demasiado alto.`;
  return "";
}

/** Colombia: celular de 10 dígitos que empieza por 3, o fijo con indicativo (60 + 8 dígitos). */
export const telefonoColombiaValido = (valor) => /^(3\d{9}|60\d{8})$/.test(String(valor ?? ""));

export const MENSAJE_TELEFONO =
  "El teléfono debe tener 10 dígitos: celular (empieza por 3) o fijo con indicativo (empieza por 60).";

/** Contraseña: 8 a 15 caracteres con al menos una letra y un número. Devuelve el error o "". */
export function validarClave(clave) {
  const c = String(clave ?? "");
  if (c.length < 8) return "La contraseña debe tener mínimo 8 caracteres.";
  if (c.length > 15) return "La contraseña no puede superar 15 caracteres.";
  if (!/[A-Za-z]/.test(c) || !/\d/.test(c)) return "La contraseña debe incluir letras y números.";
  return "";
}

/** Dirección colombiana de un lugar: obligatoria, con tipo de vía y numeración (o zona rural reconocible). */
const VIAS_URBANAS = "calle|cl|carrera|cra|cr|kr|avenida|av|diagonal|dg|diag|transversal|tv|trans|circular|autopista|avenida calle|avenida carrera|ak|ac";
const VIAS_RURALES = "kilometro|km|vereda|finca|hacienda|lote|predio|parcelacion|corregimiento|sector|manzana|mz|via|barrio|urbanizacion|conjunto|conjunto residencial|torre|edificio|centro comercial|club|hotel|casa|salon";
export function validarDireccion(valor) {
  const d = String(valor ?? "").trim().replace(/\s+/g, " ");
  if (!d) return "La dirección del lugar es obligatoria.";
  if (d.length < 8) return "Escribe la dirección completa, por ejemplo: Calle 72 # 45-30, Barranquilla.";
  if (d.length > 150) return "La dirección no puede superar 150 caracteres.";
  const n = d.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase();
  if (!/^[a-z0-9 #\-.,°ºª/]+$/.test(n)) return "La dirección tiene caracteres no permitidos.";
  if (!/[a-z]{3}/.test(n)) return "La dirección no es válida.";
  if (/(.)\1{4,}/.test(n)) return "La dirección no es válida.";
  const urbana = new RegExp(`^(${VIAS_URBANAS})\\b`).test(n);
  const rural = new RegExp(`^(${VIAS_RURALES})\\b`).test(n);
  if (!urbana && !rural) {
    return "Empieza con el tipo de vía y el número, por ejemplo: Carrera 53 # 80-15, o una vereda/finca/barrio con su nombre.";
  }
  if (urbana && !/\d/.test(n)) return "Incluye el número de la vía, por ejemplo: Calle 72 # 45-30.";
  return "";
}
