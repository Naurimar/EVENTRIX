package eventrix_api.service;

import eventrix_api.model.Usuario;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/** Consultas de tesoreria (solo administrador): movimientos, comisiones y filtros de reportes. */
@Service
public class TesoreriaService {

    private final JdbcTemplate jdbc;
    private final ServicioProveedorService usuarios;
    private final MovimientoService movimientos;

    public TesoreriaService(JdbcTemplate jdbc, ServicioProveedorService usuarios, MovimientoService movimientos) {
        this.jdbc = jdbc;
        this.usuarios = usuarios;
        this.movimientos = movimientos;
    }

    private Usuario admin(Authentication a) {
        if (a == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Inicia sesión.");
        Usuario u = usuarios.usuario(a);
        if (!"ADMINISTRADOR".equals(usuarios.rol(u)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo el administrador puede usar Tesorería.");
        return u;
    }

    // ---------------------------------------------------------------- listados
    public List<Map<String, Object>> movimientos(String tipo, Integer proveedor, Integer cliente, Integer reserva, String desde, String hasta, Authentication a) {
        admin(a);
        StringBuilder w = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (tipo != null && tipo.matches("[A-Z_]{3,40}")) { w.append(" AND m.tipo = ?"); args.add(tipo); }
        if (proveedor != null) { w.append(" AND m.id_proveedor = ?"); args.add(proveedor); }
        if (cliente != null) { w.append(" AND m.id_cliente = ?"); args.add(cliente); }
        if (reserva != null) { w.append(" AND m.id_solicitud = ?"); args.add(reserva); }
        if (desde != null && !desde.isBlank()) { w.append(" AND DATE(m.creado_en) >= ?"); args.add(fecha(desde)); }
        if (hasta != null && !hasta.isBlank()) { w.append(" AND DATE(m.creado_en) <= ?"); args.add(fecha(hasta)); }
        return jdbc.queryForList("""
                SELECT m.id_movimiento AS id, m.creado_en AS fecha, m.tipo AS tipo, m.id_solicitud AS idSolicitud, m.id_pago_servicio AS idPago,
                       m.id_transferencia AS idTransferencia, uc.nombre AS cliente, up.nombre AS proveedor, m.monto AS monto,
                       m.detalle AS detalle, ua.nombre AS usuario
                FROM movimiento_financiero m
                LEFT JOIN usuario uc ON uc.id_usuario = m.id_cliente
                LEFT JOIN usuario up ON up.id_usuario = m.id_proveedor
                LEFT JOIN usuario ua ON ua.id_usuario = m.id_usuario
                """ + w + " ORDER BY m.creado_en DESC, m.id_movimiento DESC LIMIT 1000", args.toArray());
    }

    /** Comisiones de EVENTRIX (10 %) por reserva y proveedor. */
    public Map<String, Object> comisiones(Authentication a) {
        admin(a);
        List<Map<String, Object>> porProveedor = jdbc.queryForList("""
                SELECT l.id_proveedor AS idProveedor, up.nombre AS proveedor, COUNT(*) AS reservas,
                       COALESCE(SUM(l.total_recibido),0) AS recibido, COALESCE(SUM(l.comision_eventrix),0) AS comision,
                       COALESCE(SUM(l.valor_proveedor),0) AS proveedorValor, COALESCE(SUM(l.valor_transferido),0) AS transferido,
                       COALESCE(SUM(l.valor_proveedor - l.valor_transferido),0) AS pendiente
                FROM liquidacion_proveedor l JOIN usuario up ON up.id_usuario = l.id_proveedor
                GROUP BY l.id_proveedor, up.nombre ORDER BY comision DESC
                """);
        java.math.BigDecimal total = jdbc.queryForObject("SELECT COALESCE(SUM(comision_eventrix),0) FROM liquidacion_proveedor", java.math.BigDecimal.class);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("totalComision", total);
        r.put("proveedores", porProveedor);
        return r;
    }


    /** Listas para los filtros de reportes: proveedores (duenos de servicios) y clientes (duenos de eventos). */
    public Map<String, Object> actores(Authentication a) {
        admin(a);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("proveedores", jdbc.queryForList("SELECT DISTINCT u.id_usuario AS id, u.nombre AS nombre FROM usuario u JOIN servicio s ON s.id_usuario = u.id_usuario ORDER BY u.nombre"));
        r.put("clientes", jdbc.queryForList("SELECT DISTINCT u.id_usuario AS id, u.nombre AS nombre FROM usuario u JOIN evento e ON e.id_usuario = u.id_usuario ORDER BY u.nombre"));
        return r;
    }

    private java.time.LocalDate fecha(String v) {
        try { return java.time.LocalDate.parse(v.trim()); }
        catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fecha no válida (use AAAA-MM-DD)."); }
    }
}
