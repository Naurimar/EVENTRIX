package eventrix_api.service;

import eventrix_api.model.Usuario;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Cinco reportes financieros (solo administrador):
 *   general | liquidaciones | facturacion | transferencias (distribucion a proveedores) | movimientos
 * Todos admiten filtros por fechas, proveedor, cliente, reserva, factura y estado.
 */
@Service
public class ReporteFinancieroService {

    public record Filtros(LocalDate desde, LocalDate hasta, Integer proveedor, Integer cliente,
                          Integer reserva, String factura, String estado) { }

    public record Tabla(String titulo, List<String> columnas, List<List<Object>> filas, List<String[]> resumen) { }

    public static final List<String> TIPOS = List.of("general", "liquidaciones", "facturacion", "transferencias", "movimientos");

    private final JdbcTemplate jdbc;
    private final ServicioProveedorService usuarios;

    public ReporteFinancieroService(JdbcTemplate jdbc, ServicioProveedorService usuarios) {
        this.jdbc = jdbc;
        this.usuarios = usuarios;
    }

    // ------------------------------------------------------------------ utilidades
    private ResponseStatusException mal(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }

    private void exigirAdmin(Authentication a) {
        if (a == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Inicia sesión.");
        Usuario u = usuarios.usuario(a);
        if (!"ADMINISTRADOR".equals(usuarios.rol(u)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo el administrador puede consultar los reportes financieros.");
    }

    public Filtros filtros(String desde, String hasta, String proveedor, String cliente, String reserva, String factura, String estado) {
        LocalDate d = fecha(desde, "La fecha inicial"), h = fecha(hasta, "La fecha final");
        if (d != null && h != null && d.isAfter(h)) throw mal("La fecha inicial no puede ser posterior a la final.");
        Integer idFactura = null;
        String f = factura == null ? "" : factura.trim();
        if (!f.isEmpty()) {
            String dig = f.replaceAll("\\D", "");
            if (dig.isEmpty() || dig.length() > 9) throw mal("El número de factura no es válido.");
            idFactura = Integer.parseInt(dig);
        }
        Integer reservaId = entero(reserva, "La reserva");
        if (idFactura != null && reservaId != null && !idFactura.equals(reservaId))
            throw mal("La factura y la reserva indicadas no coinciden.");
        String est = estado == null ? null : estado.trim().toUpperCase(Locale.ROOT);
        if (est != null && (est.isEmpty() || est.length() > 30 || !est.matches("[A-Z_]+"))) est = null;
        return new Filtros(d, h, entero(proveedor, "El proveedor"), entero(cliente, "El cliente"),
                idFactura != null ? idFactura : reservaId, f.isEmpty() ? null : f, est);
    }

    private LocalDate fecha(String v, String campo) {
        if (v == null || v.isBlank()) return null;
        try { return LocalDate.parse(v.trim()); }
        catch (DateTimeParseException e) { throw mal(campo + " no es válida (use AAAA-MM-DD)."); }
    }

    private Integer entero(String v, String campo) {
        if (v == null || v.isBlank()) return null;
        if (!v.trim().matches("\\d{1,9}")) throw mal(campo + " no es válido.");
        return Integer.valueOf(v.trim());
    }

    /** Constructor de condiciones WHERE con parametros. */
    private static final class Donde {
        final StringBuilder sql = new StringBuilder(" WHERE 1=1");
        final List<Object> args = new ArrayList<>();
        Donde y(String cond, Object... a) { sql.append(" AND ").append(cond); args.addAll(Arrays.asList(a)); return this; }
    }

    private static Object norm(Object o) {
        if (o instanceof Timestamp t) return t.toLocalDateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        if (o instanceof java.sql.Date d) return d.toString();
        if (o instanceof java.time.LocalDateTime t) return t.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        return o;
    }

    private List<List<Object>> filas(List<Map<String, Object>> rows, String... claves) {
        List<List<Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            List<Object> f = new ArrayList<>();
            for (String k : claves) f.add(norm(r.get(k)));
            out.add(f);
        }
        return out;
    }

    private static String fmt(BigDecimal v) { return (v == null ? BigDecimal.ZERO : v).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString(); }
    private static BigDecimal bd(Object o) { return o instanceof BigDecimal b ? b : o == null ? BigDecimal.ZERO : new BigDecimal(o.toString()); }

    private static String filtrosTexto(Filtros f) {
        List<String> p = new ArrayList<>();
        if (f.desde() != null) p.add("desde " + f.desde());
        if (f.hasta() != null) p.add("hasta " + f.hasta());
        if (f.proveedor() != null) p.add("proveedor #" + f.proveedor());
        if (f.cliente() != null) p.add("cliente #" + f.cliente());
        if (f.reserva() != null) p.add("reserva #" + f.reserva());
        if (f.factura() != null) p.add("factura " + f.factura());
        if (f.estado() != null) p.add("estado " + f.estado());
        return p.isEmpty() ? "Sin filtros" : String.join(", ", p);
    }

    // ------------------------------------------------------------------ entrada
    public Tabla generar(String tipo, Filtros f, Authentication a) {
        exigirAdmin(a);
        String t = tipo == null ? "" : tipo.trim().toLowerCase(Locale.ROOT);
        return switch (t) {
            case "general" -> general(f);
            case "liquidaciones" -> liquidaciones(f);
            case "facturacion" -> facturacion(f);
            case "transferencias" -> transferencias(f);
            case "movimientos" -> movimientos(f);
            default -> throw mal("Tipo de reporte no válido. Use: " + String.join(", ", TIPOS) + ".");
        };
    }

    // ------------------------------------------------------------------ 1. general
    private static final String JOIN_PAGO = """
            FROM pago_servicio p
            JOIN solicitud_servicio sl ON sl.id_solicitud = p.id_solicitud
            JOIN servicio sv ON sv.id_servicio = sl.id_servicio
            JOIN evento e ON e.id_evento = sl.id_evento
            """;

    private Tabla general(Filtros f) {
        Donde w = new Donde().y("p.estado = 'CONFIRMADO'");
        if (f.desde() != null) w.y("DATE(p.fecha_confirmacion) >= ?", f.desde());
        if (f.hasta() != null) w.y("DATE(p.fecha_confirmacion) <= ?", f.hasta());
        if (f.proveedor() != null) w.y("sv.id_usuario = ?", f.proveedor());
        if (f.cliente() != null) w.y("e.id_usuario = ?", f.cliente());
        if (f.reserva() != null) w.y("sl.id_solicitud = ?", f.reserva());
        List<Map<String, Object>> pagos = jdbc.queryForList("""
                SELECT DATE_FORMAT(p.fecha_confirmacion, '%Y-%m') AS mes, COUNT(*) AS cantidad,
                       COALESCE(SUM(p.monto),0) AS recibido, COALESCE(SUM(p.comision),0) AS comision,
                       COALESCE(SUM(p.neto_proveedor),0) AS proveedores
                """ + JOIN_PAGO + w.sql + " GROUP BY mes ORDER BY mes", w.args.toArray());

        List<List<Object>> filas = new ArrayList<>();
        BigDecimal tRec = BigDecimal.ZERO, tCom = BigDecimal.ZERO, tProv = BigDecimal.ZERO;
        long nPagos = 0;
        for (Map<String, Object> r : pagos) {
            BigDecimal rec = bd(r.get("recibido")), com = bd(r.get("comision")), prov = bd(r.get("proveedores"));
            long n = ((Number) r.get("cantidad")).longValue();
            filas.add(new ArrayList<>(List.of(String.valueOf(r.get("mes")), n, rec, com, prov)));
            tRec = tRec.add(rec); tCom = tCom.add(com); tProv = tProv.add(prov); nPagos += n;
        }

        Donde wl = new Donde();
        if (f.proveedor() != null) wl.y("l.id_proveedor = ?", f.proveedor());
        if (f.reserva() != null) wl.y("l.id_solicitud = ?", f.reserva());
        BigDecimal pendiente = jdbc.queryForObject("SELECT COALESCE(SUM(l.valor_proveedor - l.valor_transferido),0) FROM liquidacion_proveedor l" + wl.sql, BigDecimal.class, wl.args.toArray());
        Integer enProceso = jdbc.queryForObject("SELECT COUNT(*) FROM pago_servicio WHERE estado = 'PENDIENTE' AND (expira_en IS NULL OR expira_en > NOW())", Integer.class);
        Integer noCompletados = jdbc.queryForObject("SELECT COUNT(*) FROM pago_servicio WHERE estado = 'RECHAZADO'", Integer.class);

        List<String[]> resumen = new ArrayList<>();
        resumen.add(new String[]{"Filtros", filtrosTexto(f)});
        resumen.add(new String[]{"Pagos aprobados (cantidad)", String.valueOf(nPagos)});
        resumen.add(new String[]{"Total recibido y aprobado", fmt(tRec)});
        resumen.add(new String[]{"Comisión EVENTRIX (" + eventrix_api.config.Comision.TEXTO + " %)", fmt(tCom)});
        resumen.add(new String[]{"Corresponde a proveedores (" + eventrix_api.config.Comision.NETO_TEXTO + " %)", fmt(tProv)});
        resumen.add(new String[]{"Distribuido a proveedores (automático)", fmt(tProv)});
        resumen.add(new String[]{"Pendiente por distribuir", fmt(pendiente)});
        resumen.add(new String[]{"Pagos en proceso", String.valueOf(enProceso)});
        resumen.add(new String[]{"Pagos no completados", String.valueOf(noCompletados)});
        return new Tabla("Reporte general financiero",
                List.of("Mes", "Pagos aprobados", "Recibido", "Comisión EVENTRIX", "Proveedores (" + eventrix_api.config.Comision.NETO_TEXTO + " %)"), filas, resumen);
    }

    // ------------------------------------------------------------------ 2. liquidaciones
    private Tabla liquidaciones(Filtros f) {
        Donde w = new Donde();
        if (f.desde() != null) w.y("DATE(l.creado_en) >= ?", f.desde());
        if (f.hasta() != null) w.y("DATE(l.creado_en) <= ?", f.hasta());
        if (f.proveedor() != null) w.y("l.id_proveedor = ?", f.proveedor());
        if (f.cliente() != null) w.y("e.id_usuario = ?", f.cliente());
        if (f.reserva() != null) w.y("l.id_solicitud = ?", f.reserva());
        if (f.estado() != null) w.y("l.estado = ?", f.estado());
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT l.id_liquidacion AS id, up.nombre AS proveedor, l.id_solicitud AS reserva, sv.nombre AS servicio,
                       uc.nombre AS cliente, l.total_recibido AS recibido, l.comision_eventrix AS comision,
                       l.valor_proveedor AS proveedorValor, l.valor_transferido AS transferido,
                       (l.valor_proveedor - l.valor_transferido) AS pendiente, l.estado AS estado, l.creado_en AS fecha
                FROM liquidacion_proveedor l
                JOIN usuario up ON up.id_usuario = l.id_proveedor
                JOIN solicitud_servicio sl ON sl.id_solicitud = l.id_solicitud
                JOIN servicio sv ON sv.id_servicio = sl.id_servicio
                JOIN evento e ON e.id_evento = sl.id_evento
                JOIN usuario uc ON uc.id_usuario = e.id_usuario
                """ + w.sql + " ORDER BY l.creado_en DESC", w.args.toArray());
        BigDecimal rec = BigDecimal.ZERO, com = BigDecimal.ZERO, prov = BigDecimal.ZERO, trf = BigDecimal.ZERO, pen = BigDecimal.ZERO;
        for (Map<String, Object> r : rows) {
            rec = rec.add(bd(r.get("recibido"))); com = com.add(bd(r.get("comision"))); prov = prov.add(bd(r.get("proveedorValor")));
            trf = trf.add(bd(r.get("transferido"))); pen = pen.add(bd(r.get("pendiente")));
        }
        List<String[]> resumen = List.of(
                new String[]{"Filtros", filtrosTexto(f)}, new String[]{"Liquidaciones", String.valueOf(rows.size())},
                new String[]{"Total recibido", fmt(rec)}, new String[]{"Comisión EVENTRIX", fmt(com)},
                new String[]{"Corresponde a proveedores", fmt(prov)}, new String[]{"Transferido", fmt(trf)},
                new String[]{"Pendiente por distribuir", fmt(pen)});
        return new Tabla("Reporte de liquidaciones por proveedor",
                List.of("Liquidación", "Proveedor", "Reserva", "Servicio", "Cliente", "Recibido", "Comisión " + eventrix_api.config.Comision.TEXTO + " %", "Proveedor " + eventrix_api.config.Comision.NETO_TEXTO + " %", "Transferido", "Pendiente", "Estado", "Fecha"),
                filas(rows, "id", "proveedor", "reserva", "servicio", "cliente", "recibido", "comision", "proveedorValor", "transferido", "pendiente", "estado", "fecha"),
                resumen);
    }

    // ------------------------------------------------------------------ 3. facturacion y pagos
    private Tabla facturacion(Filtros f) {
        Donde w = new Donde();
        if (f.desde() != null) w.y("DATE(p.fecha_creacion) >= ?", f.desde());
        if (f.hasta() != null) w.y("DATE(p.fecha_creacion) <= ?", f.hasta());
        if (f.proveedor() != null) w.y("sv.id_usuario = ?", f.proveedor());
        if (f.cliente() != null) w.y("e.id_usuario = ?", f.cliente());
        if (f.reserva() != null) w.y("sl.id_solicitud = ?", f.reserva());
        if (f.estado() != null) w.y("p.estado = ?", f.estado());
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT p.id_pago_servicio AS pago, CONCAT('FAC-', LPAD(sl.id_solicitud, 6, '0')) AS factura, p.fecha_creacion AS fecha,
                       uc.nombre AS cliente, up.nombre AS proveedor, sv.nombre AS servicio,
                       (sl.cantidad * sl.precio_unitario) AS valorReserva, p.monto AS monto, p.estado AS estado,
                       p.referencia AS referencia, p.comision AS comision, p.neto_proveedor AS neto
                """ + JOIN_PAGO + """
                JOIN usuario uc ON uc.id_usuario = e.id_usuario
                JOIN usuario up ON up.id_usuario = sv.id_usuario
                """ + w.sql + " ORDER BY p.fecha_creacion DESC", w.args.toArray());
        BigDecimal aprobado = BigDecimal.ZERO, revision = BigDecimal.ZERO, rechazado = BigDecimal.ZERO;
        for (Map<String, Object> r : rows) {
            String est = String.valueOf(r.get("estado")); BigDecimal m = bd(r.get("monto"));
            if ("CONFIRMADO".equals(est)) aprobado = aprobado.add(m); else if ("PENDIENTE".equals(est)) revision = revision.add(m); else rechazado = rechazado.add(m);
        }
        List<String[]> resumen = List.of(
                new String[]{"Filtros", filtrosTexto(f)}, new String[]{"Pagos listados", String.valueOf(rows.size())},
                new String[]{"Aprobado", fmt(aprobado)}, new String[]{"En revisión", fmt(revision)}, new String[]{"Rechazado", fmt(rechazado)});
        return new Tabla("Reporte de facturación y pagos",
                List.of("Pago", "Factura", "Fecha", "Cliente", "Proveedor", "Servicio", "Valor de la reserva", "Monto del pago", "Estado", "Referencia", "Comisión", "Neto proveedor"),
                filas(rows, "pago", "factura", "fecha", "cliente", "proveedor", "servicio", "valorReserva", "monto", "estado", "referencia", "comision", "neto"),
                resumen);
    }

    // ------------------------------------------------------------------ 4. distribucion a proveedores
    private Tabla transferencias(Filtros f) {
        Donde w = new Donde().y("p.estado = 'CONFIRMADO'");
        if (f.desde() != null) w.y("DATE(p.fecha_confirmacion) >= ?", f.desde());
        if (f.hasta() != null) w.y("DATE(p.fecha_confirmacion) <= ?", f.hasta());
        if (f.proveedor() != null) w.y("sv.id_usuario = ?", f.proveedor());
        if (f.cliente() != null) w.y("e.id_usuario = ?", f.cliente());
        if (f.reserva() != null) w.y("sl.id_solicitud = ?", f.reserva());
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT p.id_pago_servicio AS id, p.fecha_confirmacion AS fecha, up.nombre AS proveedor, sl.id_solicitud AS reserva,
                       sv.nombre AS servicio, uc.nombre AS cliente, p.monto AS cobrado, p.comision AS comision,
                       p.neto_proveedor AS enviado, p.stripe_payment_intent AS referencia
                """ + JOIN_PAGO + """
                JOIN usuario uc ON uc.id_usuario = e.id_usuario
                JOIN usuario up ON up.id_usuario = sv.id_usuario
                """ + w.sql + " ORDER BY p.fecha_confirmacion DESC", w.args.toArray());
        BigDecimal cobrado = BigDecimal.ZERO, com = BigDecimal.ZERO, enviado = BigDecimal.ZERO;
        for (Map<String, Object> r : rows) { cobrado = cobrado.add(bd(r.get("cobrado"))); com = com.add(bd(r.get("comision"))); enviado = enviado.add(bd(r.get("enviado"))); }
        List<String[]> resumen = List.of(
                new String[]{"Filtros", filtrosTexto(f)}, new String[]{"Pagos distribuidos", String.valueOf(rows.size())},
                new String[]{"Total cobrado", fmt(cobrado)}, new String[]{"Comisión EVENTRIX (" + eventrix_api.config.Comision.TEXTO + " %)", fmt(com)},
                new String[]{"Enviado a proveedores (" + eventrix_api.config.Comision.NETO_TEXTO + " %)", fmt(enviado)});
        return new Tabla("Reporte de distribución a proveedores",
                List.of("Pago", "Fecha", "Proveedor", "Reserva", "Servicio", "Cliente", "Cobrado", "Comisión " + eventrix_api.config.Comision.TEXTO + " %", "Enviado al proveedor " + eventrix_api.config.Comision.NETO_TEXTO + " %", "Referencia de la pasarela"),
                filas(rows, "id", "fecha", "proveedor", "reserva", "servicio", "cliente", "cobrado", "comision", "enviado", "referencia"),
                resumen);
    }

    // ------------------------------------------------------------------ 5. movimientos y auditoria
    private Tabla movimientos(Filtros f) {
        Donde w = new Donde();
        if (f.desde() != null) w.y("DATE(m.creado_en) >= ?", f.desde());
        if (f.hasta() != null) w.y("DATE(m.creado_en) <= ?", f.hasta());
        if (f.proveedor() != null) w.y("m.id_proveedor = ?", f.proveedor());
        if (f.cliente() != null) w.y("m.id_cliente = ?", f.cliente());
        if (f.reserva() != null) w.y("m.id_solicitud = ?", f.reserva());
        if (f.estado() != null) w.y("m.tipo = ?", f.estado());
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT m.id_movimiento AS id, m.creado_en AS fecha, m.tipo AS tipo, m.id_solicitud AS reserva,
                       m.id_pago_servicio AS pago, m.id_transferencia AS transferencia, uc.nombre AS cliente,
                       up.nombre AS proveedor, m.monto AS monto, m.detalle AS detalle, ua.nombre AS usuario
                FROM movimiento_financiero m
                LEFT JOIN usuario uc ON uc.id_usuario = m.id_cliente
                LEFT JOIN usuario up ON up.id_usuario = m.id_proveedor
                LEFT JOIN usuario ua ON ua.id_usuario = m.id_usuario
                """ + w.sql + " ORDER BY m.creado_en DESC, m.id_movimiento DESC LIMIT 5000", w.args.toArray());
        List<String[]> resumen = List.of(
                new String[]{"Filtros", filtrosTexto(f)}, new String[]{"Movimientos", String.valueOf(rows.size())},
                new String[]{"Nota", "Historial de solo lectura: cada operación financiera deja un registro que no se edita."});
        return new Tabla("Reporte de movimientos y auditoría",
                List.of("N°", "Fecha", "Tipo", "Reserva", "Pago", "Transferencia", "Cliente", "Proveedor", "Monto", "Detalle", "Realizado por"),
                filas(rows, "id", "fecha", "tipo", "reserva", "pago", "transferencia", "cliente", "proveedor", "monto", "detalle", "usuario"),
                resumen);
    }

    // ------------------------------------------------------------------ exportaciones
    public byte[] excel(Tabla t) {
        return XlsxWriter.escribir(t.titulo(), t.titulo(), t.resumen(), t.columnas(), t.filas());
    }

    public byte[] pdf(Tabla t) {
        return TablaPdf.generar(t.titulo(), t.resumen(), t.columnas(), t.filas());
    }
}
