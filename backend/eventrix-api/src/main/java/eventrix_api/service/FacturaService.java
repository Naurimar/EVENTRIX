package eventrix_api.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Comprobantes de pago por correo.
 *  - Cliente: comprobante del pago (sin la comisión de la plataforma).
 *  - Proveedor y administrador: el mismo comprobante + el desglose de la comisión.
 * NOTA: es un comprobante de pago de EVENTRIX, no una factura electrónica de venta DIAN.
 */
@Service
public class FacturaService {

    private final JdbcTemplate jdbc;
    private final EmailNotificacionService email;

    public FacturaService(JdbcTemplate jdbc, EmailNotificacionService email) {
        this.jdbc = jdbc;
        this.email = email;
    }

    private static String cop(BigDecimal v) {
        NumberFormat f = NumberFormat.getCurrencyInstance(new Locale("es", "CO"));
        f.setMaximumFractionDigits(0);
        return f.format(v == null ? BigDecimal.ZERO : v);
    }

    private static String esc(Object o) {
        String s = o == null ? "" : String.valueOf(o);
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /** Comprobantes del pago de un servicio: cliente sin comisión; proveedor y administrador con el desglose de la comisión. */
    public void enviarComprobantesServicio(Integer idPagoServicio) { enviarComprobantesServicio(idPagoServicio, true); }

    /** Con {@code incluirCliente=false} (pago grupal) el cliente recibe un único comprobante aparte con todos los servicios. */
    public void enviarComprobantesServicio(Integer idPagoServicio, boolean incluirCliente) {
        try {
            List<Map<String, Object>> filas = jdbc.queryForList("""
                    SELECT ps.monto, ps.referencia, ps.comision, ps.neto_proveedor, sl.id_solicitud,
                           (sl.cantidad * sl.precio_unitario) AS total_servicio,
                           s.nombre AS servicio, t.nombre_tipo AS categoria,
                           e.nombre AS evento, e.fecha AS fecha_evento,
                           uc.nombre AS cliente, uc.correo AS correo_cliente, up.correo AS correo_proveedor,
                           COALESCE(NULLIF(pp.razon_social,''), pp.nombre_completo, up.nombre) AS proveedor,
                           (SELECT COALESCE(SUM(x.monto),0) FROM pago_servicio x
                             WHERE x.id_solicitud = sl.id_solicitud AND x.estado = 'CONFIRMADO') AS pagado,
                           (SELECT COUNT(*) FROM pago_servicio y
                             WHERE y.id_solicitud = sl.id_solicitud AND y.estado = 'CONFIRMADO' AND y.id_pago_servicio < ps.id_pago_servicio) AS pagos_previos
                    FROM pago_servicio ps
                    JOIN solicitud_servicio sl ON sl.id_solicitud = ps.id_solicitud
                    JOIN servicio s ON s.id_servicio = sl.id_servicio
                    JOIN tipo_servicio t ON t.id_tipo = s.id_tipo
                    JOIN evento e ON e.id_evento = sl.id_evento
                    JOIN usuario uc ON uc.id_usuario = e.id_usuario
                    JOIN usuario up ON up.id_usuario = s.id_usuario
                    LEFT JOIN perfil_proveedor pp ON pp.id_usuario = s.id_usuario
                    WHERE ps.id_pago_servicio = ?
                    """, idPagoServicio);
            if (filas.isEmpty()) return;
            Map<String, Object> d = filas.get(0);

            BigDecimal monto = (BigDecimal) d.get("monto");
            BigDecimal saldo = ((BigDecimal) d.get("total_servicio")).subtract((BigDecimal) d.get("pagado")).max(BigDecimal.ZERO);
            String numero = "EVX-" + LocalDate.now().getYear() + "-" + String.format("%06d", idPagoServicio);

            List<String[]> comunes = new ArrayList<>();
            comunes.add(new String[]{"Comprobante No.", numero});
            comunes.add(new String[]{"Evento", String.valueOf(d.get("evento"))});
            comunes.add(new String[]{"Fecha del evento", String.valueOf(d.get("fecha_evento"))});
            comunes.add(new String[]{"Servicio", String.valueOf(d.get("servicio")) + " (" + d.get("categoria") + ")"});
            comunes.add(new String[]{"Reserva", "SRV-" + String.format("%06d", ((Number) d.get("id_solicitud")).intValue())});
            comunes.add(new String[]{"Método de pago", "Tarjeta"});
            comunes.add(new String[]{"Referencia", String.valueOf(d.get("referencia"))});

            List<String[]> filasCliente = new ArrayList<>(comunes);
            filasCliente.add(new String[]{"Proveedor", String.valueOf(d.get("proveedor"))});
            filasCliente.add(new String[]{"Valor pagado", cop(monto)});
            filasCliente.add(new String[]{"Saldo pendiente del servicio", cop(saldo)});
            if (incluirCliente) {
                enviar((String) d.get("correo_cliente"), "EVENTRIX - Comprobante de tu pago " + numero,
                        html("Gracias por tu pago", "Hola " + esc(d.get("cliente")) + ", recibimos tu pago correctamente.", filasCliente),
                        "Recibimos tu pago de " + cop(monto) + ". Comprobante " + numero + ".");
            }

            List<String[]> filasProveedor = new ArrayList<>(comunes);
            filasProveedor.add(new String[]{"Cliente", String.valueOf(d.get("cliente"))});
            filasProveedor.add(new String[]{"Valor pagado por el cliente", cop(monto)});
            boolean segundoPago = ((Number) d.get("pagos_previos")).intValue() > 0;
            filasProveedor.add(new String[]{segundoPago ? "Comisión EVENTRIX (saldo)" : "Comisión EVENTRIX (anticipo)", "- " + cop((BigDecimal) d.get("comision"))});
            filasProveedor.add(new String[]{"Total descontado en la reserva (" + eventrix_api.config.Comision.TEXTO + " %)", "- " + cop(PagosService.comisionAcumulada((BigDecimal) d.get("total_servicio"), (BigDecimal) d.get("pagado")))});
            filasProveedor.add(new String[]{"Valor neto para el proveedor", cop((BigDecimal) d.get("neto_proveedor"))});
            enviar((String) d.get("correo_proveedor"), "EVENTRIX - Recibiste un pago " + numero,
                    html("Recibiste un pago", "El cliente pagó uno de tus servicios. Este es el detalle:", filasProveedor),
                    "El cliente pagó " + cop(monto) + ". Neto para ti: " + cop((BigDecimal) d.get("neto_proveedor")) + ".");

            for (String correoAdmin : jdbc.queryForList("""
                    SELECT u.correo FROM usuario u JOIN rol r ON r.id_rol = u.id_rol
                    WHERE r.nombre_rol = 'ADMINISTRADOR' AND u.estado = 1
                    """, String.class)) {
                enviar(correoAdmin, "EVENTRIX [Admin] - Pago confirmado " + numero,
                        html("Pago confirmado", "Proveedor: " + esc(d.get("proveedor")), filasProveedor),
                        "Pago confirmado " + numero + ". Comisión: " + cop((BigDecimal) d.get("comision")) + ".");
            }
        } catch (Exception e) {
            System.err.println("No se pudieron enviar los comprobantes del pago de servicio " + idPagoServicio + ": " + e.getMessage());
        }
    }

    /** Un único comprobante para el cliente con todos los servicios que pagó en un solo cobro. */
    public void enviarComprobanteGrupo(int idGrupo) {
        try {
            List<Map<String, Object>> g = jdbc.queryForList("""
                    SELECT g.monto_total, g.medio_pago, g.stripe_payment_intent, uc.nombre cliente, uc.correo correo
                    FROM pago_grupo g JOIN usuario uc ON uc.id_usuario = g.id_cliente WHERE g.id_grupo = ?
                    """, idGrupo);
            if (g.isEmpty()) return;
            List<Map<String, Object>> pagos = jdbc.queryForList("""
                    SELECT ps.monto, ps.id_pago_servicio, s.nombre servicio, e.nombre evento,
                           COALESCE(NULLIF(pp.razon_social,''), pp.nombre_completo, up.nombre) proveedor,
                           (sl.cantidad * sl.precio_unitario) total_servicio,
                           (SELECT COUNT(*) FROM pago_servicio y WHERE y.id_solicitud = sl.id_solicitud AND y.estado='CONFIRMADO' AND y.id_pago_servicio < ps.id_pago_servicio) previos
                    FROM pago_servicio ps JOIN solicitud_servicio sl ON sl.id_solicitud = ps.id_solicitud
                    JOIN servicio s ON s.id_servicio = sl.id_servicio JOIN evento e ON e.id_evento = sl.id_evento
                    JOIN usuario up ON up.id_usuario = s.id_usuario LEFT JOIN perfil_proveedor pp ON pp.id_usuario = s.id_usuario
                    WHERE ps.id_grupo = ? AND ps.estado = 'CONFIRMADO' ORDER BY ps.id_pago_servicio
                    """, idGrupo);
            if (pagos.isEmpty()) return;
            String numero = "FAC-G" + String.format("%06d", idGrupo);
            List<String[]> filas = new ArrayList<>();
            filas.add(new String[]{"Factura No.", numero});
            filas.add(new String[]{"Método de pago", "TRANSFERENCIA".equals(g.get(0).get("medio_pago")) ? "Transferencia bancaria" : "Tarjeta"});
            filas.add(new String[]{"Referencia", String.valueOf(g.get(0).get("stripe_payment_intent"))});
            for (Map<String, Object> p : pagos) {
                BigDecimal monto = (BigDecimal) p.get("monto");
                boolean segundo = ((Number) p.get("previos")).intValue() > 0;
                boolean completo = monto.compareTo((BigDecimal) p.get("total_servicio")) >= 0;
                filas.add(new String[]{p.get("servicio") + " · " + p.get("proveedor") + " (" + p.get("evento") + ") — "
                        + (completo ? "pago total" : segundo ? "saldo restante" : "anticipo " + eventrix_api.config.Anticipo.PORCENTAJE + " %"), cop(monto)});
            }
            filas.add(new String[]{"TOTAL PAGADO", cop((BigDecimal) g.get(0).get("monto_total"))});
            enviar((String) g.get(0).get("correo"), "EVENTRIX - Factura de tu pago " + numero,
                    html("Gracias por tu pago", "Hola " + esc(g.get(0).get("cliente")) + ", recibimos tu pago de " + pagos.size() + " servicio(s) en un solo cobro.", filas),
                    "Recibimos tu pago de " + cop((BigDecimal) g.get(0).get("monto_total")) + ". Factura " + numero + ".");
        } catch (Exception e) {
            System.err.println("No se pudo enviar el comprobante del pago grupal " + idGrupo + ": " + e.getMessage());
        }
    }

    private void enviar(String correo, String asunto, String html, String texto) {
        if (correo == null || correo.isBlank()) return;
        email.enviarCorreo(correo, asunto, texto, html);
    }

    private String html(String titulo, String intro, List<String[]> filas) {
        StringBuilder t = new StringBuilder();
        for (String[] f : filas) {
            t.append("<tr><td style=\"padding:10px 0;color:#7C6B8D;font-size:14px;border-bottom:1px solid #EFE4F7;\">")
                    .append(esc(f[0])).append("</td><td align=\"right\" style=\"padding:10px 0;color:#2A1340;font-size:14px;font-weight:bold;border-bottom:1px solid #EFE4F7;\">")
                    .append(esc(f[1])).append("</td></tr>");
        }
        return "<!DOCTYPE html><html lang=\"es\"><head><meta charset=\"UTF-8\"></head>"
                + "<body style=\"margin:0;background:#FAF5FD;font-family:Arial,Helvetica,sans-serif;\">"
                + "<table width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" style=\"padding:30px 12px;\"><tr><td align=\"center\">"
                + "<table width=\"600\" cellspacing=\"0\" cellpadding=\"0\" style=\"width:100%;max-width:600px;background:#fff;border-radius:18px;overflow:hidden;\">"
                + "<tr><td align=\"center\" style=\"background:#1A052D;padding:30px 20px;\"><div style=\"font-size:28px;font-weight:bold;letter-spacing:2px;color:#fff;\">EVENTRIX</div>"
                + "<div style=\"font-size:12px;color:#D9B9F0;margin-top:6px;letter-spacing:2px;\">COMPROBANTE DE PAGO</div></td></tr>"
                + "<tr><td style=\"padding:32px 30px 10px;\"><h1 style=\"margin:0 0 10px;color:#2B073D;font-size:24px;\">" + esc(titulo) + "</h1>"
                + "<p style=\"margin:0 0 20px;color:#604F68;font-size:15px;line-height:1.7;\">" + intro + "</p>"
                + "<table width=\"100%\" cellspacing=\"0\" cellpadding=\"0\">" + t + "</table></td></tr>"
                + "<tr><td style=\"padding:18px 30px 28px;\"><p style=\"margin:0;color:#887990;font-size:12px;line-height:1.6;\">"
                + "Este documento es un comprobante de pago generado por EVENTRIX y no reemplaza la factura electrónica de venta."
                + "</p></td></tr>"
                + "<tr><td align=\"center\" style=\"background:#1A052D;padding:18px;\"><p style=\"margin:0;font-size:12px;color:#D9B9F0;\">© EVENTRIX · Todos los derechos reservados</p></td></tr>"
                + "</table></td></tr></table></body></html>";
    }
}
