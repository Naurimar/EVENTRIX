package eventrix_api.service;

import eventrix_api.model.Usuario;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cada servicio contratado genera UNA solicitud independiente.
 * Estados: PENDIENTE, CONFIRMADA, RECHAZADA, CANCELADA, EN_EJECUCION, FINALIZADA.
 * Un rechazo o una cancelación NUNCA afecta a las demás solicitudes del evento.
 */
@Service
public class SolicitudServicioService {

    private static final Set<String> ACTIVAS = Set.of("PENDIENTE", "CONFIRMADA", "EN_EJECUCION", "FINALIZADA");

    private final JdbcTemplate jdbc;
    private final ServicioProveedorService base;
    private final NotificacionService notificaciones;

    @org.springframework.beans.factory.annotation.Value("${eventrix.plazos.respuesta-horas:48}")
    private int plazoRespuestaHoras;
    @org.springframework.beans.factory.annotation.Value("${eventrix.plazos.respuesta-cancelacion-horas:24}")
    private int plazoRespuestaCancelacionHoras;
    @org.springframework.beans.factory.annotation.Value("${eventrix.plazos.cancelacion-dias:7}")
    private int plazoCancelacionDias;

    public SolicitudServicioService(JdbcTemplate jdbc, ServicioProveedorService base,
                                    NotificacionService notificaciones) {
        this.jdbc = jdbc;
        this.base = base;
        this.notificaciones = notificaciones;
    }

