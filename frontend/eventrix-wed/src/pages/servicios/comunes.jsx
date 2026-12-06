import { useEffect, useRef } from "react";
import { Star, Image as ImagenIcono } from "lucide-react";
import { useNotificaciones } from "../../context/NotificacionesContext";
import { ESTADOS, urlImagen } from "./utilidades";

export const Estado = ({ valor }) => (
  <span className={`sv-estado ${String(valor).toLowerCase()}`}>
    {ESTADOS[valor] || valor}
  </span>
);

// Los avisos se muestran en la ventana unica de notificaciones (igual que crear, editar y eliminar).
export function Aviso({ aviso }) {
  const { notificar } = useNotificaciones();
  const ultimo = useRef("");
  const texto = aviso?.texto || "";
  const tipo = aviso?.tipo || "";

  useEffect(() => {
    if (!texto) {
      ultimo.current = "";
      return;
    }
    const clave = `${tipo}|${texto}`;
    if (clave === ultimo.current) return;
    ultimo.current = clave;
    notificar(texto, tipo === "ok" ? "success" : tipo === "error" ? "error" : "info");
  }, [texto, tipo, notificar]);

  return null;
}

export const Estrellas = ({ valor, resenas }) =>
  valor ? (
    <span className="sv-rating">
      <Star size={14} fill="currentColor" /> {Number(valor).toFixed(1)}{" "}
      <small>({resenas})</small>
    </span>
  ) : (
    <span className="sv-rating sin">Sin reseñas</span>
  );

export const Foto = ({ url, alt }) =>
  url ? (
    <img
      className="sv-foto"
      src={urlImagen(url)}
      alt={alt}
      loading="lazy"
      onError={(e) => {
        e.currentTarget.style.display = "none";
      }}
    />
  ) : (
    <div className="sv-foto vacia">
      <ImagenIcono size={26} />
    </div>
  );
