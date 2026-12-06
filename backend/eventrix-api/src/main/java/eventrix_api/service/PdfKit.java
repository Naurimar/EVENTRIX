package eventrix_api.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.awt.Color;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Elementos visuales compartidos por todos los PDF de EVENTRIX (reportes y documentos de cobro):
 * paleta de la marca, fuentes, formatos de dinero y fecha, y utilidades de dibujo.
 */
final class PdfKit {

    private PdfKit() { }

    // ---- Paleta de la marca (la misma del panel: morado y dorado) ----
    static final Color MORADO = new Color(43, 14, 79);
    static final Color VIOLETA = new Color(131, 21, 168);
    static final Color DORADO = new Color(212, 175, 55);
    static final Color FONDO = new Color(247, 244, 251);
    static final Color LINEA = new Color(226, 220, 235);
    static final Color TEXTO = new Color(38, 32, 48);
    static final Color GRIS = new Color(105, 98, 118);
    static final Color VERDE = new Color(22, 112, 76);
    static final Color AMBAR = new Color(150, 96, 0);
    static final Color ROJO = new Color(168, 34, 28);
    static final Color BLANCO = Color.WHITE;

    static final PDType1Font NORMAL = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    static final PDType1Font NEGRITA = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

    static final ZoneId ZONA = ZoneId.of("America/Bogota");
    static final Locale CO = Locale.forLanguageTag("es-CO");