    private ResponseStatusException mal(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    private ResponseStatusException prohibido(String m) { return new ResponseStatusException(HttpStatus.FORBIDDEN, m); }
    private ResponseStatusException noEncontrado(String m) { return new ResponseStatusException(HttpStatus.NOT_FOUND, m); }

    private static String codigo(Object id) { return "SRV-" + String.format("%06d", ((Number) id).intValue()); }

    private void avisar(Integer idUsuario, String titulo, String mensaje, Integer idSolicitud) {
        try {
            notificaciones.crear(idUsuario, titulo, mensaje, "SERVICIO", idSolicitud, "SERVICIO");
        } catch (Exception e) {
            System.err.println("No se pudo crear la notificación: " + e.getMessage());
        }
    }

    private static final java.time.format.DateTimeFormatter DIA = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final java.time.format.DateTimeFormatter DIA_HORA = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static String dia(java.time.LocalDate d) { return d.format(DIA); }

    /** El conector de MySQL entrega las fechas con hora como Timestamp o como LocalDateTime, según la versión. */
    private static java.time.LocalDateTime fechaHora(Object t) {
        if (t instanceof java.sql.Timestamp ts) return ts.toLocalDateTime();
        if (t instanceof java.time.LocalDateTime l) return l;
        return null;
    }

    private static String diaHora(Object t) {
        java.time.LocalDateTime l = fechaHora(t);
        return l == null ? String.valueOf(t) : l.format(DIA_HORA);
    }

    /** Lee un plazo guardado en la solicitud y lo devuelve ya formateado para mostrarlo en un aviso. */
    private String plazoDe(Integer id, String columna) {
        Object v = jdbc.queryForObject("SELECT " + columna + " FROM solicitud_servicio WHERE id_solicitud = ?", Object.class, id);
        return v == null ? "" : diaHora(v);
    }

    /** Fechas y plazos de una fila, listos para el frontend, y si todavía se puede cancelar o cambiar la fecha. */
    private void completar(Map<String, Object> f) {
        for (String k : List.of("limiteRespuesta", "cancelacionLimite", "cambioFechaLimite")) {
            java.time.LocalDateTime l = fechaHora(f.get(k));
            if (l != null) f.put(k, l.toString());
        }
        if (f.get("cambioFechaNueva") != null) f.put("cambioFechaNueva", fechaDe(f.get("cambioFechaNueva")).toString());
        java.time.LocalDate hasta = fechaDe(f.get("fechaServicio")).minusDays(plazoCancelacionDias);
        f.put("modificableHasta", hasta.toString());
        f.put("modificable", !java.time.LocalDate.now().isAfter(hasta));
    }

    private void exigirDentroDelPlazo(java.time.LocalDate fechaServicio, String accion) {
        java.time.LocalDate hasta = fechaServicio.minusDays(plazoCancelacionDias);
        if (java.time.LocalDate.now().isAfter(hasta)) {
            throw mal("Ya no se puede " + accion + ": faltan menos de " + plazoCancelacionDias
                    + " días para el servicio (fecha límite: " + dia(hasta) + ") y el proveedor ya tiene todo preparado. "
                    + "Si tienes un inconveniente, comunícate directamente con el proveedor.");
        }
    }

    /** ¿Otra reserva aceptada ocupa esa fecha? En lugares y espacios también cuenta el día anterior y el posterior. */
    private boolean ocupadaPorOtra(int idServicio, java.time.LocalDate fecha, int idExcluida) {
        List<java.time.LocalDate> reservadas = jdbc.query("""
                SELECT DISTINCT fecha_servicio FROM solicitud_servicio
                WHERE id_servicio = ? AND estado IN ('CONFIRMADA','EN_EJECUCION') AND id_solicitud <> ?
                """, (rs, i) -> rs.getDate(1).toLocalDate(), idServicio, idExcluida);
        int holgura = base.esEspacio(idServicio) ? 1 : 0;
        for (java.time.LocalDate r : reservadas) {
            if (!fecha.isBefore(r.minusDays(holgura)) && !fecha.isAfter(r.plusDays(holgura))) return true;
        }
        return false;
    }

    // ---------- el evento debe ser del cliente ----------
    private Map<String, Object> eventoDelCliente(Integer idEvento, Usuario u) {
        List<Map<String, Object>> r = jdbc.queryForList(
                "SELECT id_evento, id_usuario, nombre, fecha, hora_inicio FROM evento WHERE id_evento = ?", idEvento);
        if (r.isEmpty()) throw noEncontrado("Evento no encontrado");
        Map<String, Object> ev = r.get(0);
        String rol = base.rol(u);
        if (!"ADMINISTRADOR".equals(rol)
                && !("CLIENTE".equals(rol) && u.getId().equals(ev.get("id_usuario")))) {
            throw prohibido("Solo puedes contratar servicios para tus propios eventos");
        }
        return ev;
    }

    // ---------- crear solicitudes (una por servicio) ----------
    @SuppressWarnings("unchecked")
    @Transactional
    public List<Map<String, Object>> crear(Map<String, Object> d, Authentication auth) {
        Usuario u = base.usuario(auth);
        int idEvento;
        try { idEvento = Integer.parseInt(String.valueOf(d.get("idEvento"))); }
        catch (Exception e) { throw mal("Elige el evento"); }

        Map<String, Object> ev = eventoDelCliente(idEvento, u);

        if (!(d.get("items") instanceof List<?> lista) || lista.isEmpty()) {
            throw mal("Selecciona al menos un servicio");
        }
        Integer idPlantilla = null;
        if (d.get("idPlantilla") != null && !String.valueOf(d.get("idPlantilla")).isBlank()) {
            idPlantilla = Integer.valueOf(String.valueOf(d.get("idPlantilla")));
        }

        List<Map<String, Object>> creadas = new ArrayList<>();
        Set<Integer> yaEnLote = new java.util.HashSet<>();

        Set<Integer> serviciosDelLote = new java.util.HashSet<>();
        for (Object o : lista) {
            Map<String, Object> x = (Map<String, Object>) o;
            serviciosDelLote.add(Integer.parseInt(String.valueOf(x.get("idServicio"))));
        }

        for (Object o : lista) {
            Map<String, Object> it = (Map<String, Object>) o;
            int idServicio = Integer.parseInt(String.valueOf(it.get("idServicio")));
            int cantidad = it.get("cantidad") == null ? 1 : Integer.parseInt(String.valueOf(it.get("cantidad")));
            if (cantidad < 1 || cantidad > 10000) throw mal("La cantidad no es válida");
            if (!yaEnLote.add(idServicio)) continue;

            List<Map<String, Object>> sv = jdbc.queryForList("""
                    SELECT s.id_servicio, s.nombre, s.precio, s.id_usuario, s.tipo_cobro
                    FROM servicio s
                    JOIN usuario up ON up.id_usuario = s.id_usuario
                    JOIN perfil_proveedor pp ON pp.id_usuario = s.id_usuario
                    WHERE s.id_servicio = ? AND s.activo = 1 AND s.disponible = 1
                      AND up.estado = 1 AND pp.estado_verificacion = 'APROBADO'
                    """, idServicio);
            if (sv.isEmpty()) throw mal("Uno de los servicios ya no está disponible");
            Map<String, Object> s = sv.get(0);
            if ("EVENTO".equals(String.valueOf(s.get("tipo_cobro")))) cantidad = 1;

            // Combo: el descuento solo vale si se contratan completos todos los servicios del combo.
            Object precioAplicado = s.get("precio");
            if (it.get("idCombo") != null && !String.valueOf(it.get("idCombo")).isBlank()) {
                int idCombo = Integer.parseInt(String.valueOf(it.get("idCombo")));
                List<Map<String, Object>> cb = jdbc.queryForList(
                        "SELECT descuento_pct FROM combo_proveedor WHERE id_combo = ? AND activo = 1 AND id_usuario = ?",
                        idCombo, s.get("id_usuario"));
                if (cb.isEmpty()) throw mal("Uno de los combos ya no está disponible");
                List<Integer> delCombo = jdbc.queryForList(
                        "SELECT id_servicio FROM combo_servicio WHERE id_combo = ?", Integer.class, idCombo);
                if (!delCombo.contains(idServicio) || !serviciosDelLote.containsAll(delCombo)) {
                    throw mal("El combo debe contratarse completo, con todos sus servicios.");
                }
                java.math.BigDecimal pct = new java.math.BigDecimal(String.valueOf(cb.get(0).get("descuento_pct")));
                precioAplicado = new java.math.BigDecimal(String.valueOf(s.get("precio")))
                        .multiply(java.math.BigDecimal.valueOf(100).subtract(pct))
                        .divide(java.math.BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
            }

            Integer repetida = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM solicitud_servicio
                    WHERE id_evento = ? AND id_servicio = ? AND estado IN ('PENDIENTE','CONFIRMADA','EN_EJECUCION','FINALIZADA')
                    """, Integer.class, idEvento, idServicio);
            if (repetida != null && repetida > 0) {
                throw mal("Ya solicitaste «" + s.get("nombre") + "» para este evento");
            }

            base.exigirDisponible(idServicio, String.valueOf(s.get("nombre")), fechaDe(ev.get("fecha")));

            jdbc.update("""
                    INSERT INTO solicitud_servicio
                      (id_evento, id_servicio, id_plantilla, cantidad, fecha_servicio, hora_inicio, precio_unitario, estado, limite_respuesta)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDIENTE',
                            GREATEST(LEAST(DATE_ADD(NOW(), INTERVAL ? HOUR), TIMESTAMP(?)), DATE_ADD(NOW(), INTERVAL 1 HOUR)))
                    """, idEvento, idServicio, idPlantilla, cantidad, ev.get("fecha"), ev.get("hora_inicio"), precioAplicado,
                    plazoRespuestaHoras, ev.get("fecha"));
            Integer id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);

            Map<String, Object> r = new LinkedHashMap<>();
            r.put("idSolicitud", id);
            r.put("codigo", codigo(id));
            r.put("servicio", s.get("nombre"));
            r.put("estado", "PENDIENTE");
            creadas.add(r);

            avisar((Integer) s.get("id_usuario"), "Nueva solicitud de servicio",
                    "Tienes una solicitud para «" + s.get("nombre") + "» en el evento «" + ev.get("nombre") + "». "
                            + "Respóndela antes del " + plazoDe(id, "limite_respuesta") + "; si no, se rechazará automáticamente.", id);
        }
        return creadas;
    }

    // ---------- eventos del cliente (o todos, si es administrador) con su resumen ----------
    public List<Map<String, Object>> misEventos(Authentication auth) {
        Usuario u = base.usuario(auth);
        String rol = base.rol(u);
        if (!"CLIENTE".equals(rol) && !"ADMINISTRADOR".equals(rol)) throw prohibido("No autorizado");

        String sql = """
                SELECT e.id_evento AS idEvento, e.nombre, e.tipo, e.fecha, e.num_invitados AS numInvitados,
                       COUNT(sl.id_solicitud) AS total,
                       COALESCE(SUM(sl.estado = 'PENDIENTE'), 0) AS pendientes,
                       COALESCE(SUM(sl.estado = 'CONFIRMADA'), 0) AS confirmadas,
                       COALESCE(SUM(sl.estado = 'EN_EJECUCION'), 0) AS enEjecucion,
                       COALESCE(SUM(sl.estado = 'FINALIZADA'), 0) AS finalizadas,
                       COALESCE(SUM(sl.estado = 'RECHAZADA'), 0) AS rechazadas,
                       COALESCE(SUM(sl.estado = 'CANCELADA'), 0) AS canceladas,
                       COALESCE(SUM(CASE WHEN sl.estado IN ('PENDIENTE','CONFIRMADA','EN_EJECUCION','FINALIZADA')
                                         THEN sl.cantidad * sl.precio_unitario ELSE 0 END), 0) AS totalEstimado
                FROM evento e LEFT JOIN solicitud_servicio sl ON sl.id_evento = e.id_evento
                """;
        String cierre = " GROUP BY e.id_evento, e.nombre, e.tipo, e.fecha, e.num_invitados ORDER BY e.fecha DESC";
        List<Map<String, Object>> filas = "ADMINISTRADOR".equals(rol)
                ? jdbc.queryForList(sql + cierre)
                : jdbc.queryForList(sql + " WHERE e.id_usuario = ?" + cierre, u.getId());

        for (Map<String, Object> f : filas) {
            long pend = ((Number) f.get("pendientes")).longValue();
            long conf = ((Number) f.get("confirmadas")).longValue();
            long ejec = ((Number) f.get("enEjecucion")).longValue();
            long fin = ((Number) f.get("finalizadas")).longValue();
            long activas = pend + conf + ejec + fin;
            f.put("estadoGeneral", ((Number) f.get("total")).longValue() == 0 ? "Sin reservas"
                    : activas == 0 ? "Sin servicios activos"
                    : pend > 0 ? "En revisión"
                    : ejec > 0 ? "En ejecución"
                    : fin == activas ? "Finalizado" : "Confirmado");
        }
        return filas;
    }

    // ---------- consultar las solicitudes de un evento ----------
    public Map<String, Object> deEvento(Integer idEvento, Authentication auth) {
        Usuario u = base.usuario(auth);
        eventoDelCliente(idEvento, u);

        List<Map<String, Object>> filas = jdbc.queryForList("""
                SELECT sl.id_solicitud AS idSolicitud, sl.id_servicio AS idServicio, s.id_tipo AS idTipo,
                       t.nombre_tipo AS categoria, s.nombre AS servicio, s.imagen_url AS imagenUrl, sl.cantidad,
                       sl.precio_unitario AS precioUnitario, (sl.cantidad * sl.precio_unitario) AS subtotal,
                       sl.estado, sl.motivo, sl.calificacion, sl.fecha_servicio AS fechaServicio,
                       sl.cancelacion_estado AS cancelacionEstado, sl.cancelacion_motivo AS cancelacionMotivo,
                       sl.limite_respuesta AS limiteRespuesta, sl.cancelacion_respuesta AS cancelacionRespuesta,
                       sl.cancelacion_limite AS cancelacionLimite, sl.cambio_fecha_estado AS cambioFechaEstado,
                       sl.cambio_fecha_nueva AS cambioFechaNueva, sl.cambio_fecha_motivo AS cambioFechaMotivo,
                       sl.cambio_fecha_respuesta AS cambioFechaRespuesta, sl.cambio_fecha_limite AS cambioFechaLimite,
                       (SELECT r2.nombre_rol FROM usuario u2 JOIN rol r2 ON r2.id_rol = u2.id_rol WHERE u2.id_usuario = sl.cancelacion_por) AS cancelacionPorRol,
                       (SELECT COALESCE(SUM(p.monto),0) FROM pago_servicio p WHERE p.id_solicitud = sl.id_solicitud AND p.estado = 'CONFIRMADO') AS pagado,
                       COALESCE(NULLIF(pp.razon_social,''), pp.nombre_completo, up.nombre) AS proveedor
                FROM solicitud_servicio sl
                JOIN servicio s ON s.id_servicio = sl.id_servicio
                JOIN tipo_servicio t ON t.id_tipo = s.id_tipo
                JOIN usuario up ON up.id_usuario = s.id_usuario
                LEFT JOIN perfil_proveedor pp ON pp.id_usuario = s.id_usuario
                WHERE sl.id_evento = ? ORDER BY sl.id_solicitud DESC
                """, idEvento);

        for (Map<String, Object> f : filas) {
            f.put("codigo", codigo(f.get("idSolicitud")));
            f.put("saldo", ((BigDecimal) f.get("subtotal")).subtract((BigDecimal) f.get("pagado")).max(BigDecimal.ZERO));
            completar(f);
        }

        int pend = 0, conf = 0, rech = 0, canc = 0, ejec = 0, fin = 0;
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> f : filas) {
            String e = String.valueOf(f.get("estado"));
            switch (e) {
                case "PENDIENTE" -> pend++;
                case "CONFIRMADA" -> conf++;
                case "RECHAZADA" -> rech++;
                case "CANCELADA" -> canc++;
                case "EN_EJECUCION" -> ejec++;
                case "FINALIZADA" -> fin++;
                default -> { }
            }
            if (ACTIVAS.contains(e)) total = total.add((BigDecimal) f.get("subtotal"));
        }

        int activas = pend + conf + ejec + fin;
        String general = activas == 0 && rech + canc == 0 ? "Sin servicios"
                : activas == 0 ? "Sin servicios activos"
                : pend > 0 ? "En revisión"
                : ejec > 0 ? "En ejecución"
                : fin == activas ? "Finalizado"
                : "Confirmado";

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("solicitudes", filas);
        r.put("pendientes", pend);
        r.put("confirmadas", conf);
        r.put("rechazadas", rech);
        r.put("canceladas", canc);
        r.put("enEjecucion", ejec);
        r.put("finalizadas", fin);
        r.put("total", total);
        r.put("estadoGeneral", general);
        return r;
    }

    // ---------- datos de una solicitud + permisos ----------
    private Map<String, Object> cargar(Integer id) {
        List<Map<String, Object>> r = jdbc.queryForList("""
                SELECT sl.id_solicitud, sl.estado, sl.id_servicio, sl.fecha_servicio, sl.id_evento,
                       s.id_usuario AS id_proveedor, s.nombre AS servicio, e.id_usuario AS id_cliente, e.nombre AS evento
                FROM solicitud_servicio sl
                JOIN servicio s ON s.id_servicio = sl.id_servicio
                JOIN evento e ON e.id_evento = sl.id_evento
                WHERE sl.id_solicitud = ?
                """, id);
        if (r.isEmpty()) throw noEncontrado("Solicitud no encontrada");
        return r.get(0);
    }

    private void exigirProveedorDe(Map<String, Object> s, Usuario u) {
        if (!"ADMINISTRADOR".equals(base.rol(u)) && !u.getId().equals(s.get("id_proveedor"))) {
            throw prohibido("Esta solicitud no es tuya");
        }
    }

    private static java.time.LocalDate fechaDe(Object f) {
        if (f instanceof java.sql.Date d) return d.toLocalDate();
        if (f instanceof java.time.LocalDate l) return l;
        return java.time.LocalDate.parse(String.valueOf(f).substring(0, 10));
    }

    // ---------- proveedor: aceptar o rechazar ----------
    @Transactional
    public void responder(Integer id, String estado, String motivo, Authentication auth) {
        Usuario u = base.usuario(auth);
        Map<String, Object> s = cargar(id);
        exigirProveedorDe(s, u);

        if (!"PENDIENTE".equals(s.get("estado"))) throw mal("Esta solicitud ya fue respondida");
        if (!Set.of("CONFIRMADA", "RECHAZADA").contains(estado)) throw mal("Estado no válido");

        Boolean vencida = jdbc.queryForObject(
                "SELECT limite_respuesta IS NOT NULL AND limite_respuesta <= NOW() FROM solicitud_servicio WHERE id_solicitud = ?",
                Boolean.class, id);
        if (Boolean.TRUE.equals(vencida)) {
            throw mal("El plazo para responder esta solicitud terminó. El sistema la rechazará automáticamente en unos minutos.");
        }

        int idServicio = ((Number) s.get("id_servicio")).intValue();
        java.time.LocalDate diaServicio = fechaDe(s.get("fecha_servicio"));
        if ("CONFIRMADA".equals(estado) && ocupadaPorOtra(idServicio, diaServicio, id)) {
            throw mal("Ya aceptaste este servicio para esa fecha con otro cliente (en lugares y espacios también cuentan el día anterior y el posterior).");
        }

        String m = motivo == null || motivo.isBlank() ? null : motivo.trim().substring(0, Math.min(motivo.trim().length(), 300));
        jdbc.update("UPDATE solicitud_servicio SET estado=?, motivo=?, limite_respuesta=NULL WHERE id_solicitud=?", estado, m, id);
        if ("CONFIRMADA".equals(estado)) {
            // Al aceptar, el servicio se desactiva ese día (en espacios, también el anterior y el posterior).
            base.bloquearAlConfirmar(idServicio, diaServicio);
            // Las demás solicitudes que quedaron sobre esa fecha se rechazan y se avisa a esos clientes.
            rechazarCompetidoras(idServicio, String.valueOf(s.get("servicio")), diaServicio, id);
        }

        avisar((Integer) s.get("id_cliente"),
                "CONFIRMADA".equals(estado) ? "Servicio confirmado" : "Servicio rechazado",
                "«" + s.get("servicio") + "» fue " + ("CONFIRMADA".equals(estado) ? "confirmado" : "rechazado")
                        + " para tu evento «" + s.get("evento") + "»."
                        + ("RECHAZADA".equals(estado) ? " Puedes elegir otro proveedor; tus demás servicios siguen igual." : ""),
                id);
    }

    // ---------- proveedor: iniciar y finalizar el servicio ----------
    @Transactional
    public void avance(Integer id, String estado, Authentication auth) {
        Usuario u = base.usuario(auth);
        Map<String, Object> s = cargar(id);
        exigirProveedorDe(s, u);

        String actual = String.valueOf(s.get("estado"));
        boolean valido = ("EN_EJECUCION".equals(estado) && "CONFIRMADA".equals(actual))
                || ("FINALIZADA".equals(estado) && "EN_EJECUCION".equals(actual));
        if (!valido) throw mal("No se puede pasar de " + actual + " a " + estado);

        // El servicio solo puede iniciar cuando el cliente ya pagó el anticipo.
        if ("EN_EJECUCION".equals(estado)) {
            java.math.BigDecimal subtotal = jdbc.queryForObject(
                    "SELECT cantidad*precio_unitario FROM solicitud_servicio WHERE id_solicitud=?",
                    java.math.BigDecimal.class, id);
            java.math.BigDecimal pagado = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(monto),0) FROM pago_servicio WHERE id_solicitud=? AND estado='CONFIRMADO'",
                    java.math.BigDecimal.class, id);
            java.math.BigDecimal requerido = subtotal
                    .multiply(eventrix_api.config.Anticipo.TASA)
                    .min(subtotal)
                    .setScale(2, java.math.RoundingMode.HALF_UP);
            if (pagado.signum() <= 0 || pagado.compareTo(requerido) < 0) {
                throw mal("El cliente aún no ha pagado el anticipo ("
                        + eventrix_api.config.Anticipo.PORCENTAJE
                        + " %). Podrás iniciar el servicio cuando se complete.");
            }
        }

        jdbc.update("UPDATE solicitud_servicio SET estado=? WHERE id_solicitud=?", estado, id);
        avisar((Integer) s.get("id_cliente"),
                "EN_EJECUCION".equals(estado) ? "Servicio en ejecución" : "Servicio finalizado",
                "«" + s.get("servicio") + "» está " + ("EN_EJECUCION".equals(estado) ? "en ejecución" : "finalizado")
                        + ". " + ("FINALIZADA".equals(estado) ? "Ya puedes calificar al proveedor." : ""),
                id);
    }

    // ---------- cliente: cancelar ----------
    @Transactional
    public void cancelar(Integer id, String motivo, Authentication auth) {
        Usuario u = base.usuario(auth);
        Map<String, Object> s = cargar(id);

        if (!"ADMINISTRADOR".equals(base.rol(u)) && !u.getId().equals(s.get("id_cliente"))) {
            throw prohibido("Esta solicitud no es tuya");
        }
        boolean admin = "ADMINISTRADOR".equals(base.rol(u));
        if (!Set.of("PENDIENTE", "CONFIRMADA").contains(String.valueOf(s.get("estado")))
                || (!admin && !"PENDIENTE".equals(String.valueOf(s.get("estado"))))) {
            throw mal("Una reserva ya aceptada se cancela con una solicitud de cancelación y una razón.");
        }
        Integer pagos = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pago_servicio WHERE id_solicitud=? AND estado='CONFIRMADO'", Integer.class, id);
        if (pagos != null && pagos > 0) {
            throw mal("Esta solicitud ya tiene pagos. Comunícate con el administrador para cancelarla.");
        }
        String m = motivo == null || motivo.isBlank() ? null : motivo.trim().substring(0, Math.min(motivo.trim().length(), 300));
        jdbc.update("UPDATE solicitud_servicio SET estado='CANCELADA', motivo=? WHERE id_solicitud=?", m, id);
        avisar((Integer) s.get("id_proveedor"), "Solicitud cancelada",
                "El cliente canceló «" + s.get("servicio") + "» del evento «" + s.get("evento") + "».", id);
    }

    // ---------- cliente: calificar ----------
    // ---------- cancelación de reservas aceptadas ----------
    private List<Integer> administradores() {
        return jdbc.queryForList("SELECT u.id_usuario FROM usuario u JOIN rol r ON r.id_rol=u.id_rol WHERE r.nombre_rol='ADMINISTRADOR' AND u.estado=1", Integer.class);
    }

    /** El cliente o el proveedor piden cancelar una reserva aceptada, con una razón. */
    @Transactional
    public void solicitarCancelacion(Integer id, String motivo, Authentication auth) {
        Usuario u = base.usuario(auth);
        Map<String, Object> s = cargar(id);
        boolean cliente = u.getId().equals(s.get("id_cliente"));
        boolean proveedor = u.getId().equals(s.get("id_proveedor"));
        if (!cliente && !proveedor) throw prohibido("Esta reserva no es tuya");
        if (!Set.of("CONFIRMADA", "EN_EJECUCION").contains(String.valueOf(s.get("estado")))) {
            throw mal("Solo las reservas aceptadas necesitan una solicitud de cancelación.");
        }
        String estadoCanc = jdbc.queryForObject("SELECT COALESCE(cancelacion_estado,'') FROM solicitud_servicio WHERE id_solicitud=?", String.class, id);
        if ("SOLICITADA".equals(estadoCanc)) throw mal("Ya hay una solicitud de cancelación en revisión.");
        // El cliente solo puede cancelar mientras falten más días que el plazo: después el proveedor ya tiene todo preparado.
        if (cliente) exigirDentroDelPlazo(fechaDe(s.get("fecha_servicio")), "cancelar esta reserva");
        String razon = motivo == null ? "" : motivo.trim();
        if (razon.length() < 10) throw mal("Cuéntanos la razón de la cancelación (mínimo 10 caracteres).");
        if (razon.length() > 300) razon = razon.substring(0, 300);
        jdbc.update("""
                UPDATE solicitud_servicio SET cancelacion_estado='SOLICITADA', cancelacion_motivo=?, cancelacion_por=?, cancelacion_en=NOW(),
                       cancelacion_respuesta=NULL, cancelacion_limite=DATE_ADD(NOW(), INTERVAL ? HOUR)
                WHERE id_solicitud=?
                """, razon, u.getId(), plazoRespuestaCancelacionHoras, id);
        String quien = cliente ? "El cliente" : "El proveedor";
        Integer otro = cliente ? (Integer) s.get("id_proveedor") : (Integer) s.get("id_cliente");
        avisar(otro, "Solicitud de cancelación",
                quien + " pidió cancelar «" + s.get("servicio") + "». Puedes aceptar o rechazar la cancelación; responde antes del "
                        + plazoDe(id, "cancelacion_limite") + ". Si no hay respuesta, la revisará el administrador.", id);
        for (Integer admin : administradores()) {
            avisar(admin, "Cancelación por revisar",
                    quien + " pidió cancelar «" + s.get("servicio") + "» del evento «" + s.get("evento") + "». Razón: " + razon, id);
        }
    }

    /** Resuelve la cancelación: la aprueba el administrador o la otra parte; rechazarla deja la reserva como estaba. */
    @Transactional
    public void resolverCancelacion(Integer id, String accion, String motivo, Authentication auth) {
        Usuario u = base.usuario(auth);
        Map<String, Object> s = cargar(id);
        boolean admin = "ADMINISTRADOR".equals(base.rol(u));
        List<Map<String, Object>> c = jdbc.queryForList(
                "SELECT cancelacion_estado, cancelacion_por, cancelacion_motivo FROM solicitud_servicio WHERE id_solicitud=?", id);
        if (c.isEmpty() || !"SOLICITADA".equals(String.valueOf(c.get(0).get("cancelacion_estado")))) {
            throw mal("No hay una solicitud de cancelación pendiente.");
        }
        Integer solicitante = (Integer) c.get(0).get("cancelacion_por");
        boolean parteInvolucrada = u.getId().equals(s.get("id_cliente")) || u.getId().equals(s.get("id_proveedor"));
        if (!admin && !parteInvolucrada) throw prohibido("No puedes resolver esta cancelación");
        if (!admin && u.getId().equals(solicitante)) throw prohibido("La cancelación debe resolverla la otra parte o el administrador");
        boolean aprobar = "ACEPTAR".equalsIgnoreCase(accion) || "APROBAR".equalsIgnoreCase(accion);
        if (!aprobar && !"RECHAZAR".equalsIgnoreCase(accion)) throw mal("Acción no válida");
        String razon = motivo == null ? "" : motivo.trim();
        if (!aprobar && !admin && razon.length() < 10) {
            throw mal("Cuéntale a la otra parte por qué no se puede cancelar (mínimo 10 caracteres).");
        }
        if (razon.length() > 300) razon = razon.substring(0, 300);
        if (aprobar) {
            jdbc.update("""
                    UPDATE solicitud_servicio SET estado='CANCELADA', cancelacion_estado='APROBADA',
                           motivo=CONCAT('Cancelada: ', COALESCE(cancelacion_motivo,'')) WHERE id_solicitud=?
                    """, id);
        } else {
            jdbc.update("UPDATE solicitud_servicio SET cancelacion_estado='RECHAZADA', cancelacion_respuesta=? WHERE id_solicitud=?",
                    razon.isEmpty() ? null : razon, id);
        }
        jdbc.update("UPDATE solicitud_servicio SET cancelacion_limite=NULL WHERE id_solicitud=?", id);
        String resultado = aprobar ? "aprobada: la reserva fue cancelada y la fecha quedó libre" : "rechazada: la reserva sigue vigente";
        String msg = "La cancelación de «" + s.get("servicio") + "» fue " + resultado + "."
                + (!aprobar && !razon.isEmpty() ? " Motivo: " + razon : "");
        avisar((Integer) s.get("id_cliente"), "Cancelación " + (aprobar ? "aprobada" : "rechazada"), msg, id);
        avisar((Integer) s.get("id_proveedor"), "Cancelación " + (aprobar ? "aprobada" : "rechazada"), msg, id);
    }

    // ---------- fecha ocupada: se avisa a quienes pidieron una fecha que otro cliente ya reservó ----------
    private void rechazarCompetidoras(int idServicio, String servicio, java.time.LocalDate fecha, int idExcluida) {
        int holgura = base.esEspacio(idServicio) ? 1 : 0;
        java.sql.Date desde = java.sql.Date.valueOf(fecha.minusDays(holgura));
        java.sql.Date hasta = java.sql.Date.valueOf(fecha.plusDays(holgura));
        String motivo = "Fecha ocupada: el proveedor aceptó otra reserva para esa fecha.";

        List<Map<String, Object>> otras = jdbc.queryForList("""
                SELECT sl.id_solicitud, sl.fecha_servicio, e.id_usuario AS id_cliente, e.nombre AS evento
                FROM solicitud_servicio sl JOIN evento e ON e.id_evento = sl.id_evento
                WHERE sl.id_servicio = ? AND sl.estado = 'PENDIENTE' AND sl.id_solicitud <> ?
                  AND sl.fecha_servicio BETWEEN ? AND ?
                """, idServicio, idExcluida, desde, hasta);
        for (Map<String, Object> o : otras) {
            Integer idOtra = ((Number) o.get("id_solicitud")).intValue();
            jdbc.update("UPDATE solicitud_servicio SET estado='RECHAZADA', motivo=?, limite_respuesta=NULL WHERE id_solicitud=?", motivo, idOtra);
            avisar((Integer) o.get("id_cliente"), "Fecha ocupada",
                    "La fecha " + dia(fechaDe(o.get("fecha_servicio"))) + " de «" + servicio + "» ya está ocupada: el proveedor aceptó otra reserva. "
                            + "Tu solicitud para el evento «" + o.get("evento") + "» se cerró. Puedes elegir otra fecha u otro proveedor; tus demás servicios siguen igual.",
                    idOtra);
        }

        List<Map<String, Object>> cambios = jdbc.queryForList("""
                SELECT sl.id_solicitud, sl.cambio_fecha_nueva, e.id_usuario AS id_cliente, e.nombre AS evento
                FROM solicitud_servicio sl JOIN evento e ON e.id_evento = sl.id_evento
                WHERE sl.id_servicio = ? AND sl.cambio_fecha_estado = 'SOLICITADO' AND sl.id_solicitud <> ?
                  AND sl.cambio_fecha_nueva BETWEEN ? AND ?
                """, idServicio, idExcluida, desde, hasta);
        for (Map<String, Object> c : cambios) {
            Integer idOtra = ((Number) c.get("id_solicitud")).intValue();
            jdbc.update("UPDATE solicitud_servicio SET cambio_fecha_estado='RECHAZADO', cambio_fecha_respuesta=?, cambio_fecha_limite=NULL WHERE id_solicitud=?",
                    motivo, idOtra);
            avisar((Integer) c.get("id_cliente"), "Fecha ocupada",
                    "La fecha " + dia(fechaDe(c.get("cambio_fecha_nueva"))) + " que pediste para «" + servicio + "» ya está ocupada: el proveedor aceptó otra reserva. "
                            + "Tu reserva del evento «" + c.get("evento") + "» conserva su fecha original; puedes pedir otra fecha.",
                    idOtra);
        }
    }

    // ---------- cliente: pedir un cambio de fecha ----------
    @Transactional
    public void solicitarCambioFecha(Integer id, String fechaTexto, String motivo, Authentication auth) {
        Usuario u = base.usuario(auth);
        Map<String, Object> s = cargar(id);
        if (!u.getId().equals(s.get("id_cliente"))) throw prohibido("Solo el cliente de esta reserva puede pedir el cambio de fecha");
        String estado = String.valueOf(s.get("estado"));
        if (!Set.of("PENDIENTE", "CONFIRMADA").contains(estado)) {
            throw mal("Solo se puede cambiar la fecha de reservas pendientes o aceptadas que aún no empiezan.");
        }
        Map<String, Object> c = jdbc.queryForMap(
                "SELECT COALESCE(cambio_fecha_estado,'') AS ce, COALESCE(cancelacion_estado,'') AS ca FROM solicitud_servicio WHERE id_solicitud = ?", id);
        if ("SOLICITADO".equals(c.get("ce"))) throw mal("Ya hay un cambio de fecha esperando la respuesta del proveedor.");
        if ("SOLICITADA".equals(c.get("ca"))) throw mal("Esta reserva tiene una cancelación en revisión. Espera su resultado antes de pedir otro cambio.");

        java.time.LocalDate actual = fechaDe(s.get("fecha_servicio"));
        exigirDentroDelPlazo(actual, "cambiar la fecha");

        java.time.LocalDate nueva;
        try { nueva = java.time.LocalDate.parse(fechaTexto == null ? "" : fechaTexto.trim()); }
        catch (Exception e) { throw mal("Elige una fecha válida"); }
        if (!nueva.isAfter(java.time.LocalDate.now())) throw mal("La nueva fecha debe ser posterior a hoy.");
        if (nueva.equals(actual)) throw mal("Elige una fecha distinta a la actual.");
        String razon = motivo == null ? "" : motivo.trim();
        if (razon.length() < 10) throw mal("Cuéntale al proveedor por qué necesitas el cambio (mínimo 10 caracteres).");
        if (razon.length() > 300) razon = razon.substring(0, 300);

        int idServicio = ((Number) s.get("id_servicio")).intValue();
        if (ocupadaPorOtra(idServicio, nueva, id)) {
            throw mal("«" + s.get("servicio") + "» no está libre el " + dia(nueva) + ": ya tiene otra reserva aceptada. Elige otra fecha.");
        }

        jdbc.update("""
                UPDATE solicitud_servicio SET cambio_fecha_estado='SOLICITADO', cambio_fecha_nueva=?, cambio_fecha_motivo=?,
                       cambio_fecha_respuesta=NULL, cambio_fecha_limite=DATE_ADD(NOW(), INTERVAL ? HOUR)
                WHERE id_solicitud=?
                """, java.sql.Date.valueOf(nueva), razon, plazoRespuestaCancelacionHoras, id);
        avisar((Integer) s.get("id_proveedor"), "Cambio de fecha solicitado",
                "El cliente pidió pasar «" + s.get("servicio") + "» del " + dia(actual) + " al " + dia(nueva)
                        + " (evento «" + s.get("evento") + "»). Motivo: " + razon + ". Respóndelo antes del "
                        + plazoDe(id, "cambio_fecha_limite") + "; si no, se mantiene la fecha original.", id);
    }

    // ---------- proveedor: aceptar o rechazar el cambio de fecha ----------
    @Transactional
    public void resolverCambioFecha(Integer id, String accion, String motivo, Authentication auth) {
        Usuario u = base.usuario(auth);
        Map<String, Object> s = cargar(id);
        exigirProveedorDe(s, u);
        boolean admin = "ADMINISTRADOR".equals(base.rol(u));

        List<Map<String, Object>> c = jdbc.queryForList("""
                SELECT cambio_fecha_estado AS ce, cambio_fecha_nueva AS nueva,
                       (cambio_fecha_limite IS NOT NULL AND cambio_fecha_limite <= NOW()) AS vencido
                FROM solicitud_servicio WHERE id_solicitud = ?
                """, id);
        if (c.isEmpty() || !"SOLICITADO".equals(String.valueOf(c.get(0).get("ce")))) throw mal("No hay un cambio de fecha pendiente.");
        boolean aceptar = "ACEPTAR".equalsIgnoreCase(accion);
        if (!aceptar && !"RECHAZAR".equalsIgnoreCase(accion)) throw mal("Acción no válida");
        if (((Number) c.get(0).get("vencido")).intValue() != 0) {
            throw mal("El plazo para responder este cambio terminó; se mantiene la fecha original.");
        }

        java.time.LocalDate actual = fechaDe(s.get("fecha_servicio"));
        java.time.LocalDate nueva = fechaDe(c.get(0).get("nueva"));
        int idServicio = ((Number) s.get("id_servicio")).intValue();

        if (aceptar) {
            if (!nueva.isAfter(java.time.LocalDate.now())) throw mal("La fecha pedida ya pasó.");
            if (ocupadaPorOtra(idServicio, nueva, id)) {
                throw mal("No puedes aceptar: ya tienes otra reserva aceptada que ocupa el " + dia(nueva) + ".");
            }
            jdbc.update("""
                    UPDATE solicitud_servicio SET fecha_servicio=?, cambio_fecha_estado='ACEPTADO', cambio_fecha_respuesta=NULL, cambio_fecha_limite=NULL
                    WHERE id_solicitud=?
                    """, java.sql.Date.valueOf(nueva), id);
            if ("CONFIRMADA".equals(s.get("estado"))) {
                base.bloquearAlConfirmar(idServicio, nueva);
                rechazarCompetidoras(idServicio, String.valueOf(s.get("servicio")), nueva, id);
            }
            avisar((Integer) s.get("id_cliente"), "Cambio de fecha aceptado",
                    "El proveedor aceptó el cambio: «" + s.get("servicio") + "» ahora es el " + dia(nueva) + " (antes " + dia(actual) + ").", id);
        } else {
            String razon = motivo == null ? "" : motivo.trim();
            if (!admin && razon.length() < 10) throw mal("Cuéntale al cliente por qué no puedes cambiar la fecha (mínimo 10 caracteres).");
            if (razon.length() > 300) razon = razon.substring(0, 300);
            jdbc.update("UPDATE solicitud_servicio SET cambio_fecha_estado='RECHAZADO', cambio_fecha_respuesta=?, cambio_fecha_limite=NULL WHERE id_solicitud=?",
                    razon.isEmpty() ? null : razon, id);
            avisar((Integer) s.get("id_cliente"), "Cambio de fecha rechazado",
                    "El proveedor no pudo cambiar «" + s.get("servicio") + "» al " + dia(nueva) + ". Se mantiene el " + dia(actual) + "."
                            + (razon.isEmpty() ? "" : " Motivo: " + razon), id);
        }
    }

    // ---------- plazos vencidos (los ejecuta el programador de tareas cada pocos minutos) ----------
    @Transactional
    public void procesarVencimientos() {
        // 1. Aviso al proveedor cuando le quedan menos de 12 horas para responder.
        List<Map<String, Object>> proximas = jdbc.queryForList("""
                SELECT sl.id_solicitud, sl.limite_respuesta, s.id_usuario AS id_proveedor, s.nombre AS servicio, e.nombre AS evento
                FROM solicitud_servicio sl JOIN servicio s ON s.id_servicio = sl.id_servicio JOIN evento e ON e.id_evento = sl.id_evento
                WHERE sl.estado = 'PENDIENTE' AND sl.aviso_limite = 0
                  AND sl.limite_respuesta > NOW() AND sl.limite_respuesta <= DATE_ADD(NOW(), INTERVAL 12 HOUR)
                """);
        for (Map<String, Object> p : proximas) {
            Integer idSol = ((Number) p.get("id_solicitud")).intValue();
            jdbc.update("UPDATE solicitud_servicio SET aviso_limite = 1 WHERE id_solicitud = ?", idSol);
            avisar((Integer) p.get("id_proveedor"), "Responde pronto",
                    "Te quedan menos de 12 horas para responder la solicitud de «" + p.get("servicio") + "» del evento «" + p.get("evento")
                            + "». Si no respondes antes del " + diaHora(p.get("limite_respuesta")) + ", se rechazará automáticamente.", idSol);
        }

        // 2. Solicitudes que el proveedor no respondió a tiempo.
        List<Map<String, Object>> vencidas = jdbc.queryForList("""
                SELECT sl.id_solicitud, s.id_usuario AS id_proveedor, s.nombre AS servicio, e.id_usuario AS id_cliente, e.nombre AS evento
                FROM solicitud_servicio sl JOIN servicio s ON s.id_servicio = sl.id_servicio JOIN evento e ON e.id_evento = sl.id_evento
                WHERE sl.estado = 'PENDIENTE' AND sl.limite_respuesta IS NOT NULL AND sl.limite_respuesta <= NOW()
                """);
        for (Map<String, Object> v : vencidas) {
            Integer idSol = ((Number) v.get("id_solicitud")).intValue();
            jdbc.update("UPDATE solicitud_servicio SET estado='RECHAZADA', motivo=?, limite_respuesta=NULL WHERE id_solicitud=?",
                    "El proveedor no respondió dentro del plazo.", idSol);
            avisar((Integer) v.get("id_cliente"), "Solicitud sin respuesta",
                    "El proveedor no respondió a tiempo la solicitud de «" + v.get("servicio") + "» para tu evento «" + v.get("evento")
                            + "», así que se cerró. Puedes elegir otro proveedor; tus demás servicios siguen igual.", idSol);
            avisar((Integer) v.get("id_proveedor"), "Solicitud vencida",
                    "La solicitud de «" + v.get("servicio") + "» se rechazó automáticamente porque no la respondiste dentro del plazo.", idSol);
        }

        // 3. Cancelaciones sin respuesta: pasan al administrador.
        List<Map<String, Object>> cancelaciones = jdbc.queryForList("""
                SELECT sl.id_solicitud, s.id_usuario AS id_proveedor, s.nombre AS servicio, e.id_usuario AS id_cliente, e.nombre AS evento
                FROM solicitud_servicio sl JOIN servicio s ON s.id_servicio = sl.id_servicio JOIN evento e ON e.id_evento = sl.id_evento
                WHERE sl.cancelacion_estado = 'SOLICITADA' AND sl.cancelacion_limite IS NOT NULL AND sl.cancelacion_limite <= NOW()
                """);
        for (Map<String, Object> c : cancelaciones) {
            Integer idSol = ((Number) c.get("id_solicitud")).intValue();
            jdbc.update("UPDATE solicitud_servicio SET cancelacion_limite=NULL WHERE id_solicitud=?", idSol);
            String msg = "La cancelación de «" + c.get("servicio") + "» (evento «" + c.get("evento")
                    + "») no tuvo respuesta dentro del plazo. La resolverá el administrador.";
            avisar((Integer) c.get("id_cliente"), "Cancelación sin respuesta", msg, idSol);
            avisar((Integer) c.get("id_proveedor"), "Cancelación sin respuesta", msg, idSol);
            for (Integer admin : administradores()) avisar(admin, "Cancelación por resolver", msg, idSol);
        }

        // 4. Cambios de fecha sin respuesta: se mantiene la fecha original.
        List<Map<String, Object>> cambios = jdbc.queryForList("""
                SELECT sl.id_solicitud, s.id_usuario AS id_proveedor, s.nombre AS servicio, e.id_usuario AS id_cliente, sl.fecha_servicio
                FROM solicitud_servicio sl JOIN servicio s ON s.id_servicio = sl.id_servicio JOIN evento e ON e.id_evento = sl.id_evento
                WHERE sl.cambio_fecha_estado = 'SOLICITADO' AND sl.cambio_fecha_limite IS NOT NULL AND sl.cambio_fecha_limite <= NOW()
                """);
        for (Map<String, Object> c : cambios) {
            Integer idSol = ((Number) c.get("id_solicitud")).intValue();
            jdbc.update("UPDATE solicitud_servicio SET cambio_fecha_estado='RECHAZADO', cambio_fecha_respuesta=?, cambio_fecha_limite=NULL WHERE id_solicitud=?",
                    "El proveedor no respondió a tiempo; se mantiene la fecha original.", idSol);
            avisar((Integer) c.get("id_cliente"), "Cambio de fecha sin respuesta",
                    "El proveedor no respondió a tiempo el cambio de fecha de «" + c.get("servicio") + "». Se mantiene el " + dia(fechaDe(c.get("fecha_servicio"))) + ".", idSol);
            avisar((Integer) c.get("id_proveedor"), "Cambio de fecha vencido",
                    "El cambio de fecha de «" + c.get("servicio") + "» venció sin respuesta; se mantiene la fecha original.", idSol);
        }
    }


    @Transactional
    public void calificar(Integer id, Integer calificacion, String comentario, Authentication auth) {
        Usuario u = base.usuario(auth);
        Map<String, Object> s = cargar(id);

        if (!u.getId().equals(s.get("id_cliente"))) throw prohibido("Solo el cliente puede calificar");
        if (!"FINALIZADA".equals(s.get("estado"))) throw mal("Puedes calificar cuando el servicio finalice");
        if (calificacion == null || calificacion < 1 || calificacion > 5) throw mal("La calificación debe ser de 1 a 5");

        Integer ya = jdbc.queryForObject(
                "SELECT COUNT(*) FROM solicitud_servicio WHERE id_solicitud=? AND calificacion IS NOT NULL", Integer.class, id);
        if (ya != null && ya > 0) throw mal("Ya calificaste este servicio");

        String c = comentario == null || comentario.isBlank() ? null : comentario.trim().substring(0, Math.min(comentario.trim().length(), 500));
        jdbc.update("UPDATE solicitud_servicio SET calificacion=?, comentario=? WHERE id_solicitud=?", calificacion, c, id);
    }

    // ---------- proveedor / administrador: solicitudes recibidas ----------
    public List<Map<String, Object>> recibidas(Authentication auth) {
        Usuario u = base.usuario(auth);
        String rol = base.rol(u);
        if (!"PROVEEDOR".equals(rol) && !"ADMINISTRADOR".equals(rol)) throw prohibido("No autorizado");

        String sql = """
                SELECT sl.id_solicitud AS idSolicitud, sl.id_servicio AS idServicio, e.nombre AS evento, sl.fecha_servicio AS fechaServicio,
                       t.nombre_tipo AS categoria, s.nombre AS servicio, sl.cantidad,
                       (sl.cantidad * sl.precio_unitario) AS subtotal, sl.estado, sl.motivo,
                       sl.cancelacion_estado AS cancelacionEstado, sl.cancelacion_motivo AS cancelacionMotivo,
                       sl.limite_respuesta AS limiteRespuesta, sl.cancelacion_respuesta AS cancelacionRespuesta,
                       sl.cancelacion_limite AS cancelacionLimite, sl.cambio_fecha_estado AS cambioFechaEstado,
                       sl.cambio_fecha_nueva AS cambioFechaNueva, sl.cambio_fecha_motivo AS cambioFechaMotivo,
                       sl.cambio_fecha_respuesta AS cambioFechaRespuesta, sl.cambio_fecha_limite AS cambioFechaLimite,
                       (SELECT r2.nombre_rol FROM usuario u2 JOIN rol r2 ON r2.id_rol = u2.id_rol WHERE u2.id_usuario = sl.cancelacion_por) AS cancelacionPorRol,
                       (SELECT COALESCE(SUM(p.monto),0) FROM pago_servicio p WHERE p.id_solicitud = sl.id_solicitud AND p.estado = 'CONFIRMADO') AS pagado,
                       uc.nombre AS cliente
                FROM solicitud_servicio sl
                JOIN servicio s ON s.id_servicio = sl.id_servicio
                JOIN tipo_servicio t ON t.id_tipo = s.id_tipo
                JOIN evento e ON e.id_evento = sl.id_evento
                JOIN usuario uc ON uc.id_usuario = e.id_usuario
                """;
        List<Map<String, Object>> filas = "ADMINISTRADOR".equals(rol)
                ? jdbc.queryForList(sql + " ORDER BY sl.id_solicitud DESC")
                : jdbc.queryForList(sql + " WHERE s.id_usuario = ? ORDER BY sl.id_solicitud DESC", u.getId());
        for (Map<String, Object> f : filas) {
            f.put("codigo", codigo(f.get("idSolicitud")));
            f.put("saldo", ((BigDecimal) f.get("subtotal")).subtract((BigDecimal) f.get("pagado")).max(BigDecimal.ZERO));
            completar(f);
        }
        return filas;
    }

    // ---------- administrador: resumen para reportes ----------
    public Map<String, Object> resumen(Authentication auth) {
        Usuario u = base.usuario(auth);
        if (!"ADMINISTRADOR".equals(base.rol(u))) throw prohibido("Solo el administrador");

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("porEstado", jdbc.queryForList(
                "SELECT estado, COUNT(*) AS cantidad FROM solicitud_servicio GROUP BY estado"));
        r.put("porCategoria", jdbc.queryForList("""
                SELECT t.nombre_tipo AS categoria, COUNT(*) AS cantidad,
                       COALESCE(SUM(sl.cantidad * sl.precio_unitario),0) AS total
                FROM solicitud_servicio sl
                JOIN servicio s ON s.id_servicio = sl.id_servicio
                JOIN tipo_servicio t ON t.id_tipo = s.id_tipo
                WHERE sl.estado IN ('CONFIRMADA','EN_EJECUCION','FINALIZADA')
                GROUP BY t.nombre_tipo ORDER BY total DESC
                """));
        r.put("totalContratado", jdbc.queryForObject("""
                SELECT COALESCE(SUM(cantidad * precio_unitario),0) FROM solicitud_servicio
                WHERE estado IN ('CONFIRMADA','EN_EJECUCION','FINALIZADA')
                """, BigDecimal.class));
        return r;
    }
}
