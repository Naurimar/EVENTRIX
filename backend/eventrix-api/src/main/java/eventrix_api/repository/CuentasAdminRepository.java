package eventrix_api.repository;

import eventrix_api.model.Cliente;
import eventrix_api.model.Proveedor;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Cuentas registradas en la aplicacion (tabla usuario) para el panel del administrador.
 * Sus identificadores se desplazan en DESPLAZAMIENTO para no chocar con los de las tablas
 * proveedor y cliente creadas desde el panel.
 */
@Repository
public class CuentasAdminRepository {

    public static final int DESPLAZAMIENTO = 1_000_000;

    private static final String SQL_PROVEEDORES = """
            SELECT u.id_usuario,
                   COALESCE(NULLIF(TRIM(pp.razon_social), ''), NULLIF(TRIM(pp.nombre_completo), ''), u.nombre) AS nombre,
                   pp.telefono_contacto AS telefono,
                   u.correo AS correo,
                   (SELECT ROUND(AVG(ss.calificacion), 2)
                      FROM solicitud_servicio ss
                      JOIN servicio s ON s.id_servicio = ss.id_servicio
                     WHERE s.id_usuario = u.id_usuario AND ss.calificacion IS NOT NULL) AS calificacion,
                   u.estado AS activo,
                   COALESCE((SELECT s.id_tipo FROM servicio s
                              WHERE s.id_usuario = u.id_usuario ORDER BY s.id_servicio LIMIT 1), 0) AS id_tipo,
                   COALESCE((SELECT t.nombre_tipo FROM servicio s
                               JOIN tipo_servicio t ON t.id_tipo = s.id_tipo
                              WHERE s.id_usuario = u.id_usuario ORDER BY s.id_servicio LIMIT 1),
                            'Sin servicios publicados') AS nombre_tipo
              FROM usuario u
              JOIN rol r ON r.id_rol = u.id_rol
              LEFT JOIN perfil_proveedor pp ON pp.id_usuario = u.id_usuario
             WHERE r.nombre_rol = 'PROVEEDOR'
               AND NOT EXISTS (SELECT 1 FROM proveedor x WHERE x.correo = u.correo)
            """;

    private static final String SQL_CLIENTES = """
            SELECT u.id_usuario, u.nombre, u.correo, u.id_ciudad, u.estado AS activo, u.motivo_desactivacion
              FROM usuario u
              JOIN rol r ON r.id_rol = u.id_rol
             WHERE r.nombre_rol = 'CLIENTE'
               AND NOT EXISTS (SELECT 1 FROM cliente x WHERE x.correo = u.correo)
            """;

    private final JdbcTemplate jdbc;

    public CuentasAdminRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public static boolean esCuenta(Integer id) {
        return id != null && id >= DESPLAZAMIENTO;
    }

    private static int idUsuario(Integer id) {
        return id - DESPLAZAMIENTO;
    }

    // ---------- PROVEEDORES ----------

    public List<Proveedor> listarProveedores(Boolean activo) {
        String sql = SQL_PROVEEDORES + (activo == null ? "" : " AND u.estado = ?") + " ORDER BY nombre";
        return activo == null
                ? jdbc.query(sql, (rs, n) -> mapearProveedor(rs))
                : jdbc.query(sql, (rs, n) -> mapearProveedor(rs), activo);
    }

    public Proveedor buscarProveedor(Integer id) {
        List<Proveedor> lista = jdbc.query(SQL_PROVEEDORES + " AND u.id_usuario = ?",
                (rs, n) -> mapearProveedor(rs), idUsuario(id));
        return lista.isEmpty() ? null : lista.get(0);
    }

    public int idUsuarioDeCuenta(Integer id) {
        return idUsuario(id);
    }

    public boolean actualizarProveedor(Integer id, String nombre, String telefono) {
        int filas = jdbc.update("""
                UPDATE usuario SET nombre = ?
                 WHERE id_usuario = ?
                   AND id_rol = (SELECT id_rol FROM rol WHERE nombre_rol = 'PROVEEDOR')
                """, nombre, idUsuario(id));
        if (filas > 0 && telefono != null && !telefono.isBlank()) {
            jdbc.update("UPDATE perfil_proveedor SET telefono_contacto = ? WHERE id_usuario = ?",
                    telefono, idUsuario(id));
        }
        return filas > 0;
    }

    private Proveedor mapearProveedor(java.sql.ResultSet rs) throws java.sql.SQLException {
        Proveedor p = new Proveedor();
        p.setIdProveedor(rs.getInt("id_usuario") + DESPLAZAMIENTO);
        p.setNombre(rs.getString("nombre"));
        p.setTelefono(rs.getString("telefono"));
        p.setCorreo(rs.getString("correo"));
        p.setCalificacion(rs.getBigDecimal("calificacion"));
        p.setActivo(rs.getBoolean("activo"));
        p.setIdTipo(rs.getInt("id_tipo"));
        p.setNombreTipo(rs.getString("nombre_tipo"));
        return p;
    }

    // ---------- CLIENTES ----------

    public List<Cliente> listarClientes() {
        return jdbc.query(SQL_CLIENTES + " ORDER BY u.nombre", (rs, n) -> mapearCliente(rs));
    }

    public Cliente buscarCliente(Integer id) {
        List<Cliente> lista = jdbc.query(SQL_CLIENTES + " AND u.id_usuario = ?",
                (rs, n) -> mapearCliente(rs), idUsuario(id));
        return lista.isEmpty() ? null : lista.get(0);
    }

    public boolean actualizarCliente(Integer id, String nombre) {
        return jdbc.update("""
                UPDATE usuario SET nombre = ?
                 WHERE id_usuario = ?
                   AND id_rol = (SELECT id_rol FROM rol WHERE nombre_rol = 'CLIENTE')
                """, nombre, idUsuario(id)) > 0;
    }

    private Cliente mapearCliente(java.sql.ResultSet rs) throws java.sql.SQLException {
        Cliente c = new Cliente();
        c.setIdCliente(rs.getInt("id_usuario") + DESPLAZAMIENTO);
        c.setDocumento("Cuenta registrada");
        c.setNombre(rs.getString("nombre"));
        c.setCorreo(rs.getString("correo"));
        int ciudad = rs.getInt("id_ciudad");
        c.setIdCiudad(rs.wasNull() ? 0 : ciudad);
        c.setActivo(rs.getBoolean("activo"));
        c.setMotivoDesactivacion(rs.getString("motivo_desactivacion"));
        return c;
    }
}
