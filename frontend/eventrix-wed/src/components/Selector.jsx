import { Children, Fragment, forwardRef, isValidElement, useCallback, useEffect, useImperativeHandle, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Check } from "lucide-react";
import "../styles/Selector.css";

/* Sustituye a <select>: conserva el select real (formularios, estilos y
   validación) pero muestra la lista con el diseño de EVENTRIX. */

function aplanar(hijos, salida = []) {
  Children.forEach(hijos, (h) => {
    if (!isValidElement(h)) return;
    if (h.type === Fragment) return aplanar(h.props.children, salida);
    if (h.type === "optgroup") return aplanar(h.props.children, salida);
    if (h.type === "option") {
      const etiqueta = h.props.children;
      const texto = Array.isArray(etiqueta) ? etiqueta.join("") : String(etiqueta ?? "");
      salida.push({
        valor: String(h.props.value ?? texto),
        etiqueta,
        deshabilitada: Boolean(h.props.disabled),
        oculta: Boolean(h.props.hidden),
      });
    }
  });
  return salida;
}

const Selector = forwardRef(function Selector({ children, onChange, onMouseDown, onKeyDown, ...props }, refExterna) {
  const ref = useRef(null);
  const [caja, setCaja] = useState(null);
  const [activa, setActiva] = useState(-1);
  useImperativeHandle(refExterna, () => ref.current);

  const opciones = aplanar(children).filter((o) => !o.oculta);
  const valorActual = String(props.value ?? ref.current?.value ?? "");

  const abrir = useCallback(() => {
    const el = ref.current;
    if (!el || el.disabled) return;
    const r = el.getBoundingClientRect();
    const debajo = window.innerHeight - r.bottom;
    const alto = Math.min(280, opciones.length * 44 + 12);
    const arriba = debajo < alto + 12 && r.top > debajo;
    setCaja({
      left: r.left,
      width: r.width,
      top: arriba ? undefined : r.bottom + 6,
      bottom: arriba ? window.innerHeight - r.top + 6 : undefined,
      tema: el.closest("[data-tema]")?.getAttribute("data-tema") || "claro",
    });
    setActiva(Math.max(0, opciones.findIndex((o) => o.valor === valorActual)));
  }, [opciones, valorActual]);

  const cerrar = () => setCaja(null);

  function elegir(o) {
    if (o.deshabilitada) return;
    const el = ref.current;
    cerrar();
    if (!el) return;
    if (onChange) {
      onChange({ target: { value: o.valor, name: el.name, id: el.id }, currentTarget: el, type: "change" });
    }
    el.focus();
  }

  useEffect(() => {
    if (!caja) return undefined;
    const fuera = (e) => {
      if (e.target.closest?.(".selector-evx-menu") || e.target === ref.current) return;
      cerrar();
    };
    const mover = (e) => {
      if (!e.target.closest?.(".selector-evx-menu")) cerrar();
    };
    document.addEventListener("mousedown", fuera);
    window.addEventListener("scroll", mover, true);
    window.addEventListener("resize", cerrar);
    return () => {
      document.removeEventListener("mousedown", fuera);
      window.removeEventListener("scroll", mover, true);
      window.removeEventListener("resize", cerrar);
    };
  }, [caja]);

  function teclas(e) {
    onKeyDown?.(e);
    if (e.defaultPrevented) return;
    if (!caja) {
      if (["Enter", " ", "ArrowDown", "ArrowUp"].includes(e.key)) {
        e.preventDefault();
        abrir();
      }
      return;
    }
    if (e.key === "Escape" || e.key === "Tab") return cerrar();
    if (e.key === "ArrowDown") { e.preventDefault(); setActiva((i) => Math.min(opciones.length - 1, i + 1)); }
    if (e.key === "ArrowUp") { e.preventDefault(); setActiva((i) => Math.max(0, i - 1)); }
    if (e.key === "Enter" || e.key === " ") { e.preventDefault(); if (opciones[activa]) elegir(opciones[activa]); }
  }

  return (
    <>
      <select
        {...props}
        ref={ref}
        onChange={onChange}
        onMouseDown={(e) => {
          onMouseDown?.(e);
          e.preventDefault();
          ref.current?.focus();
          caja ? cerrar() : abrir();
        }}
        onKeyDown={teclas}
        aria-haspopup="listbox"
        aria-expanded={Boolean(caja)}
      >
        {children}
      </select>
      {caja && createPortal(
        <ul
          className="selector-evx-menu"
          role="listbox"
          data-tema={caja.tema}
          style={{ left: caja.left, width: caja.width, top: caja.top, bottom: caja.bottom }}
        >
          {opciones.map((o, i) => (
            <li
              key={`${o.valor}-${i}`}
              role="option"
              aria-selected={o.valor === valorActual}
              aria-disabled={o.deshabilitada}
              className={[o.valor === valorActual ? "elegida" : "", i === activa ? "activa" : "", o.deshabilitada ? "inactiva" : ""].join(" ")}
              onMouseEnter={() => setActiva(i)}
              onMouseDown={(e) => { e.preventDefault(); elegir(o); }}
            >
              <span>{o.etiqueta}</span>
              {o.valor === valorActual && <Check size={16} />}
            </li>
          ))}
        </ul>,
        document.body,
      )}
    </>
  );
});

export default Selector;
