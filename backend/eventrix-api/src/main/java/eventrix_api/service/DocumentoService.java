package eventrix_api.service;

import eventrix_api.model.Usuario;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

import static eventrix_api.service.PdfKit.*;

/**
 * Documentos de facturación por reserva.
 *  - CLIENTE: comprobante de compra (servicio, cantidad, valor, abonos, saldo). Sin comisiones.
 *  - PROVEEDOR: detalle de la venta, comisión de EVENTRIX y neto para el proveedor.
 *  - ADMINISTRADOR: puede consultar ambos.
 */
@Service
public class DocumentoService {

    private static final BigDecimal COMISION = eventrix_api.config.Comision.TASA;
    private final JdbcTemplate jdbc;
    private final ServicioProveedorService base;

    public DocumentoService(JdbcTemplate jdbc, ServicioProveedorService base) {
        this.jdbc = jdbc;
        this.base = base;
    }

    private ResponseStatusException error(HttpStatus s, String m) { return new ResponseStatusException(s, m); }

    private String numero(String tipo, int id) {
        return ("CLIENTE".equals(tipo) ? "FAC-" : "LIQ-") + String.format("%06d", id);
    }

    private String tipoPara(String rol, String pedido) {
        if ("ADMINISTRADOR".equals(rol)) return "PROVEEDOR".equalsIgnoreCase(pedido) ? "PROVEEDOR" : "CLIENTE";
        return rol;
    }

    private static final String BASE = """
            SELECT sl.id_solicitud AS idSolicitud, sl.estado AS estadoReserva, sl.cantidad, sl.precio_unitario AS precioUnitario,
                   sl.cantidad * sl.precio_unitario AS valor, sl.fecha_servicio AS fechaServicio,
                   e.id_evento AS idEvento, e.nombre AS evento, e.fecha AS fechaEvento, e.id_usuario AS idCliente,
                   s.id_servicio AS idServicio, s.nombre AS servicio, s.id_usuario AS idProveedor,
                   uc.nombre AS cliente, uc.correo AS correoCliente,
                   COALESCE(NULLIF(pp.razon_social,''), pp.nombre_completo, up.nombre) AS proveedor, up.correo AS correoProveedor,
                   COALESCE((SELECT SUM(p.monto) FROM pago_servicio p WHERE p.id_solicitud = sl.id_solicitud AND p.estado='CONFIRMADO'),0) AS pagado
            FROM solicitud_servicio sl
            JOIN servicio s ON s.id_servicio = sl.id_servicio
            JOIN evento e ON e.id_evento = sl.id_evento
            JOIN usuario uc ON uc.id_usuario = e.id_usuario
            JOIN usuario up ON up.id_usuario = s.id_usuario
            LEFT JOIN perfil_proveedor pp ON pp.id_usuario = s.id_usuario
            WHERE sl.estado NOT IN ('RECHAZADA','CANCELADA')
            """;

    public List<Map<String, Object>> listar(String tipoPedido, Authentication auth) {
        Usuario u = base.usuario(auth);
        String rol = base.rol(u);
        String tipo = tipoPara(rol, tipoPedido);
        List<Map<String, Object>> filas;
        if ("ADMINISTRADOR".equals(rol)) filas = jdbc.queryForList(BASE + " ORDER BY sl.id_solicitud DESC");
        else if ("CLIENTE".equals(rol)) filas = jdbc.queryForList(BASE + " AND e.id_usuario = ? ORDER BY sl.id_solicitud DESC", u.getId());
        else if ("PROVEEDOR".equals(rol)) filas = jdbc.queryForList(BASE + " AND s.id_usuario = ? ORDER BY sl.id_solicitud DESC", u.getId());
        else throw error(HttpStatus.FORBIDDEN, "No autorizado.");

        List<Map<String, Object>> salida = new ArrayList<>();
        if ("CLIENTE".equals(tipo)) salida.addAll(facturasGrupales("ADMINISTRADOR".equals(rol) ? null : u.getId()));
        for (Map<String, Object> f : filas) {
            BigDecimal valor = (BigDecimal) f.get("valor");
            BigDecimal pagado = (BigDecimal) f.get("pagado");
            int id = ((Number) f.get("idSolicitud")).intValue();
            // Lo que se pagó en un cobro grupal ya está en la factura única de ese pago.
            if ("CLIENTE".equals(tipo) && pagado.signum() > 0 && jdbc.queryForObject(
                    "SELECT COUNT(*) FROM pago_servicio WHERE id_solicitud=? AND estado='CONFIRMADO' AND id_grupo IS NULL", Integer.class, id) == 0) continue;
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("idSolicitud", id);
            o.put("tipo", tipo);
            o.put("numero", numero(tipo, id));
            o.put("evento", f.get("evento"));
            o.put("servicio", f.get("servicio"));
            o.put("fecha", f.get("fechaEvento"));
            o.put("valor", valor);
            o.put("pagado", pagado);
            o.put("saldo", valor.subtract(pagado).max(BigDecimal.ZERO));
            o.put("estado", pagado.compareTo(valor) >= 0 && valor.signum() > 0 ? "Pagada" : pagado.signum() > 0 ? "Abonada" : "Pendiente");
            if ("PROVEEDOR".equals(tipo)) {
                BigDecimal com = PagosService.comisionAcumulada(valor, pagado);
                o.put("comisionEventrix", com);
                o.put("netoProveedor", pagado.subtract(com));
            }
            salida.add(o);
        }
        return salida;
    }

