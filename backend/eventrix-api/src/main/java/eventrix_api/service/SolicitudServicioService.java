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
                      (id_evento, id_servicio, id_plantilla, cantidad, fecha_servicio, hora_inicio, precio_unitario, estado)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDIENTE')
                    """, idEvento, idServicio, idPlantilla, cantidad, ev.get("fecha"), ev.get("hora_inicio"), precioAplicado);
            Integer id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);

            Map<String, Object> r = new LinkedHashMap<>();
            r.put("idSolicitud", id);
            r.put("codigo", codigo(id));
            r.put("servicio", s.get("nombre"));
            r.put("estado", "PENDIENTE");
            creadas.add(r);

            avisar((Integer) s.get("id_usuario"), "Nueva solicitud de servicio",
                    "Tienes una solicitud para «" + s.get("nombre") + "» en el evento «" + ev.get("nombre") + "».", id);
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

        if ("CONFIRMADA".equals(estado)) {
            java.time.LocalDate dia = fechaDe(s.get("fecha_servicio"));
            Integer ocupado = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM solicitud_servicio
                    WHERE id_servicio = ? AND estado IN ('CONFIRMADA','EN_EJECUCION') AND id_solicitud <> ?
                      AND fecha_servicio = ?
                    """, Integer.class, s.get("id_servicio"), id, java.sql.Date.valueOf(dia));
            if (ocupado != null && ocupado > 0) throw mal("Ya aceptaste este servicio para ese día con otro cliente.");
        }

        String m = motivo == null || motivo.isBlank() ? null : motivo.trim().substring(0, Math.min(motivo.trim().length(), 300));
        jdbc.update("UPDATE solicitud_servicio SET estado=?, motivo=? WHERE id_solicitud=?", estado, m, id);
        if ("CONFIRMADA".equals(estado)) {
            // Al aceptar, el servicio se desactiva ese día (en espacios, también el anterior y el posterior).
            base.bloquearAlConfirmar(((Number) s.get("id_servicio")).intValue(), fechaDe(s.get("fecha_servicio")));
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
        String razon = motivo == null ? "" : motivo.trim();
        if (razon.length() < 10) throw mal("Cuéntanos la razón de la cancelación (mínimo 10 caracteres).");
        if (razon.length() > 300) razon = razon.substring(0, 300);
        jdbc.update("""
                UPDATE solicitud_servicio SET cancelacion_estado='SOLICITADA', cancelacion_motivo=?, cancelacion_por=?, cancelacion_en=NOW()
                WHERE id_solicitud=?
                """, razon, u.getId(), id);
        String quien = cliente ? "El cliente" : "El proveedor";
        Integer otro = cliente ? (Integer) s.get("id_proveedor") : (Integer) s.get("id_cliente");
        avisar(otro, "Solicitud de cancelación",
                quien + " pidió cancelar «" + s.get("servicio") + "». Puedes aceptar o rechazar la cancelación.", id);
        for (Integer admin : administradores()) {
            avisar(admin, "Cancelación por revisar",
                    quien + " pidió cancelar «" + s.get("servicio") + "» del evento «" + s.get("evento") + "». Razón: " + razon, id);
        }
    }

    /** Resuelve la cancelación: la aprueba el administrador o la otra parte; rechazarla deja la reserva como estaba. */
    @Transactional
    public void resolverCancelacion(Integer id, String accion, Authentication auth) {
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
        if (aprobar) {
            jdbc.update("""
                    UPDATE solicitud_servicio SET estado='CANCELADA', cancelacion_estado='APROBADA',
                           motivo=CONCAT('Cancelada: ', COALESCE(cancelacion_motivo,'')) WHERE id_solicitud=?
                    """, id);
        } else {
            jdbc.update("UPDATE solicitud_servicio SET cancelacion_estado='RECHAZADA' WHERE id_solicitud=?", id);
        }
        String resultado = aprobar ? "aprobada: la reserva fue cancelada y la fecha quedó libre" : "rechazada: la reserva sigue vigente";
        String msg = "La cancelación de «" + s.get("servicio") + "» fue " + resultado + ".";
        avisar((Integer) s.get("id_cliente"), "Cancelación " + (aprobar ? "aprobada" : "rechazada"), msg, id);
        avisar((Integer) s.get("id_proveedor"), "Cancelación " + (aprobar ? "aprobada" : "rechazada"), msg, id);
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
