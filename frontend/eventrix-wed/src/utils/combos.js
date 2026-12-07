/* Ayudas para mostrar los combos: portada, categorías y orden. */

/** Primera imagen disponible entre los servicios del combo (o null). */
export function fotoDeCombo(combo) {
  const con = (combo?.servicios || []).find((s) => s.imagenUrl);
  return con ? con.imagenUrl : null;
}

/** Nombres de categoría sin repetir, en el orden en que aparecen. */
export function categoriasDeCombo(combo) {
  return [...new Set((combo?.servicios || []).map((s) => s.categoria).filter(Boolean))];
}

export const ORDENES_COMBO = {
  recientes: "Más recientes",
  descuento: "Mayor descuento",
  menor: "Precio: menor a mayor",
  mayor: "Precio: mayor a menor",
};

export function ordenarCombos(lista, orden) {
  const copia = [...(lista || [])];
  const num = (v) => Number(v) || 0;
  if (orden === "descuento") copia.sort((a, b) => num(b.descuentoPct) - num(a.descuentoPct));
  else if (orden === "menor") copia.sort((a, b) => num(a.precioFinal) - num(b.precioFinal));
  else if (orden === "mayor") copia.sort((a, b) => num(b.precioFinal) - num(a.precioFinal));
  else copia.sort((a, b) => num(b.idCombo) - num(a.idCombo));
  return copia;
}

/** Imágenes de los servicios del combo (para la galería). */
export function fotosDeCombo(combo) {
  return (combo?.servicios || []).map((s) => s.imagenUrl).filter(Boolean);
}

/** Lo que incluye el combo: las líneas de «qué incluye» de cada servicio, sin repetir. */
export function incluyeDeCombo(combo) {
  const vistos = new Set();
  const lista = [];
  (combo?.servicios || []).forEach((s) => {
    String(s.incluye || "").split(/\r?\n/).map((x) => x.trim()).filter(Boolean).forEach((x) => {
      const k = x.toLowerCase();
      if (!vistos.has(k)) { vistos.add(k); lista.push(x); }
    });
  });
  if (lista.length === 0) (combo?.servicios || []).forEach((s) => lista.push(s.nombre));
  return lista;
}
