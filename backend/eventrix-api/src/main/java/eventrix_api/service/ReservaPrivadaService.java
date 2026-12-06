package eventrix_api.service;

import eventrix_api.model.Usuario;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Funcionalidades privadas de una reserva (chat, visitas, fotos y videos privados,
 * coordinación). Se desbloquean únicamente cuando los pagos APROBADOS por el
 * administrador alcanzan el anticipo configurado por el proveedor.
 */
@Service
public class ReservaPrivadaService {

    private final JdbcTemplate jdbc;
    private final ServicioProveedorService usuarios;
    private final NotificacionService notificaciones;

    public ReservaPrivadaService(JdbcTemplate jdbc, ServicioProveedorService usuarios, NotificacionService notificaciones) {
        this.jdbc = jdbc;
        this.usuarios = usuarios;
        this.notificaciones = notificaciones;
    }

    private ResponseStatusException error(HttpStatus s, String m) { return new ResponseStatusException(s, m); }

    private Map<String, Object> reserva(int id) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT sl.id_solicitud, sl.estado, sl.cantidad * sl.precio_unitario AS subtotal,
                       sl.anticipo_completado, e.id_usuario AS id_cliente, s.id_usuario AS id_proveedor,
                       s.id_servicio, s.nombre AS servicio, s.anticipo_tipo, s.anticipo_valor
                FROM solicitud_servicio sl
                JOIN servicio s ON s.id_servicio = sl.id_servicio
                JOIN evento e ON e.id_evento = sl.id_evento
                WHERE sl.id_solicitud = ?
                """, id);
        if (rows.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Reserva no encontrada.");
        return rows.get(0);
    }

    private int entero(Object o) { return ((Number) o).intValue(); }

    /** Devuelve "ADMINISTRADOR", "CLIENTE" o "PROVEEDOR" según la relación del usuario con la reserva. */
    private String relacion(Map<String, Object> r, Usuario u) {
        if ("ADMINISTRADOR".equals(usuarios.rol(u))) return "ADMINISTRADOR";
        if (entero(r.get("id_cliente")) == u.getId()) return "CLIENTE";
        if (entero(r.get("id_proveedor")) == u.getId()) return "PROVEEDOR";
        throw error(HttpStatus.FORBIDDEN, "No tienes acceso a esta reserva.");
    }

    private BigDecimal pagadoAprobado(int idSolicitud) {
        BigDecimal v = jdbc.queryForObject(
                "SELECT COALESCE(SUM(monto),0) FROM pago_servicio WHERE id_solicitud=? AND estado='CONFIRMADO'",
                BigDecimal.class, idSolicitud);
        return v == null ? BigDecimal.ZERO : v;
    }

    private BigDecimal anticipoRequerido(Map<String, Object> r) {
        BigDecimal subtotal = (BigDecimal) r.get("subtotal");
        // Anticipo fijo para toda la plataforma (EVENTRIX_ANTICIPO_PCT, 50 % por defecto).
        BigDecimal req = subtotal.multiply(eventrix_api.config.Anticipo.TASA);
        return req.min(subtotal).setScale(2, RoundingMode.HALF_UP);
    }

    private void exigirDesbloqueo(Map<String, Object> r) {
        Object c = r.get("anticipo_completado");
        boolean ok = c != null && (c instanceof Boolean ? (Boolean) c : ((Number) c).intValue() == 1);
        if (!ok) throw error(HttpStatus.FORBIDDEN,
                "Esta función se habilita cuando se complete el anticipo pagado.");
    }

    // ------------------------------------------------------------------
    // Anticipo
    // ------------------------------------------------------------------
    public Map<String, Object> anticipo(int idSolicitud, Authentication auth) {
        Usuario u = usuarios.usuario(auth);
        Map<String, Object> r = reserva(idSolicitud);
        relacion(r, u);
        BigDecimal requerido = anticipoRequerido(r);
        BigDecimal pagado = pagadoAprobado(idSolicitud);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("idSolicitud", idSolicitud);
        out.put("tipo", "PORCENTAJE");
        out.put("valorConfigurado", eventrix_api.config.Anticipo.PORCENTAJE);
        out.put("anticipoRequerido", requerido);
        out.put("pagadoAprobado", pagado);
        out.put("faltaParaAnticipo", requerido.subtract(pagado).max(BigDecimal.ZERO));
        out.put("saldoPendiente", ((BigDecimal) r.get("subtotal")).subtract(pagado).max(BigDecimal.ZERO));
        out.put("completado", pagado.signum() > 0 && pagado.compareTo(requerido) >= 0);
        return out;
    }

    /**
     * Se invoca cuando el administrador aprueba un pago. Guarda el anticipo requerido
     * y, al completarse, desbloquea las funciones privadas y avisa a cliente y proveedor.
     */
    @Transactional
    public void recalcularAnticipo(int idSolicitud) {
        Map<String, Object> r = reserva(idSolicitud);
        BigDecimal requerido = anticipoRequerido(r);
        BigDecimal pagado = pagadoAprobado(idSolicitud);
        boolean completo = pagado.signum() > 0 && pagado.compareTo(requerido) >= 0;
        Object c = r.get("anticipo_completado");
        boolean yaCompleto = c != null && (c instanceof Boolean ? (Boolean) c : ((Number) c).intValue() == 1);
        jdbc.update("UPDATE solicitud_servicio SET anticipo_requerido=? WHERE id_solicitud=?", requerido, idSolicitud);
        if (completo && !yaCompleto) {
            jdbc.update("UPDATE solicitud_servicio SET anticipo_completado=1, anticipo_completado_en=NOW() WHERE id_solicitud=?", idSolicitud);
            String servicio = String.valueOf(r.get("servicio"));
            avisar(entero(r.get("id_cliente")), "Anticipo completado",
                    "Se completó el anticipo de «" + servicio + "». Ya puedes usar el chat, ver el material adicional y coordinar visitas.",
                    "ANTICIPO", idSolicitud, "SERVICIO");
            avisar(entero(r.get("id_proveedor")), "Anticipo completado",
                    "El cliente completó el anticipo de «" + servicio + "». Se habilitó el chat, el material privado y las visitas.",
                    "ANTICIPO", idSolicitud, "SERVICIO");
        }
    }

    // ------------------------------------------------------------------
    // Chat privado
    // ------------------------------------------------------------------
    public List<Map<String, Object>> mensajes(int idSolicitud, Authentication auth) {
        Usuario u = usuarios.usuario(auth);
        Map<String, Object> r = reserva(idSolicitud);
        String rel = relacion(r, u);
        if (!"ADMINISTRADOR".equals(rel)) exigirDesbloqueo(r);
        if (!"ADMINISTRADOR".equals(rel)) {
            jdbc.update("UPDATE mensaje_reserva SET leido=1 WHERE id_solicitud=? AND id_emisor<>?", idSolicitud, u.getId());
        }
        return jdbc.queryForList("""
                SELECT m.id_mensaje AS idMensaje, m.id_emisor AS idEmisor, u.nombre AS emisor,
                       m.texto, m.creado_en AS creadoEn, (m.id_emisor = ?) AS mio
                FROM mensaje_reserva m JOIN usuario u ON u.id_usuario = m.id_emisor
                WHERE m.id_solicitud = ? ORDER BY m.creado_en, m.id_mensaje
                """, u.getId(), idSolicitud);
    }

    @Transactional
    public Map<String, Object> enviarMensaje(int idSolicitud, String texto, Authentication auth) {
        Usuario u = usuarios.usuario(auth);
        Map<String, Object> r = reserva(idSolicitud);
        String rel = relacion(r, u);
        if ("ADMINISTRADOR".equals(rel))
            throw error(HttpStatus.FORBIDDEN, "El chat es privado entre cliente y proveedor.");
        exigirDesbloqueo(r);
        String limpio = texto == null ? "" : texto.trim();
        if (limpio.isEmpty()) throw error(HttpStatus.BAD_REQUEST, "Escribe un mensaje.");
        if (limpio.length() > 1000) throw error(HttpStatus.BAD_REQUEST, "El mensaje no puede superar 1000 caracteres.");
        jdbc.update("INSERT INTO mensaje_reserva(id_solicitud,id_emisor,texto) VALUES (?,?,?)", idSolicitud, u.getId(), limpio);
        int destino = "CLIENTE".equals(rel) ? entero(r.get("id_proveedor")) : entero(r.get("id_cliente"));
        avisar(destino, "Nuevo mensaje",
                "Tienes un mensaje nuevo sobre «" + r.get("servicio") + "».", "MENSAJE", idSolicitud, "SERVICIO");
        return Map.of("enviado", true);
    }

    // ------------------------------------------------------------------
    // Visitas (cliente y proveedor)
    // ------------------------------------------------------------------
    public List<Map<String, Object>> visitas(int idSolicitud, Authentication auth) {
        Usuario u = usuarios.usuario(auth);
        Map<String, Object> r = reserva(idSolicitud);
        String rel = relacion(r, u);
        if (!"ADMINISTRADOR".equals(rel)) exigirDesbloqueo(r);
        return jdbc.queryForList("""
                SELECT v.id_visita AS idVisita, v.fecha_hora AS fechaHora, v.nota, v.estado, v.motivo,
                       v.solicitada_por AS solicitadaPor, u.nombre AS solicitante, v.creado_en AS creadoEn,
                       (v.solicitada_por = ?) AS mia
                FROM visita_reserva v JOIN usuario u ON u.id_usuario = v.solicitada_por
                WHERE v.id_solicitud = ? ORDER BY v.fecha_hora DESC
                """, u.getId(), idSolicitud);
    }

    @Transactional
    public Map<String, Object> solicitarVisita(int idSolicitud, String fechaHora, String nota, Authentication auth) {
        Usuario u = usuarios.usuario(auth);
        Map<String, Object> r = reserva(idSolicitud);
        String rel = relacion(r, u);
        if (!"CLIENTE".equals(rel)) throw error(HttpStatus.FORBIDDEN, "Las visitas las solicita el cliente; el proveedor las acepta o propone otra fecha.");
        exigirDesbloqueo(r);
        LocalDateTime fecha;
        try { fecha = LocalDateTime.parse(fechaHora); }
        catch (Exception e) { throw error(HttpStatus.BAD_REQUEST, "La fecha y hora de la visita no son válidas."); }
        if (!fecha.isAfter(LocalDateTime.now())) throw error(HttpStatus.BAD_REQUEST, "La visita debe programarse en una fecha futura.");
        String n = nota == null ? null : nota.trim();
        if (n != null && n.length() > 300) throw error(HttpStatus.BAD_REQUEST, "La nota no puede superar 300 caracteres.");
        jdbc.update("INSERT INTO visita_reserva(id_solicitud,solicitada_por,fecha_hora,nota) VALUES (?,?,?,?)",
                idSolicitud, u.getId(), fecha, (n == null || n.isEmpty()) ? null : n);
        int destino = "CLIENTE".equals(rel) ? entero(r.get("id_proveedor")) : entero(r.get("id_cliente"));
        avisar(destino, "Visita solicitada",
                "Hay una nueva visita propuesta para «" + r.get("servicio") + "». Revísala y confírmala o recházala.",
                "VISITA", idSolicitud, "SERVICIO");
        return Map.of("creada", true);
    }

    /** El proveedor no puede en la fecha pedida: propone otra y el cliente debe aceptarla o rechazarla. */
    @Transactional
    public Map<String, Object> reprogramarVisita(long idVisita, String fechaHora, String nota, Authentication auth) {
        Usuario u = usuarios.usuario(auth);
        List<Map<String, Object>> v = jdbc.queryForList(
                "SELECT id_solicitud, estado FROM visita_reserva WHERE id_visita=?", idVisita);
        if (v.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Visita no encontrada.");
        int idSolicitud = entero(v.get(0).get("id_solicitud"));
        Map<String, Object> r = reserva(idSolicitud);
        if (!"PROVEEDOR".equals(relacion(r, u))) throw error(HttpStatus.FORBIDDEN, "Solo el proveedor propone otra fecha.");
        if (!"SOLICITADA".equals(String.valueOf(v.get(0).get("estado"))))
            throw error(HttpStatus.CONFLICT, "Solo se puede proponer otra fecha en una visita pendiente.");
        LocalDateTime fecha;
        try { fecha = LocalDateTime.parse(fechaHora); }
        catch (Exception e) { throw error(HttpStatus.BAD_REQUEST, "La fecha y hora no son válidas."); }
        if (!fecha.isAfter(LocalDateTime.now())) throw error(HttpStatus.BAD_REQUEST, "La nueva fecha debe ser futura.");
        String n = nota == null ? null : nota.trim();
        if (n != null && n.length() > 300) throw error(HttpStatus.BAD_REQUEST, "La nota no puede superar 300 caracteres.");
        jdbc.update("UPDATE visita_reserva SET fecha_hora=?, solicitada_por=?, nota=?, motivo=NULL, estado='SOLICITADA' WHERE id_visita=?",
                fecha, u.getId(), (n == null || n.isEmpty()) ? null : n, idVisita);
        avisar(entero(r.get("id_cliente")), "Otra fecha para la visita",
                "El proveedor de «" + r.get("servicio") + "» propone otra fecha para la visita. Acéptala o recházala.",
                "VISITA", idSolicitud, "SERVICIO");
        return Map.of("idVisita", idVisita, "estado", "SOLICITADA");
    }

    /** estado: CONFIRMADA / RECHAZADA (la otra parte) o REALIZADA / CANCELADA (cualquiera de las dos). */
    @Transactional
    public Map<String, Object> responderVisita(long idVisita, String estado, String motivo, Authentication auth) {
        Usuario u = usuarios.usuario(auth);
        List<Map<String, Object>> v = jdbc.queryForList(
                "SELECT id_solicitud, solicitada_por, estado FROM visita_reserva WHERE id_visita=?", idVisita);
        if (v.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Visita no encontrada.");
        int idSolicitud = entero(v.get(0).get("id_solicitud"));
        Map<String, Object> r = reserva(idSolicitud);
        String rel = relacion(r, u);
        if ("ADMINISTRADOR".equals(rel)) throw error(HttpStatus.FORBIDDEN, "Las visitas las gestionan cliente y proveedor.");
        String nuevo = estado == null ? "" : estado.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("CONFIRMADA", "RECHAZADA", "REALIZADA", "CANCELADA").contains(nuevo))
            throw error(HttpStatus.BAD_REQUEST, "Estado de visita no válido.");
        String actual = String.valueOf(v.get(0).get("estado"));
        boolean esSolicitante = entero(v.get(0).get("solicitada_por")) == u.getId();
        if (Set.of("CONFIRMADA", "RECHAZADA").contains(nuevo)) {
            if (esSolicitante) throw error(HttpStatus.FORBIDDEN, "La otra parte debe responder la solicitud.");
            if (!"SOLICITADA".equals(actual)) throw error(HttpStatus.CONFLICT, "Esta visita ya fue respondida.");
        } else if (nuevo.equals("REALIZADA") && !"CONFIRMADA".equals(actual)) {
            throw error(HttpStatus.CONFLICT, "Solo una visita confirmada puede marcarse como realizada.");
        } else if (Set.of("REALIZADA", "CANCELADA").contains(actual)
                || (nuevo.equals("CANCELADA") && "RECHAZADA".equals(actual))) {
            throw error(HttpStatus.CONFLICT, "Esta visita ya está cerrada.");
        }
        String m = motivo == null ? null : motivo.trim();
        if (m != null && m.length() > 300) throw error(HttpStatus.BAD_REQUEST, "El motivo no puede superar 300 caracteres.");
        jdbc.update("UPDATE visita_reserva SET estado=?, motivo=? WHERE id_visita=?",
                nuevo, (m == null || m.isEmpty()) ? null : m, idVisita);
        int destino = "CLIENTE".equals(rel) ? entero(r.get("id_proveedor")) : entero(r.get("id_cliente"));
        avisar(destino, "Visita " + nuevo.toLowerCase(Locale.ROOT),
                "Una visita de «" + r.get("servicio") + "» cambió a " + nuevo.toLowerCase(Locale.ROOT) + ".",
                "VISITA", idSolicitud, "SERVICIO");
        return Map.of("idVisita", idVisita, "estado", nuevo);
    }

    // ------------------------------------------------------------------
    // Fotos y videos adicionales (privados) de un servicio
    // ------------------------------------------------------------------
    /** Fotos y videos del servicio: visibles para cualquier usuario autenticado, haya pagado o no. */
    public List<Map<String, Object>> media(int idServicio, Authentication auth) {
        usuarios.usuario(auth);
        List<Integer> duenos = jdbc.queryForList("SELECT id_usuario FROM servicio WHERE id_servicio=?", Integer.class, idServicio);
        if (duenos.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Servicio no encontrado.");
        return jdbc.queryForList("""
                SELECT id_media AS idMedia, tipo, url, descripcion, 0 AS privado FROM servicio_media
                WHERE id_servicio = ? ORDER BY id_media
                """, idServicio);
    }

    @Transactional
    public Map<String, Object> agregarMedia(int idServicio, Map<String, Object> d, Authentication auth) {
        Usuario u = usuarios.usuario(auth);
        List<Integer> duenos = jdbc.queryForList("SELECT id_usuario FROM servicio WHERE id_servicio=?", Integer.class, idServicio);
        if (duenos.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Servicio no encontrado.");
        if (!duenos.get(0).equals(u.getId())) throw error(HttpStatus.FORBIDDEN, "Solo el proveedor dueño del servicio puede publicar material.");
        String tipo = String.valueOf(d.getOrDefault("tipo", "FOTO")).trim().toUpperCase(Locale.ROOT);
        if (!tipo.equals("FOTO") && !tipo.equals("VIDEO")) throw error(HttpStatus.BAD_REQUEST, "El tipo debe ser FOTO o VIDEO.");
        String url = String.valueOf(d.getOrDefault("url", "")).trim();
        if (url.isEmpty() || url.length() > 500
                || !(url.startsWith(ImagenServicioService.RUTA_PUBLICA) || url.startsWith("https://")))
            throw error(HttpStatus.BAD_REQUEST, "La dirección del archivo no es válida (debe iniciar con https://).");
        String desc = d.get("descripcion") == null ? null : String.valueOf(d.get("descripcion")).trim();
        if (desc != null && desc.length() > 200) throw error(HttpStatus.BAD_REQUEST, "La descripción no puede superar 200 caracteres.");
        // El material siempre es público: el cliente necesita ver los espacios antes de pagar.
        jdbc.update("INSERT INTO servicio_media(id_servicio,tipo,url,descripcion,privado) VALUES (?,?,?,?,0)",
                idServicio, tipo, url, (desc == null || desc.isEmpty()) ? null : desc);
        return Map.of("creado", true);
    }

    @Transactional
    public void eliminarMedia(int idMedia, Authentication auth) {
        Usuario u = usuarios.usuario(auth);
        List<Integer> duenos = jdbc.queryForList("""
                SELECT s.id_usuario FROM servicio_media m JOIN servicio s ON s.id_servicio = m.id_servicio
                WHERE m.id_media = ?
                """, Integer.class, idMedia);
        if (duenos.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Archivo no encontrado.");
        if (!duenos.get(0).equals(u.getId())) throw error(HttpStatus.FORBIDDEN, "Este archivo no es tuyo.");
        jdbc.update("DELETE FROM servicio_media WHERE id_media=?", idMedia);
    }

    /** Una notificación nunca debe impedir la operación principal. */
    private void avisar(Integer idUsuario, String titulo, String mensaje, String tipo, Integer referenciaId, String referenciaTipo) {
        try {
            notificaciones.crear(idUsuario, titulo, mensaje, tipo, referenciaId, referenciaTipo);
        } catch (Exception e) {
            System.err.println("No se pudo crear la notificación: " + e.getMessage());
        }
    }
}