    /** Una factura por cada cobro grupal confirmado: incluye todos los servicios que se pagaron juntos. */
    private List<Map<String, Object>> facturasGrupales(Integer idCliente) {
        List<Map<String, Object>> grupos = jdbc.queryForList("""
                SELECT g.id_grupo, g.monto_total, g.confirmado_en,
                       (SELECT GROUP_CONCAT(DISTINCT e.nombre ORDER BY e.nombre SEPARATOR ', ') FROM pago_servicio ps
                          JOIN solicitud_servicio sl ON sl.id_solicitud = ps.id_solicitud JOIN evento e ON e.id_evento = sl.id_evento
                         WHERE ps.id_grupo = g.id_grupo AND ps.estado='CONFIRMADO') AS evento,
                       (SELECT COUNT(*) FROM pago_servicio ps WHERE ps.id_grupo = g.id_grupo AND ps.estado='CONFIRMADO') AS servicios
                FROM pago_grupo g WHERE g.estado='CONFIRMADO' AND (? IS NULL OR g.id_cliente = ?) ORDER BY g.id_grupo DESC
                """, idCliente, idCliente);
        List<Map<String, Object>> r = new ArrayList<>();
        for (Map<String, Object> g : grupos) {
            int id = ((Number) g.get("id_grupo")).intValue();
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("idGrupo", id);
            o.put("tipo", "CLIENTE");
            o.put("numero", "FAC-G" + String.format("%06d", id));
            o.put("evento", g.get("evento"));
            o.put("servicio", g.get("servicios") + " servicios en un solo pago");
            o.put("fecha", g.get("confirmado_en"));
            o.put("valor", g.get("monto_total"));
            o.put("pagado", g.get("monto_total"));
            o.put("saldo", BigDecimal.ZERO);
            o.put("estado", "Pagada");
            r.add(o);
        }
        return r;
    }

