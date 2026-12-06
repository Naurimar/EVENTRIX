import { Sun, Moon, Palette, CheckCircle2 } from "lucide-react";
import "./ConfiguracionPage.css";

export default function ConfiguracionPage({ tema, onCambiarTema }) {
  return (
    <section className="configuracion-page">
      <header className="configuracion-encabezado">
        <div className="configuracion-icono">
          <Palette size={27} />
        </div>

        <div>
          <h1>Configuración</h1>
          <p>Personaliza tu experiencia en EVENTRIX.</p>
        </div>
      </header>

      <section className="configuracion-seccion">
        <div className="configuracion-seccion-titulo">
          <h2>Apariencia</h2>
          <p>Selecciona el tema visual de la plataforma.</p>
        </div>

        <div className="configuracion-temas">
          <button
            type="button"
            className={`configuracion-tema ${tema === "claro" ? "activo" : ""}`}
            onClick={() => onCambiarTema("claro")}
            aria-pressed={tema === "claro"}
          >
            <span className="configuracion-tema-vista tema-vista-claro">
              <Sun size={30} />
              <span className="vista-linea vista-linea-uno" />
              <span className="vista-linea vista-linea-dos" />
            </span>

            <span className="configuracion-tema-info">
              <strong>Tema claro</strong>
              <small>Una apariencia luminosa y elegante.</small>
            </span>

            {tema === "claro" && (
              <CheckCircle2 className="configuracion-check" size={21} />
            )}
          </button>

          <button
            type="button"
            className={`configuracion-tema ${tema === "oscuro" ? "activo" : ""}`}
            onClick={() => onCambiarTema("oscuro")}
            aria-pressed={tema === "oscuro"}
          >
            <span className="configuracion-tema-vista tema-vista-oscuro">
              <Moon size={30} />
              <span className="vista-linea vista-linea-uno" />
              <span className="vista-linea vista-linea-dos" />
            </span>

            <span className="configuracion-tema-info">
              <strong>Tema oscuro</strong>
              <small>Una apariencia cómoda para ambientes con poca luz.</small>
            </span>

            {tema === "oscuro" && (
              <CheckCircle2 className="configuracion-check" size={21} />
            )}
          </button>
        </div>

        <p className="configuracion-guardado">
          <CheckCircle2 size={17} />
          Tus preferencias se guardan automáticamente en este navegador.
        </p>
      </section>

      <section className="configuracion-seccion configuracion-identidad">
        <div className="configuracion-seccion-titulo">
          <h2>Identidad visual</h2>
          <p>EVENTRIX conserva su paleta institucional morada y dorada.</p>
        </div>

        <div className="configuracion-colores">
          <span>
            <i className="color-morado" /> Morado institucional
          </span>
          <span>
            <i className="color-violeta" /> Violeta EVENTRIX
          </span>
          <span>
            <i className="color-dorado" /> Dorado institucional
          </span>
        </div>
      </section>
    </section>
  );
}
