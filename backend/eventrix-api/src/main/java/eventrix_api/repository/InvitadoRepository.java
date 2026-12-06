package eventrix_api.repository;

import eventrix_api.model.Invitado;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Repository
public class InvitadoRepository {

    private final JdbcTemplate jdbcTemplate;

    public InvitadoRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private final RowMapper<Invitado> rowMapper = (rs, rowNum) -> {
        Invitado invitado = new Invitado();

        invitado.setIdInvitado(rs.getInt("id_invitado"));
        invitado.setNombre(rs.getString("nombre"));
        invitado.setCorreo(rs.getString("correo"));
        invitado.setTelefono(rs.getString("telefono"));
        invitado.setRestriccionDietetica(
                rs.getString("restriccion_dietetica"));
        invitado.setEstadoRsvp(rs.getString("estado_rsvp"));

        return invitado;
    };

    // LISTAR TODOS LOS INVITADOS
    public List<Invitado> listarTodos() {
        String sql = """
                SELECT id_invitado, nombre, correo, telefono,
                       restriccion_dietetica, estado_rsvp
                FROM invitado
                ORDER BY nombre ASC
                """;

        return jdbcTemplate.query(sql, rowMapper);
    }

    // BUSCAR INVITADO POR ID
    public Invitado buscarPorId(Integer id) {
        String sql = """
                SELECT id_invitado, nombre, correo, telefono,
                       restriccion_dietetica, estado_rsvp
                FROM invitado
                WHERE id_invitado = ?
                """;

        List<Invitado> resultados = jdbcTemplate.query(sql, rowMapper, id);

        return resultados.isEmpty() ? null : resultados.get(0);
    }

    // REGISTRAR INVITADO
    // REGISTRAR INVITADO Y OBTENER SU ID
    public Integer registrar(Invitado invitado) {

        String sql = """
                INSERT INTO invitado
                (nombre, correo, telefono, restriccion_dietetica, estado_rsvp)
                VALUES (?, ?, ?, ?, ?)
                """;

        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    sql,
                    Statement.RETURN_GENERATED_KEYS);

            ps.setString(1, invitado.getNombre());
            ps.setString(2, invitado.getCorreo());
            ps.setString(3, invitado.getTelefono());
            ps.setString(4, invitado.getRestriccionDietetica());
            ps.setString(5, invitado.getEstadoRsvp());

