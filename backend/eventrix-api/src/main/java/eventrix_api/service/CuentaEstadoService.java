package eventrix_api.service;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cuentas desactivadas por el administrador (mal uso de la plataforma o datos falsos).
 * Una cuenta que solo espera su activación (proveedor aprobado) no cuenta como «desactivada».
 */
@Service
public class CuentaEstadoService {

    private final JdbcTemplate jdbc;

    public CuentaEstadoService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Desactiva o reactiva una cuenta de cliente o proveedor. */
    public boolean cambiar(int idUsuario, String rolEsperado, boolean activo, String motivo) {
        String razon = motivo == null ? "" : motivo.trim();
        if (!activo) {
            if (razon.length() < 10) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Escribe el motivo de la desactivación (mínimo 10 caracteres).");
            }
            if (razon.length() > 300) razon = razon.substring(0, 300);
        }
        return jdbc.update("""
                UPDATE usuario SET estado = ?,
                       desactivado_en = CASE WHEN ? THEN NULL ELSE NOW() END,
                       motivo_desactivacion = CASE WHEN ? THEN NULL ELSE ? END
                 WHERE id_usuario = ?
                   AND id_rol = (SELECT id_rol FROM rol WHERE nombre_rol = ?)
                """, activo, activo, activo, razon, idUsuario, rolEsperado) > 0;
    }

    /** Si la cuenta del correo fue desactivada por el administrador, devuelve el mensaje para mostrar; si no, null. */
    public String mensajeSiDesactivada(String correo) {
        if (correo == null) return null;
        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT estado, desactivado_en, motivo_desactivacion FROM usuario WHERE LOWER(correo) = ?",
                correo.trim().toLowerCase(Locale.ROOT));
        if (filas.isEmpty()) return null;
        Map<String, Object> f = filas.get(0);
        Object estado = f.get("estado");
        boolean activa = estado instanceof Boolean b ? b : estado != null && ((Number) estado).intValue() == 1;
        if (activa || f.get("desactivado_en") == null) return null;
        String motivo = f.get("motivo_desactivacion") == null ? "" : " Motivo: " + f.get("motivo_desactivacion");
        return "Esta cuenta está inactiva. El administrador la desactivó por mal uso de la plataforma o por datos falsos."
                + motivo + " Si crees que es un error, comunícate con EVENTRIX.";
    }
}
