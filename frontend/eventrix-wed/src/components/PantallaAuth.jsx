import { CalendarDays, Users, Layers, BarChart3 } from "lucide-react";

// Marco común de las pantallas de acceso (inicio de sesión, recuperar contraseña,
// documentos del proveedor): foto a la izquierda y tarjeta a la derecha.
export default function PantallaAuth({ heroImage, logo, marca, lema, children }) {
  return (
    <main className="login-section">
      <div className="login-photo">
        <img src={heroImage} alt="Decoración de eventos EVENTRIX" />

        <div className="login-features">
          <span>
            <CalendarDays size={26} strokeWidth={1.5} /> Gestiona eventos
          </span>
          <span>
            <Users size={26} strokeWidth={1.5} /> Administra clientes
          </span>
          <span>
            <Layers size={26} strokeWidth={1.5} /> Controla servicios
          </span>
          <span>
            <BarChart3 size={26} strokeWidth={1.5} /> Genera reportes
          </span>
        </div>
      </div>

      <div className="login-panel">
        <div className="login-fondo" />

        <svg
          className="login-curva"
          viewBox="0 0 100 100"
          preserveAspectRatio="none"
          aria-hidden="true"
        >
          <path
            d="M100,0 L52,0 C30,25 92,38 72,62 C58,80 34,88 48,100 L100,100 Z"
            fill="#F3E6FB"
          />
          <path
            d="M52,0 C30,25 92,38 72,62 C58,80 34,88 48,100"
            fill="none"
            stroke="#D4AF37"
            strokeWidth="5"
            vectorEffect="non-scaling-stroke"
          />
        </svg>

        <div className="login-card">
          <img className="login-logo" src={logo} alt="" />
          <div className="login-marca">{marca}</div>
          <div className="login-lema">
            <i />
            {lema}
            <i />
          </div>
          {children}
        </div>
      </div>
    </main>
  );
}
