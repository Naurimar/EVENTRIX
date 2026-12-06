import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import "./index.css";
import "./styles/Selectores.css";
import "./styles/TemaPortal.css";
import App from "./App.jsx";
import { instalarGuardiaCampos } from "./utils/guardiaCampos.js";
import { NotificacionesProvider } from "./context/NotificacionesContext.jsx";

instalarGuardiaCampos();

createRoot(document.getElementById("root")).render(
  <StrictMode>
    <NotificacionesProvider>
      <App />
    </NotificacionesProvider>
  </StrictMode>,
);