    /** PDF de la factura única de un cobro grupal, con el mismo diseño de las demás facturas. */
    public byte[] pdfGrupo(int idGrupo, Authentication auth) {
        Usuario u = base.usuario(auth);
        String rol = base.rol(u);
        List<Map<String, Object>> g = jdbc.queryForList("""
                SELECT g.*, uc.nombre cliente, uc.correo correo_cliente FROM pago_grupo g JOIN usuario uc ON uc.id_usuario = g.id_cliente
                WHERE g.id_grupo = ? AND g.estado = 'CONFIRMADO'
                """, idGrupo);
        if (g.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Documento no encontrado.");
        if (!"ADMINISTRADOR".equals(rol) && ((Number) g.get(0).get("id_cliente")).intValue() != u.getId())
            throw error(HttpStatus.FORBIDDEN, "No tienes acceso a este documento.");
        List<Map<String, Object>> pagos = jdbc.queryForList("""
                SELECT ps.monto, s.nombre servicio, e.nombre evento, e.fecha fecha_evento,
                       COALESCE(NULLIF(pp.razon_social,''), pp.nombre_completo, up.nombre) proveedor,
                       (sl.cantidad * sl.precio_unitario) total_servicio,
                       (SELECT COUNT(*) FROM pago_servicio y WHERE y.id_solicitud = sl.id_solicitud AND y.estado='CONFIRMADO' AND y.id_pago_servicio < ps.id_pago_servicio) previos
                FROM pago_servicio ps JOIN solicitud_servicio sl ON sl.id_solicitud = ps.id_solicitud
                JOIN servicio s ON s.id_servicio = sl.id_servicio JOIN evento e ON e.id_evento = sl.id_evento
                JOIN usuario up ON up.id_usuario = s.id_usuario LEFT JOIN perfil_proveedor pp ON pp.id_usuario = s.id_usuario
                WHERE ps.id_grupo = ? AND ps.estado='CONFIRMADO' ORDER BY ps.id_pago_servicio
                """, idGrupo);
        if (pagos.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Documento no encontrado.");
        LinkedHashSet<String> eventos = new LinkedHashSet<>(), proveedores = new LinkedHashSet<>();
        Object primeraFecha = null;
        for (Map<String, Object> p : pagos) {
            BigDecimal monto = (BigDecimal) p.get("monto");
            boolean completo = monto.compareTo((BigDecimal) p.get("total_servicio")) >= 0;
            boolean segundo = ((Number) p.get("previos")).intValue() > 0;
            p.put("concepto", completo ? "Pago total" : segundo ? "Saldo restante" : "Anticipo " + eventrix_api.config.Anticipo.PORCENTAJE + " %");
            eventos.add(String.valueOf(p.get("evento"))); proveedores.add(String.valueOf(p.get("proveedor")));
            if (primeraFecha == null) primeraFecha = p.get("fecha_evento");
        }
        Map<String, Object> d = g.get(0);
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("cliente", d.get("cliente")); f.put("correoCliente", d.get("correo_cliente"));
        f.put("proveedor", proveedores.size() == 1 ? proveedores.iterator().next() : proveedores.size() + " proveedores");
        f.put("correoProveedor", "Pago único repartido entre los proveedores");
        f.put("evento", String.join(", ", eventos)); f.put("fechaEvento", primeraFecha);
        f.put("medioPago", "TRANSFERENCIA".equals(d.get("medio_pago")) ? "Transferencia bancaria" : "Tarjeta");
        BigDecimal total = (BigDecimal) d.get("monto_total");
        List<Map<String, Object>> abonos = List.of(new LinkedHashMap<>(Map.of("monto", total,
                "fecha", d.get("confirmado_en") == null ? java.sql.Timestamp.valueOf(java.time.LocalDateTime.now()) : d.get("confirmado_en"),
                "referencia", String.valueOf(d.get("stripe_payment_intent")))));
        return dibujar("CLIENTE", "FAC-G" + String.format("%06d", idGrupo), idGrupo, f, total, total, abonos, pagos);
    }

    /** Porcentaje de {@code parte} sobre {@code total} con dos decimales y coma (p. ej. 8,43). */
    private static String pct(BigDecimal parte, BigDecimal total) {
        if (total == null || total.signum() == 0) return "0";
        return parte.multiply(new BigDecimal("100")).divide(total, 2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    // ---------------------------------------------------------------- PDF
    public byte[] pdf(int idSolicitud, String tipoPedido, Authentication auth) {
        Usuario u = base.usuario(auth);
        String rol = base.rol(u);
        List<Map<String, Object>> r = jdbc.queryForList(BASE + " AND sl.id_solicitud = ?", idSolicitud);
        if (r.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Documento no encontrado.");
        Map<String, Object> f = r.get(0);
        String tipo = tipoPara(rol, tipoPedido);
        if ("CLIENTE".equals(rol) && ((Number) f.get("idCliente")).intValue() != u.getId())
            throw error(HttpStatus.FORBIDDEN, "No tienes acceso a este documento.");
        if ("PROVEEDOR".equals(rol) && ((Number) f.get("idProveedor")).intValue() != u.getId())
            throw error(HttpStatus.FORBIDDEN, "No tienes acceso a este documento.");

        BigDecimal valor = (BigDecimal) f.get("valor");
        BigDecimal pagado = (BigDecimal) f.get("pagado");
        List<Map<String, Object>> abonos = jdbc.queryForList(
                "SELECT monto, fecha_confirmacion AS fecha, referencia FROM pago_servicio WHERE id_solicitud=? AND estado='CONFIRMADO' ORDER BY id_pago_servicio", idSolicitud);
        return dibujar(tipo, numero(tipo, idSolicitud), idSolicitud, f, valor, pagado, abonos);
    }

    // ---------------------------------------------------------------- dibujo
    private static final float W = PDRectangle.A4.getWidth();
    private static final float H = PDRectangle.A4.getHeight();
    private static final float M = 36f;
    private static final float ANCHO_UTIL = W - 2 * M;
    private static final float ALTO_CAB = 80.5f;   // alto de la cabecera de imagen
    private static final float ALTO_PIE = 100.8f;  // alto del pie de imagen
    private static final PDType1Font OBLICUA = new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE);
    private static final Color VERDE_CLARO = new Color(214, 242, 226);
    private static final Color AMBAR_CLARO = new Color(252, 238, 205);
    private static final Color LAVANDA_TEXTO = new Color(222, 206, 245);

    private byte[] dibujar(String tipo, String numero, int idSolicitud, Map<String, Object> f,
                           BigDecimal valor, BigDecimal pagado, List<Map<String, Object>> abonos) {
        return dibujar(tipo, numero, idSolicitud, f, valor, pagado, abonos, null);
    }

    /** {@code items} != null: factura única de un pago grupal (una fila por servicio pagado), con el mismo diseño. */
    private byte[] dibujar(String tipo, String numero, int idSolicitud, Map<String, Object> f,
                           BigDecimal valor, BigDecimal pagado, List<Map<String, Object>> abonos, List<Map<String, Object>> items) {
        boolean cliente = "CLIENTE".equals(tipo);
        boolean grupal = items != null;
        boolean compacto = abonos.size() > 2 || (grupal && items.size() > 2);   // con varios pagos se ajustan los espacios para que todo quepa
        BigDecimal saldo = valor.subtract(pagado).max(BigDecimal.ZERO);
        String estado = pagado.compareTo(valor) >= 0 && valor.signum() > 0 ? "PAGADA" : pagado.signum() > 0 ? "ABONADA" : "PENDIENTE";
        Color textoEstado = "PAGADA".equals(estado) ? VERDE : "ABONADA".equals(estado) ? AMBAR : MORADO;
        Color fondoEstado = "PAGADA".equals(estado) ? VERDE_CLARO : "ABONADA".equals(estado) ? AMBAR_CLARO : PdfDibujo.LILA_SUAVE;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                Pincel g = new Pincel(cs);
                // ---- fondo lila degradado
                for (int t = 0; t < 24; t++) {
                    float k = t / 23f;
                    g.rect(0, H - (t + 1) * (H / 24) - 0.5f, W, H / 24 + 1,
                            new Color(Math.round(252 - 6 * k), Math.round(248 - 10 * k), 254));
                }
                PDImageXObject imgCab = PdfImagenes.cargar(doc, "factura_cabecera.png");
                PDImageXObject imgPie = PdfImagenes.cargar(doc, "factura_pie.png");
                PDImageXObject imgMesa = PdfImagenes.cargar(doc, "factura_mesa.png");

                // mesa decorada (solo si hay espacio: pocas filas de pagos)
                if (cliente && !compacto && imgMesa != null) cs.drawImage(imgMesa, 14, 96, 150, 87);

                // ---- cabecera con la marca (imagen de diseño)
                if (imgCab != null) {
                    cs.drawImage(imgCab, 0, H - ALTO_CAB, W, ALTO_CAB);
                } else {
                    PdfDibujo.bandaSuperior(g, W, H, 84);
                    PdfDibujo.logo(g, M + 24, H - 40, 42, DORADO, MORADO);
                    g.texto("EVENTRIX", M + 56, H - 38, NEGRITA, 24, BLANCO);
                }

                // ---- título y número del documento
                float y = H - ALTO_CAB - 24;
                PdfDibujo.iconoEnCaja(g, "documento", M, y - 44, 44);
                g.texto(cliente ? "FACTURA" : "LIQUIDACIÓN DE VENTA", M + 58, y - 22, NEGRITA, cliente ? 28 : 21, MORADO);
                g.texto("N° " + numero, M + 58, y - 40, NEGRITA, 13, VIOLETA);
                float anchoEstado = ancho(NEGRITA, estado, 9) + 30;
                PdfDibujo.rrect(g, W - M - anchoEstado, y - 34, anchoEstado, 22, 11, fondoEstado);
                g.textoCentro(estado, W - M - anchoEstado / 2, y - 27, NEGRITA, 9, textoEstado);
                y -= compacto ? 60 : 68;

                // ---- franja de datos del documento
                float altoMeta = 48;
                PdfDibujo.tarjeta(g, M, y - altoMeta, ANCHO_UTIL, altoMeta, 10);
                String[][] meta = {
                        {"calendario", "FECHA DE EMISIÓN", ahora()},
                        {"documento", grupal ? "SERVICIOS" : "RESERVA", grupal ? items.size() + " en un solo pago" : "SRV-" + String.format("%06d", idSolicitud)},
                        {"calendario", "FECHA DEL EVENTO", fechaCorta(f.get("fechaEvento"))},
                        {"monedas", "MONEDA", "Pesos (COP)"}};
                float cw = ANCHO_UTIL / meta.length;
                for (int i = 0; i < meta.length; i++) {
                    float x = M + i * cw;
                    PdfDibujo.icono(g, meta[i][0], x + 22, y - altoMeta / 2, 18, VIOLETA, PdfDibujo.TARJETA);
                    g.texto(meta[i][1], x + 40, y - 19, NEGRITA, 6.5f, VIOLETA);
                    g.texto(ajustar(NORMAL, meta[i][2], 9, cw - 46), x + 40, y - 33, NORMAL, 9, TEXTO);
                    if (i > 0) g.linea(x, y - 10, x, y - altoMeta + 10, PdfDibujo.LILA_BORDE, 0.7f);
                }
                y -= altoMeta + (compacto ? 14 : 20);

                // ---- cliente y prestador del servicio
                float mitad = (ANCHO_UTIL - 14) / 2;
                float altoParte = 98;
                String[] titulos = {"CLIENTE", grupal ? "PRESTADORES DE LOS SERVICIOS" : "PRESTADOR DEL SERVICIO"};
                String[] iconos = {"usuario", "maletin"};
                String[] nombres = {String.valueOf(f.get("cliente")), String.valueOf(f.get("proveedor"))};
                String[] correos = {String.valueOf(f.get("correoCliente") == null ? "" : f.get("correoCliente")),
                        String.valueOf(f.get("correoProveedor") == null ? "" : f.get("correoProveedor"))};
                String[] lineas3 = {"Evento: " + f.get("evento"), "Intermediado por EVENTRIX"};
                String[] iconos3 = {"ubicacion", "info"};
                for (int i = 0; i < 2; i++) {
                    float x = M + i * (mitad + 14);
                    PdfDibujo.tarjeta(g, x, y - altoParte, mitad, altoParte, 10);
                    PdfDibujo.rrect(g, x + 0.5f, y - 26, mitad - 1, 25.5f, 10, PdfDibujo.LILA_SUAVE);
                    g.rect(x + 0.5f, y - 26, mitad - 1, 12, PdfDibujo.LILA_SUAVE);
                    PdfDibujo.icono(g, iconos[i], x + 20, y - 13, 15, VIOLETA, PdfDibujo.LILA_SUAVE);
                    g.texto(titulos[i], x + 36, y - 17, NEGRITA, 9, MORADO);
                    g.texto(ajustar(NEGRITA, nombres[i], 12, mitad - 28), x + 14, y - 46, NEGRITA, 12, TEXTO);
                    PdfDibujo.icono(g, "sobre", x + 20, y - 62, 12, VIOLETA, PdfDibujo.TARJETA);
                    g.texto(ajustar(NORMAL, correos[i], 8.5f, mitad - 50), x + 32, y - 65, NORMAL, 8.5f, GRIS);
                    PdfDibujo.icono(g, iconos3[i], x + 20, y - 80, 12, VIOLETA, PdfDibujo.TARJETA);
                    g.texto(ajustar(NORMAL, lineas3[i], 8.5f, mitad - 50), x + 32, y - 83, NORMAL, 8.5f, GRIS);
                }
                y -= altoParte + (compacto ? 16 : 24);

                // ---- detalle del servicio
                if (grupal) {
                    float[] cg = {30, ANCHO_UTIL - 30 - 110 - 96, 110, 96};
                    y = encabezadoTabla(g, y, cg, new String[]{"N°", "Servicio y proveedor", "Concepto", "Valor pagado"}, new boolean[]{false, false, false, true});
                    int maxFilas = compacto ? 7 : 5;
                    int vistos = Math.min(items.size(), maxFilas);
                    float altoG = compacto ? 28 : 32;
                    g.caja(M, y - vistos * altoG, ANCHO_UTIL, vistos * altoG, TARJETA_BLANCA, PdfDibujo.LILA_BORDE);
                    for (int i = 0; i < vistos; i++) {
                        Map<String, Object> it = items.get(i);
                        float fy = y - i * altoG;
                        if (i % 2 == 1) g.rect(M + 0.5f, fy - altoG, ANCHO_UTIL - 1, altoG, PdfDibujo.LILA_FONDO);
                        if (i > 0) g.linea(M, fy, W - M, fy, PdfDibujo.LILA_BORDE, 0.5f);
                        g.textoCentro(String.valueOf(i + 1), M + cg[0] / 2, fy - altoG / 2 - 3, NORMAL, 9.5f, TEXTO);
                        g.texto(ajustar(NEGRITA, String.valueOf(it.get("servicio")), 9.5f, cg[1] - 16), M + cg[0] + 8, fy - altoG / 2 + 3, NEGRITA, 9.5f, TEXTO);
                        g.texto(ajustar(NORMAL, it.get("proveedor") + " · " + it.get("evento"), 8, cg[1] - 16), M + cg[0] + 8, fy - altoG / 2 - 8, NORMAL, 8, GRIS);
                        g.texto(ajustar(NORMAL, String.valueOf(it.get("concepto")), 9, cg[2] - 12), M + cg[0] + cg[1] + 8, fy - altoG / 2 - 3, NORMAL, 9, TEXTO);
                        g.textoDerecha(dinero((BigDecimal) it.get("monto")), M + ANCHO_UTIL - 8, fy - altoG / 2 - 3, NEGRITA, 9.5f, TEXTO);
                    }
                    float xg = M;
                    for (int i = 0; i < cg.length - 1; i++) { xg += cg[i]; g.linea(xg, y, xg, y - vistos * altoG, PdfDibujo.LILA_BORDE, 0.6f); }
                    y -= vistos * altoG;
                    if (items.size() > vistos) {
                        y -= 12;
                        g.texto("... y " + (items.size() - vistos) + " servicio(s) más; el total incluye todos los servicios pagados.", M + 4, y, NORMAL, 8, GRIS);
                    }
                    y -= compacto ? 22 : 30;
                } else {
                float[] cd = {30, ANCHO_UTIL - 30 - 50 - 92 - 96, 50, 92, 96};
                y = encabezadoTabla(g, y, cd, new String[]{"N°", "Descripción del servicio", "Cant.", "Valor unitario", "Valor total"}, new boolean[]{false, false, true, true, true});
                List<String> desc = partir(NORMAL, String.valueOf(f.get("servicio")), 9.5f, cd[1] - 16, 3);
                float altoFila = compacto ? Math.max(34, 18 + desc.size() * 12) : Math.max(40, 22 + desc.size() * 12);
                g.caja(M, y - altoFila, ANCHO_UTIL, altoFila, TARJETA_BLANCA, PdfDibujo.LILA_BORDE);
                float xc = M;
                for (int i = 0; i < cd.length - 1; i++) {
                    xc += cd[i];
                    g.linea(xc, y, xc, y - altoFila, PdfDibujo.LILA_BORDE, 0.6f);
                }
                float ty = y - 24;
                for (String d : desc) { g.texto(d, M + cd[0] + 8, ty, NORMAL, 9.5f, TEXTO); ty -= 12; }
                g.textoCentro("1", M + cd[0] / 2, y - 24, NORMAL, 9.5f, TEXTO);
                float cx = M + cd[0] + cd[1];
                g.textoCentro(String.valueOf(f.get("cantidad")), cx + cd[2] / 2, y - 24, NORMAL, 9.5f, TEXTO);
                cx += cd[2];
                g.textoDerecha(dinero((BigDecimal) f.get("precioUnitario")), cx + cd[3] - 8, y - 24, NORMAL, 9.5f, TEXTO);
                cx += cd[3];
                g.textoDerecha(dinero(valor), cx + cd[4] - 8, y - 24, NEGRITA, 9.5f, TEXTO);
                y -= altoFila + (compacto ? 22 : 30);
                }

                // ---- pagos registrados
                PdfDibujo.icono(g, "monedas", M + 8, y + 3, 13, VIOLETA, PdfDibujo.LILA_FONDO);
                g.texto(cliente ? "PAGOS REGISTRADOS" : "PAGOS RECIBIDOS DEL CLIENTE", M + 22, y, NEGRITA, 9.5f, MORADO);
                y -= 10;
                float[] pw = {120, ANCHO_UTIL - 120 - 110 - 120, 110, 120};
                y = encabezadoTabla(g, y, pw, new String[]{"Fecha", "Referencia", "Estado", "Valor"}, new boolean[]{false, false, false, true});
                int mostrados = Math.min(abonos.size(), compacto ? 4 : 6);
                float filaP = compacto ? 22 : 25;
                float altoPagos = abonos.isEmpty() ? 32 : mostrados * filaP;
                g.caja(M, y - altoPagos, ANCHO_UTIL, altoPagos, TARJETA_BLANCA, PdfDibujo.LILA_BORDE);
                if (abonos.isEmpty()) {
                    g.texto("Aún no se han registrado pagos para esta reserva.", M + 12, y - 20, NORMAL, 9, GRIS);
                } else {
                    for (int i = 0; i < mostrados; i++) {
                        Map<String, Object> a = abonos.get(i);
                        float fy = y - i * filaP;
                        if (i % 2 == 1) g.rect(M + 0.5f, fy - filaP, ANCHO_UTIL - 1, filaP, PdfDibujo.LILA_FONDO);
                        if (i > 0) g.linea(M, fy, W - M, fy, PdfDibujo.LILA_BORDE, 0.5f);
                        float px = M;
                        g.texto(fechaCorta(a.get("fecha")), px + 10, fy - filaP / 2 - 3, NORMAL, 9, TEXTO);
                        px += pw[0];
                        g.texto(ajustar(NORMAL, String.valueOf(a.get("referencia") == null ? "-" : a.get("referencia")), 8.5f, pw[1] - 16), px + 10, fy - filaP / 2 - 3, NORMAL, 8.5f, GRIS);
                        px += pw[1];
                        PdfDibujo.rrect(g, px + 8, fy - filaP + 4, 84, filaP - 8, (filaP - 8) / 2, VERDE_CLARO);
                        PdfDibujo.circuloCheck(g, px + 19, fy - filaP / 2, 11, VERDE, VERDE_CLARO);
                        g.texto("Confirmado", px + 28, fy - filaP / 2 - 3, NEGRITA, 8.5f, VERDE);
                        px += pw[2];
                        g.textoDerecha(dinero((BigDecimal) a.get("monto")), px + pw[3] - 10, fy - filaP / 2 - 3, NORMAL, 9, TEXTO);
                    }
                }
                y -= altoPagos;
                if (abonos.size() > mostrados) {
                    y -= 12;
                    g.texto("... y " + (abonos.size() - mostrados) + " pago(s) más; el total incluye todos los pagos confirmados.", M + 4, y, NORMAL, 8, GRIS);
                }
                y -= compacto ? 22 : 30;

                // ---- observaciones (izquierda) y totales (derecha)
                float yBloque = y;
                float anchoRes = 252;
                float xr = W - M - anchoRes;
                List<String[]> resumen = new ArrayList<>();
                if (grupal) {
                    resumen.add(new String[]{"Servicios pagados", String.valueOf(items.size())});
                    resumen.add(new String[]{"Medio de pago", String.valueOf(f.get("medioPago"))});
                    resumen.add(new String[]{"TOTAL PAGADO", dinero(pagado)});
                } else if (cliente) {
                    resumen.add(new String[]{"Valor total del servicio", dinero(valor)});
                    resumen.add(new String[]{"Total pagado", dinero(pagado)});
                    resumen.add(new String[]{"SALDO PENDIENTE", dinero(saldo)});
                } else {
                    BigDecimal com = PagosService.comisionAcumulada(valor, pagado);
                    resumen.add(new String[]{"Valor total del servicio", dinero(valor)});
                    resumen.add(new String[]{"Valor recibido y aprobado", dinero(pagado)});
                    BigDecimal primero = PagosService.comisionAcumulada(valor, PagosService.siguientePago(valor, BigDecimal.ZERO)).min(com);
                    BigDecimal pasarela = com.subtract(primero);
                    BigDecimal totalDescuento = PagosService.comisionAcumulada(valor, valor);
                    BigDecimal pasarelaTotal = totalDescuento.subtract(PagosService.comisionAcumulada(valor, PagosService.siguientePago(valor, BigDecimal.ZERO)).min(totalDescuento));
                    resumen.add(new String[]{"Comisión EVENTRIX anticipo (" + pct(totalDescuento.subtract(pasarelaTotal), valor) + " %)", "- " + dinero(primero)});
                    resumen.add(new String[]{"Comisión EVENTRIX saldo (" + pct(pasarelaTotal, valor) + " %)", pasarela.signum() > 0 ? "- " + dinero(pasarela) : "Al pagar el saldo"});
                    resumen.add(new String[]{"Pendiente por cobrar al cliente", dinero(saldo)});
                    resumen.add(new String[]{"NETO PROVEEDOR", dinero(pagado.subtract(com))});
                }
                int filas = resumen.size();
                float altoRes = 16 + (filas - 1) * 22 + 36;
                PdfDibujo.tarjeta(g, xr, yBloque - altoRes, anchoRes, altoRes, 10);
                float ry = yBloque - 22;
                for (int i = 0; i < filas; i++) {
                    String[] fila = resumen.get(i);
                    boolean destacado = i == filas - 1;
                    if (destacado) {
                        PdfDibujo.rrect(g, xr + 6, ry - 11, anchoRes - 12, 30, 9, MORADO);
                        g.texto(ajustar(NEGRITA, fila[0], 8, anchoRes - 118), xr + 16, ry - 1, NEGRITA, 8, BLANCO);
                        g.textoDerecha(fila[1], xr + anchoRes - 16, ry - 2, NEGRITA, 11, DORADO);
                    } else {
                        g.texto(ajustar(NORMAL, fila[0], 8.5f, anchoRes - 118), xr + 16, ry, NORMAL, 8.5f, GRIS);
                        g.textoDerecha(fila[1], xr + anchoRes - 16, ry, NEGRITA, 10, MORADO);
                        ry -= 22;
                    }
                }

                float anchoObs = xr - M - 20;
                PdfDibujo.info(g, M + 8, yBloque - 8, 14, VIOLETA, PdfDibujo.LILA_FONDO);
                g.texto("OBSERVACIONES", M + 22, yBloque - 11, NEGRITA, 9, MORADO);
                String[] notas = grupal
                        ? new String[]{
                            "Pagaste varios servicios en un solo cobro; EVENTRIX reparte el dinero entre los proveedores.",
                            "Valores expresados en pesos colombianos (COP).",
                            "Los pagos se procesan de forma segura con Stripe.",
                            "El saldo de cada servicio se paga desde la sección Mis pagos de tu cuenta."}
                        : cliente
                        ? new String[]{
                            "Gracias por confiar en EVENTRIX. Para cualquier inquietud, contáctanos.",
                            "Valores expresados en pesos colombianos (COP).",
                            "Los pagos se procesan de forma segura con Stripe.",
                            "El saldo pendiente se paga desde la sección Pagos de tu cuenta."}
                        : new String[]{
                            "Liquidación correspondiente a la venta realizada con el cliente " + f.get("cliente") + ".",
                            "Valores expresados en pesos colombianos (COP).",
                            "El descuento total es del " + eventrix_api.config.Comision.TEXTO + " % del valor del servicio: parte con el anticipo y el resto con el saldo.",
                            "El neto se envía a tu cuenta conectada de Stripe."};
                float ny = yBloque - 32;
                for (String n : notas) {
                    PdfDibujo.circulo(g, M + 5, ny + 3, 2, VIOLETA);
                    for (String l : partir(NORMAL, n, 8.5f, anchoObs - 14, 2)) {
                        g.texto(l, M + 14, ny, NORMAL, 8.5f, TEXTO);
                        ny -= 11;
                    }
                    ny -= 4;
                }
                y = Math.min(yBloque - altoRes, ny) - 14;

                // ---- aviso legal
                String aviso = "Documento comercial emitido por EVENTRIX. No reemplaza la factura electrónica de venta ni constituye documento soporte ante la DIAN.";
                float xAviso = (cliente && !compacto && imgMesa != null) ? 176 : M;
                for (String l : partir(NORMAL, aviso, 7.5f, W - M - xAviso, 3)) {
                    g.texto(l, xAviso, y, NORMAL, 7.5f, GRIS);
                    y -= 10;
                }

                // ---- pie con la marca (imagen de diseño)
                if (imgPie != null) {
                    cs.drawImage(imgPie, 0, 0, W, ALTO_PIE);
                } else {
                    PdfDibujo.bandaInferior(g, W, 52);
                    g.texto("EVENTRIX", M + 34, 27, NEGRITA, 12, BLANCO);
                }
            }
            doc.save(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw error(HttpStatus.INTERNAL_SERVER_ERROR, "No fue posible generar el documento.");
        }
    }

    private static final Color TARJETA_BLANCA = new Color(253, 252, 255);

    /** Dibuja el encabezado morado de una tabla y devuelve la posición vertical donde empiezan las filas. */
    private float encabezadoTabla(Pincel g, float y, float[] w, String[] titulos, boolean[] derecha) throws java.io.IOException {
        PdfDibujo.rrect(g, M, y - 24, ANCHO_UTIL, 24, 7, MORADO);
        g.rect(M, y - 24, ANCHO_UTIL, 12, MORADO);
        float x = M;
        for (int i = 0; i < w.length; i++) {
            if (i > 0) g.linea(x, y - 5, x, y - 19, new Color(92, 52, 140), 0.7f);
            if (derecha[i]) g.textoDerecha(titulos[i], x + w[i] - 8, y - 16, NEGRITA, 8.5f, BLANCO);
            else if (w[i] < 40) g.textoCentro(titulos[i], x + w[i] / 2, y - 16, NEGRITA, 8.5f, BLANCO);
            else g.texto(titulos[i], x + 10, y - 16, NEGRITA, 8.5f, BLANCO);
            x += w[i];
        }
        return y - 24;
    }
}