    // ------------------------------------------------------------------ texto
    /** Las fuentes estándar solo admiten Latin-1: tildes y ñ se conservan; lo demás se simplifica. */
    static String limpio(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : (s == null ? "" : s).toCharArray()) {
            switch (c) {
                case '–', '—' -> b.append('-');
                case '‘', '’' -> b.append('\'');
                case '“', '”' -> b.append('"');
                case '•', '·' -> b.append('-');
                case '…' -> b.append("...");
                case '\t', '\n', '\r' -> b.append(' ');
                default -> {
                    if ((c >= 32 && c <= 126) || (c >= 161 && c <= 255)) b.append(c);
                    else b.append('?');
                }
            }
        }
        return b.toString();
    }

    static float ancho(PDType1Font f, String s, float tam) throws IOException {
        return f.getStringWidth(limpio(s)) / 1000f * tam;
    }

    /** Recorta con puntos suspensivos si el texto no cabe en una línea. */
    static String ajustar(PDType1Font f, String s, float tam, float max) throws IOException {
        String t = limpio(s);
        if (ancho(f, t, tam) <= max) return t;
        while (t.length() > 1 && ancho(f, t + "...", tam) > max) t = t.substring(0, t.length() - 1);
        return t + "...";
    }

    /** Parte un texto en líneas que caben en el ancho dado (máximo {@code maxLineas}; la última se recorta). */
    static List<String> partir(PDType1Font f, String s, float tam, float max, int maxLineas) throws IOException {
        List<String> lineas = new ArrayList<>();
        String[] palabras = limpio(s).trim().split(" +");
        StringBuilder actual = new StringBuilder();
        for (String p : palabras) {
            if (p.isEmpty()) continue;
            String prueba = actual.length() == 0 ? p : actual + " " + p;
            if (ancho(f, prueba, tam) <= max) {
                actual = new StringBuilder(prueba);
            } else {
                if (actual.length() > 0) { lineas.add(actual.toString()); actual = new StringBuilder(); }
                if (ancho(f, p, tam) > max) {            // palabra más larga que la línea
                    String trozo = p;
                    while (trozo.length() > 1 && ancho(f, trozo, tam) > max) trozo = trozo.substring(0, trozo.length() - 1);
                    lineas.add(trozo);
                    String resto = p.substring(trozo.length());
                    actual = new StringBuilder(resto);
                } else {
                    actual = new StringBuilder(p);
                }
            }
        }
        if (actual.length() > 0) lineas.add(actual.toString());
        if (lineas.isEmpty()) lineas.add("");
        if (lineas.size() > maxLineas) {
            List<String> corto = new ArrayList<>(lineas.subList(0, maxLineas));
            corto.set(maxLineas - 1, ajustar(f, corto.get(maxLineas - 1) + " " + String.join(" ", lineas.subList(maxLineas, lineas.size())), tam, max));
            return corto;
        }
        return lineas;
    }

    // ------------------------------------------------------------------ formatos
    /** 1.234.567,00 (pesos colombianos, sin símbolo). */
    static String numero2(BigDecimal v) {
        BigDecimal x = (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP);
        return String.format(CO, "%,.2f", x);
    }

    /** $ 1.234.567,00 */
    static String dinero(BigDecimal v) {
        return "$ " + numero2(v);
    }

    static BigDecimal aDecimal(Object o) {
        if (o instanceof BigDecimal b) return b;
        if (o instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        try { return new BigDecimal(String.valueOf(o).trim()); } catch (Exception e) { return BigDecimal.ZERO; }
    }

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", CO);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy", CO);
    private static final DateTimeFormatter FECHA_LARGA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", CO);

    static String ahora() { return LocalDateTime.now(ZONA).format(FECHA_HORA); }

    static String fechaLarga(Object o) {
        if (o == null) return "-";
        if (o instanceof java.sql.Date d) return d.toLocalDate().format(FECHA_LARGA);
        if (o instanceof LocalDate d) return d.format(FECHA_LARGA);
        if (o instanceof Timestamp t) return t.toLocalDateTime().format(FECHA_LARGA);
        if (o instanceof LocalDateTime t) return t.format(FECHA_LARGA);
        String s = String.valueOf(o);
        if (s.matches("\\d{4}-\\d{2}-\\d{2}.*")) return LocalDate.parse(s.substring(0, 10)).format(FECHA_LARGA);
        return s;
    }

    /** Convierte 2026-12-04 21:02 en 04/12/2026 21:02; deja intacto lo que no sea una fecha. */
    static String fechaCorta(Object o) {
        if (o == null) return "";
        if (o instanceof java.sql.Date d) return d.toLocalDate().format(FECHA);
        if (o instanceof LocalDate d) return d.format(FECHA);
        if (o instanceof Timestamp t) return t.toLocalDateTime().format(FECHA_HORA);
        if (o instanceof LocalDateTime t) return t.format(FECHA_HORA);
        String s = String.valueOf(o);
        if (s.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}.*")) return s.substring(8, 10) + "/" + s.substring(5, 7) + "/" + s.substring(0, 4) + " " + s.substring(11, 16);
        if (s.matches("\\d{4}-\\d{2}-\\d{2}")) return s.substring(8, 10) + "/" + s.substring(5, 7) + "/" + s.substring(0, 4);
        if (s.matches("\\d{4}-\\d{2}")) return s.substring(5, 7) + "/" + s.substring(0, 4);
        return s;
    }

    /** CONFIRMADO -> Confirmado; EN_EJECUCION -> En ejecucion (solo se quitan guiones bajos y se capitaliza). */
    static String estadoLegible(String s) {
        if (s == null || s.isBlank()) return "";
        String t = s.replace('_', ' ').toLowerCase(CO).trim();
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    static Color colorEstado(String s) {
        String e = s == null ? "" : s.toUpperCase(CO);
        if (e.matches(".*(CONFIRM|APROB|FINALIZ|COMPLET|PAGAD|DISTRIB|TRANSFERID|ENVIAD).*")) return VERDE;
        if (e.matches(".*(RECHAZ|CANCEL|FALL|ERROR|VENC|EXPIR).*")) return ROJO;
        if (e.matches(".*(PEND|PROCESO|REVIS|ABON|EJECUC|PARCIAL).*")) return AMBAR;
        return TEXTO;
    }

    // ------------------------------------------------------------------ dibujo
    /** Envoltorio sencillo sobre el flujo de contenido de una página. */
    static final class Pincel {
        final PDPageContentStream cs;

        Pincel(PDPageContentStream cs) { this.cs = cs; }

        void texto(String s, float x, float y, PDType1Font f, float tam, Color c) throws IOException {
            cs.beginText();
            cs.setFont(f, tam);
            cs.setNonStrokingColor(c);
            cs.newLineAtOffset(x, y);
            cs.showText(limpio(s));
            cs.endText();
        }

        void textoDerecha(String s, float xDerecha, float y, PDType1Font f, float tam, Color c) throws IOException {
            texto(s, xDerecha - ancho(f, s, tam), y, f, tam, c);
        }

        void textoCentro(String s, float xCentro, float y, PDType1Font f, float tam, Color c) throws IOException {
            texto(s, xCentro - ancho(f, s, tam) / 2f, y, f, tam, c);
        }

        void rect(float x, float y, float w, float h, Color c) throws IOException {
            cs.setNonStrokingColor(c);
            cs.addRect(x, y, w, h);
            cs.fill();
        }

        /** Rectángulo con relleno y borde fino. */
        void caja(float x, float y, float w, float h, Color relleno, Color borde) throws IOException {
            rect(x, y, w, h, relleno);
            cs.setStrokingColor(borde);
            cs.setLineWidth(0.6f);
            cs.addRect(x, y, w, h);
            cs.stroke();
        }

        void linea(float x1, float y1, float x2, float y2, Color c, float grosor) throws IOException {
            cs.setStrokingColor(c);
            cs.setLineWidth(grosor);
            cs.moveTo(x1, y1);
            cs.lineTo(x2, y2);
            cs.stroke();
        }
    }

    /**
     * Pie de página en todas las hojas: línea, texto de la marca y "Página X de N".
     * Se aplica al final, cuando ya se conoce el total de páginas.
     */
    static void numerarYPie(PDDocument doc, String pie) throws IOException {
        int total = doc.getNumberOfPages();
        for (int i = 0; i < total; i++) {
            PDPage p = doc.getPage(i);
            float w = p.getMediaBox().getWidth();
            try (PDPageContentStream cs = new PDPageContentStream(doc, p, PDPageContentStream.AppendMode.APPEND, true, true)) {
                Pincel g = new Pincel(cs);
                g.linea(30, 30, w - 30, 30, LINEA, 0.7f);
                g.texto(pie, 30, 17, NORMAL, 7.5f, GRIS);
                g.textoDerecha("Página " + (i + 1) + " de " + total, w - 30, 17, NEGRITA, 7.5f, MORADO);
            }
        }
    }

    /** Solo "Página X de N" abajo a la derecha (para documentos que ya traen su propio pie). */
    static void numerarPaginas(PDDocument doc) throws IOException {
        int total = doc.getNumberOfPages();
        for (int i = 0; i < total; i++) {
            PDPage p = doc.getPage(i);
            float w = p.getMediaBox().getWidth();
            try (PDPageContentStream cs = new PDPageContentStream(doc, p, PDPageContentStream.AppendMode.APPEND, true, true)) {
                new Pincel(cs).textoDerecha("Página " + (i + 1) + " de " + total, w - 48, 25, NEGRITA, 8, MORADO);
            }
        }
    }
}