            return ps;
        }, keyHolder);

        return keyHolder.getKey() != null
                ? keyHolder.getKey().intValue()
                : null;
    }

    // ACTUALIZAR DATOS DEL INVITADO
    public boolean actualizar(Integer id, Invitado invitado) {
        String sql = """
                UPDATE invitado
                SET nombre = ?,
                    correo = ?,
                    telefono = ?,
                    restriccion_dietetica = ?,
                    estado_rsvp = ?
                WHERE id_invitado = ?
                """;

        return jdbcTemplate.update(
                sql,
                invitado.getNombre(),
                invitado.getCorreo(),
                invitado.getTelefono(),
                invitado.getRestriccionDietetica(),
                invitado.getEstadoRsvp(),
                id) > 0;
    }

    // ELIMINAR INVITADO
    public boolean eliminar(Integer id) {
        String sql = """
                DELETE FROM invitado
                WHERE id_invitado = ?
                """;

        return jdbcTemplate.update(sql, id) > 0;
    }

    // COMPROBAR SI EL INVITADO TIENE EVENTOS ASOCIADOS
    public boolean tieneEventosAsociados(Integer id) {
        String sql = """
                SELECT COUNT(*)
                FROM evento_invitado
                WHERE id_invitado = ?
                """;

        Integer cantidad = jdbcTemplate.queryForObject(
                sql, Integer.class, id);

        return cantidad != null && cantidad > 0;
    }

    // LISTAR EVENTOS
    public List<Map<String, Object>> listarEventos() {
        String sql = """
                SELECT id_evento, nombre, fecha, estado
                FROM evento
                ORDER BY fecha DESC
                """;

        return jdbcTemplate.queryForList(sql);
    }

    // LISTAR MESAS DE UN EVENTO (con ocupación). Si el evento aún no tiene
    // mesas, se crean según el número de invitados esperado (10 por mesa).
    @Transactional
    public List<Map<String, Object>> listarMesasPorEvento(
            Integer idEvento) {

        asegurarMesas(idEvento);

        String sql = """
                SELECT m.id_mesa, m.numero, m.capacidad, m.ubicacion, m.id_evento,
                       (SELECT COUNT(*) FROM evento_invitado ei
                         WHERE ei.id_mesa = m.id_mesa) AS ocupados
                FROM mesa m
                WHERE m.id_evento = ?
                ORDER BY m.numero ASC
                """;

        return jdbcTemplate.queryForList(sql, idEvento);
    }

    private static final int CAPACIDAD_MESA = 10;

    private void asegurarMesas(Integer idEvento) {
        Integer existentes = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mesa WHERE id_evento = ?",
                Integer.class, idEvento);
        if (existentes != null && existentes > 0) {
            return;
        }
        Integer esperados = jdbcTemplate.queryForObject(
                "SELECT COALESCE(num_invitados, 0) FROM evento WHERE id_evento = ?",
                Integer.class, idEvento);
        Integer registrados = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM evento_invitado WHERE id_evento = ?",
                Integer.class, idEvento);
        int total = Math.max(
                esperados == null ? 0 : esperados,
                registrados == null ? 0 : registrados);
        int cantidad = Math.max(1, (int) Math.ceil(total / (double) CAPACIDAD_MESA));
        for (int n = 1; n <= cantidad; n++) {
            jdbcTemplate.update(
                    "INSERT INTO mesa (numero, capacidad, id_evento) VALUES (?, ?, ?)",
                    n, CAPACIDAD_MESA, idEvento);
        }
    }

    // AGREGAR VARIAS MESAS AL EVENTO
    @Transactional
    public void agregarMesas(Integer idEvento, int cantidad, int capacidad) {
        Integer ultimo = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(numero), 0) FROM mesa WHERE id_evento = ?",
                Integer.class, idEvento);
        int base = ultimo == null ? 0 : ultimo;
        for (int i = 1; i <= cantidad; i++) {
            jdbcTemplate.update(
                    "INSERT INTO mesa (numero, capacidad, id_evento) VALUES (?, ?, ?)",
                    base + i, capacidad, idEvento);
        }
    }

    // CAMBIAR LA CAPACIDAD DE UNA MESA (no puede ser menor que los invitados que ya tiene)
    @Transactional
    public String cambiarCapacidadMesa(Integer idEvento, Integer idMesa, int capacidad) {
        if (!mesaPerteneceEvento(idMesa, idEvento)) {
            return "La mesa no pertenece a este evento.";
        }
        int ocupados = contarInvitadosEnMesa(idMesa);
        if (capacidad < Math.max(1, ocupados)) {
            return "Esta mesa ya tiene " + ocupados
                    + " invitado(s); la capacidad no puede ser menor.";
        }
        jdbcTemplate.update(
                "UPDATE mesa SET capacidad = ? WHERE id_mesa = ? AND id_evento = ?",
                capacidad, idMesa, idEvento);
        return null;
    }

    // APLICAR LA MISMA CAPACIDAD A TODAS LAS MESAS DEL EVENTO
    @Transactional
    public String cambiarCapacidadTodas(Integer idEvento, int capacidad) {
        Integer maxOcupados = jdbcTemplate.queryForObject("""
                SELECT COALESCE(MAX(c), 0) FROM (
                    SELECT COUNT(ei.id_invitado) AS c
                    FROM mesa m
                    LEFT JOIN evento_invitado ei ON ei.id_mesa = m.id_mesa
                    WHERE m.id_evento = ?
                    GROUP BY m.id_mesa
                ) t
                """, Integer.class, idEvento);
        if (maxOcupados != null && capacidad < maxOcupados) {
            return "Hay una mesa con " + maxOcupados
                    + " invitados; la capacidad no puede ser menor.";
        }
        jdbcTemplate.update("UPDATE mesa SET capacidad = ? WHERE id_evento = ?",
                capacidad, idEvento);
        return null;
    }

    // ELIMINAR UNA MESA (solo si está vacía)
    @Transactional
    public String eliminarMesa(Integer idEvento, Integer idMesa) {
        if (!mesaPerteneceEvento(idMesa, idEvento)) {
            return "La mesa no pertenece a este evento.";
        }
        if (contarInvitadosEnMesa(idMesa) > 0) {
            return "La mesa tiene invitados asignados. Muévelos antes de eliminarla.";
        }
        jdbcTemplate.update("DELETE FROM mesa WHERE id_mesa = ? AND id_evento = ?",
                idMesa, idEvento);
        return null;
    }

    // COMPROBAR SI EXISTE UN EVENTO
    public boolean existeEvento(Integer idEvento) {
        String sql = """
                SELECT COUNT(*)
                FROM evento
                WHERE id_evento = ?
                """;

        Integer cantidad = jdbcTemplate.queryForObject(
                sql, Integer.class, idEvento);

        return cantidad != null && cantidad > 0;
    }

    // COMPROBAR SI YA EXISTE LA ASOCIACIÓN
    public boolean existeAsociacion(
            Integer idEvento,
            Integer idInvitado) {

        String sql = """
                SELECT COUNT(*)
                FROM evento_invitado
                WHERE id_evento = ?
                  AND id_invitado = ?
                """;

        Integer cantidad = jdbcTemplate.queryForObject(
                sql, Integer.class, idEvento, idInvitado);

        return cantidad != null && cantidad > 0;
    }

    // COMPROBAR SI UNA MESA PERTENECE A UN EVENTO
    public boolean mesaPerteneceEvento(
            Integer idMesa,
            Integer idEvento) {

        String sql = """
                SELECT COUNT(*)
                FROM mesa
                WHERE id_mesa = ?
                  AND id_evento = ?
                """;

        Integer cantidad = jdbcTemplate.queryForObject(
                sql, Integer.class, idMesa, idEvento);

        return cantidad != null && cantidad > 0;
    }

    // CONTAR INVITADOS ASIGNADOS A UNA MESA
    public int contarInvitadosEnMesa(Integer idMesa) {
        String sql = """
                SELECT COUNT(*)
                FROM evento_invitado
                WHERE id_mesa = ?
                """;

        Integer cantidad = jdbcTemplate.queryForObject(
                sql, Integer.class, idMesa);

        return cantidad != null ? cantidad : 0;
    }

    // OBTENER CAPACIDAD DE UNA MESA
    public Integer obtenerCapacidadMesa(Integer idMesa) {
        String sql = """
                SELECT capacidad
                FROM mesa
                WHERE id_mesa = ?
                """;

        return jdbcTemplate.queryForObject(
                sql, Integer.class, idMesa);
    }

    // ASOCIAR INVITADO A UN EVENTO
    @Transactional
    public void asociarInvitado(
            Integer idEvento,
            Integer idInvitado,
            Integer idMesa,
            String estadoRsvp) {

        Timestamp fechaConfirmacion = null;

        if ("Confirmado".equalsIgnoreCase(estadoRsvp)) {
            fechaConfirmacion = Timestamp.valueOf(LocalDateTime.now());
        }

        // Bloquear la mesa y comprobar su capacidad.
        if (idMesa != null) {
            String sqlCapacidad = """
                    SELECT capacidad
                    FROM mesa
                    WHERE id_mesa = ?
                      AND id_evento = ?
                    FOR UPDATE
                    """;

            Integer capacidad = jdbcTemplate.queryForObject(
                    sqlCapacidad,
                    Integer.class,
                    idMesa,
                    idEvento);

            int ocupados = contarInvitadosEnMesa(idMesa);

            if (ocupados >= capacidad) {
                throw new IllegalStateException(
                        "La mesa seleccionada ya alcanzó su capacidad.");
            }
        }

        String sql = """
                INSERT INTO evento_invitado
                (id_evento, id_invitado, id_mesa,
                 fecha_confirmacion, estado_rsvp)
                VALUES (?, ?, ?, ?, ?)
                """;

        jdbcTemplate.update(
                sql,
                idEvento,
                idInvitado,
                idMesa,
                fechaConfirmacion,
                estadoRsvp);
    }

    // LISTAR INVITADOS ASOCIADOS A UN EVENTO
    public List<Map<String, Object>> listarInvitadosPorEvento(
            Integer idEvento) {

        String sql = """
                SELECT
                    i.id_invitado,
                    i.nombre,
                    i.correo,
                    i.telefono,
                    i.restriccion_dietetica,
                    ei.estado_rsvp,
                    ei.fecha_confirmacion,
                    ei.id_mesa,
                    m.numero AS numero_mesa,
                    m.ubicacion AS ubicacion_mesa
                FROM evento_invitado ei
                INNER JOIN invitado i
                    ON ei.id_invitado = i.id_invitado
                LEFT JOIN mesa m
                    ON ei.id_mesa = m.id_mesa
                WHERE ei.id_evento = ?
                ORDER BY i.nombre ASC
                """;

        return jdbcTemplate.queryForList(sql, idEvento);
    }

    // ACTUALIZAR RSVP DE UN INVITADO EN UN EVENTO
    public boolean actualizarRsvp(
            Integer idEvento,
            Integer idInvitado,
            String estadoRsvp) {

        String sql = """
                UPDATE evento_invitado
                SET estado_rsvp = ?,
                    fecha_confirmacion = ?
                WHERE id_evento = ?
                  AND id_invitado = ?
                """;

        Timestamp fechaConfirmacion = null;

        if ("Confirmado".equalsIgnoreCase(estadoRsvp)) {
            fechaConfirmacion = Timestamp.valueOf(LocalDateTime.now());
        }

        return jdbcTemplate.update(
                sql,
                estadoRsvp,
                fechaConfirmacion,
                idEvento,
                idInvitado) > 0;
    }

    // ACTUALIZAR MESA DE UN INVITADO EN UN EVENTO
    @Transactional
    public boolean actualizarMesa(
            Integer idEvento,
            Integer idInvitado,
            Integer idMesa) {

        // Bloquear la asociación del invitado.
        String sqlBloquearAsociacion = """
                SELECT id_invitado
                FROM evento_invitado
                WHERE id_evento = ?
                  AND id_invitado = ?
                FOR UPDATE
                """;

        List<Integer> asociacion = jdbcTemplate.query(
                sqlBloquearAsociacion,
                (rs, rowNum) -> rs.getInt("id_invitado"),
                idEvento,
                idInvitado);

        if (asociacion.isEmpty()) {
            return false;
        }

        // Obtener la mesa que tiene actualmente.
        String sqlMesaActual = """
                SELECT id_mesa
                FROM evento_invitado
                WHERE id_evento = ?
                  AND id_invitado = ?
                """;

        Integer mesaActual = jdbcTemplate.query(
                sqlMesaActual,
                rs -> {
                    if (rs.next()) {
                        int mesa = rs.getInt("id_mesa");
                        return rs.wasNull() ? null : mesa;
                    }
                    return null;
                },
                idEvento,
                idInvitado);

        // Si se envía null, quitar la mesa asignada.
        if (idMesa == null) {
            String sqlQuitarMesa = """
                    UPDATE evento_invitado
                    SET id_mesa = NULL
                    WHERE id_evento = ?
                      AND id_invitado = ?
                    """;

            return jdbcTemplate.update(
                    sqlQuitarMesa,
                    idEvento,
                    idInvitado) > 0;
        }

        // Bloquear la mesa destino y comprobar que pertenece al evento.
        String sqlCapacidad = """
                SELECT capacidad
                FROM mesa
                WHERE id_mesa = ?
                  AND id_evento = ?
                FOR UPDATE
                """;

        Integer capacidad = jdbcTemplate.query(
                sqlCapacidad,
                rs -> rs.next() ? rs.getInt("capacidad") : null,
                idMesa,
                idEvento);

        if (capacidad == null) {
            throw new IllegalStateException(
                    "La mesa seleccionada no existe o no pertenece a este evento.");
        }

        // Si ya tiene esa mesa, no se modifica la ocupación.
        if (idMesa.equals(mesaActual)) {
            return true;
        }

        // Comprobar la capacidad disponible.
        int ocupados = contarInvitadosEnMesa(idMesa);

        if (ocupados >= capacidad) {
            throw new IllegalStateException(
                    "La mesa seleccionada ya alcanzó su capacidad.");
        }

        // Actualizar la mesa del invitado.
        String sqlActualizar = """
                UPDATE evento_invitado
                SET id_mesa = ?
                WHERE id_evento = ?
                  AND id_invitado = ?
                """;

        return jdbcTemplate.update(
                sqlActualizar,
                idMesa,
                idEvento,
                idInvitado) > 0;
    }

    // OBTENER MESA ACTUAL DE UN INVITADO EN UN EVENTO
    public Integer obtenerMesaDeInvitado(
            Integer idEvento,
            Integer idInvitado) {

        String sql = """
                SELECT id_mesa
                FROM evento_invitado
                WHERE id_evento = ?
                  AND id_invitado = ?
                """;

        return jdbcTemplate.query(
                sql,
                rs -> {
                    if (rs.next()) {
                        int mesa = rs.getInt("id_mesa");
                        return rs.wasNull() ? null : mesa;
                    }
                    return null;
                },
                idEvento,
                idInvitado);
    }

    // RETIRAR INVITADO DE UN EVENTO
    public boolean desasociarInvitado(
            Integer idEvento,
            Integer idInvitado) {

        String sql = """
                DELETE FROM evento_invitado
                WHERE id_evento = ?
                  AND id_invitado = ?
                """;

        return jdbcTemplate.update(
                sql,
                idEvento,
                idInvitado) > 0;
    }

    // LISTAR SOLAMENTE LOS EVENTOS DEL USUARIO AUTENTICADO
    public List<Map<String, Object>> listarEventosPorUsuario(
            Integer idUsuario) {

        String sql = """
                SELECT id_evento, nombre, fecha, estado
                FROM evento
                WHERE id_usuario = ?
                ORDER BY fecha DESC
                """;

        return jdbcTemplate.queryForList(sql, idUsuario);
    }

    // COMPROBAR SI EL INVITADO YA PERTENECE A OTRO EVENTO
    public boolean existeInvitadoEnOtroEvento(
            Integer idInvitado,
            Integer idEvento) {

        String sql = """
                SELECT COUNT(*)
                FROM evento_invitado
                WHERE id_invitado = ?
                  AND id_evento <> ?
                """;

        Integer cantidad = jdbcTemplate.queryForObject(
                sql, Integer.class, idInvitado, idEvento);

        return cantidad != null && cantidad > 0;
    }

    // REGISTRAR UN INVITADO DIRECTAMENTE EN UN EVENTO
    // La creación del invitado y su asociación son una sola transacción.
    @Transactional
    public Integer registrarEnEvento(
            Invitado invitado,
            Integer idEvento,
            Integer idMesa,
            String estadoRsvp) {

        if (!existeEvento(idEvento)) {
            throw new IllegalStateException(
                    "El evento seleccionado no existe.");
        }

        if (invitado == null) {
            throw new IllegalArgumentException(
                    "Los datos del invitado son obligatorios.");
        }

        if (idMesa != null) {
            String sqlCapacidad = """
                    SELECT capacidad
                    FROM mesa
                    WHERE id_mesa = ?
                      AND id_evento = ?
                    FOR UPDATE
                    """;

            List<Integer> capacidades = jdbcTemplate.query(
                    sqlCapacidad,
                    (rs, rowNum) -> rs.getInt("capacidad"),
                    idMesa,
                    idEvento);

            if (capacidades.isEmpty()) {
                throw new IllegalStateException(
                        "La mesa seleccionada no pertenece a este evento.");
            }

            int ocupados = contarInvitadosEnMesa(idMesa);

            if (ocupados >= capacidades.get(0)) {
                throw new IllegalStateException(
                        "La mesa seleccionada ya alcanzó su capacidad.");
            }
        }

        invitado.setEstadoRsvp(estadoRsvp);

        Integer idInvitado = registrar(invitado);

        if (idInvitado == null) {
            throw new IllegalStateException(
                    "No se pudo registrar el invitado.");
        }

        // Un invitado nuevo no debe tener asociaciones anteriores.
        if (tieneEventosAsociados(idInvitado)) {
            throw new IllegalStateException(
                    "El invitado ya está asociado a un evento.");
        }

        asociarInvitado(
                idEvento,
                idInvitado,
                idMesa,
                estadoRsvp);

        return idInvitado;
    }

    // ACTUALIZAR LOS DATOS SOLAMENTE SI PERTENECE AL EVENTO
    // El RSVP se conserva en evento_invitado.
    public boolean actualizarDatosInvitadoEnEvento(
            Integer idEvento,
            Integer idInvitado,
            Invitado invitado) {

        String sql = """
                UPDATE invitado
                SET nombre = ?,
                    correo = ?,
                    telefono = ?,
                    restriccion_dietetica = ?
                WHERE id_invitado = ?
                  AND EXISTS (
                      SELECT 1
                      FROM evento_invitado ei
                      WHERE ei.id_evento = ?
                        AND ei.id_invitado = ?
                  )
                """;

        return jdbcTemplate.update(
                sql,
                invitado.getNombre(),
                invitado.getCorreo(),
                invitado.getTelefono(),
                invitado.getRestriccionDietetica(),
                idInvitado,
                idEvento,
                idInvitado) > 0;
    }

    // ELIMINAR INVITADO DEL EVENTO Y DE SU REGISTRO
    // Si quedan asociaciones antiguas, se revierte toda la transacción.
    @Transactional
    public boolean eliminarDeEvento(
            Integer idEvento,
            Integer idInvitado) {

        if (!existeAsociacion(idEvento, idInvitado)) {
            return false;
        }

        boolean asociacionEliminada = desasociarInvitado(
                idEvento,
                idInvitado);

        if (!asociacionEliminada) {
            return false;
        }

        if (tieneEventosAsociados(idInvitado)) {
            throw new IllegalStateException(
                    "El invitado tiene asociaciones con otros eventos. "
                    + "No se eliminó para proteger esos registros.");
        }

        String sql = """
                DELETE FROM invitado
                WHERE id_invitado = ?
                """;

        return jdbcTemplate.update(sql, idInvitado) > 0;
    }

}