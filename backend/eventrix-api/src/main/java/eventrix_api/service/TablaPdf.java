package eventrix_api.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static eventrix_api.service.PdfKit.*;

/**
 * Reporte financiero en PDF horizontal (A4): encabezado de marca,
 * resumen del reporte y tabla con filas alternas. El contenido es el del reporte; solo cambia su presentación.
 * Los encabezados de la tabla se repiten en cada página.
 */
final class TablaPdf {

    private TablaPdf() { }

    private static final float MARGEN = 30f;
    private static final float PIE = 44f;   // espacio reservado abajo para el pie de página

    // ------------------------------------------------------------------ tipos de columna
    private enum Tipo { TEXTO, DINERO, ENTERO, ID, FECHA, ESTADO }

    private static boolean esId(String enc) {
        return enc.matches("(?i)^(n°|pago|reserva|liquidaci.n|transferencia|factura|id)$");
    }

    private static Tipo tipoColumna(String encabezado, List<List<Object>> filas, int col) {
        if (encabezado.equalsIgnoreCase("Estado") || encabezado.equalsIgnoreCase("Tipo")) return Tipo.ESTADO;
        if (encabezado.matches("(?i).*(fecha|^mes$).*")) return Tipo.FECHA;
        for (List<Object> f : filas) {
            if (col >= f.size() || f.get(col) == null) continue;
            Object v = f.get(col);
            if (v instanceof BigDecimal || v instanceof Double || v instanceof Float) return Tipo.DINERO;
            if (v instanceof Number) return esId(encabezado) ? Tipo.ID : Tipo.ENTERO;
            break;
        }
        return Tipo.TEXTO;
    }

    private static String celda(Object v, Tipo t) {
        if (v == null) return "";
        return switch (t) {
            case DINERO -> numero2(aDecimal(v));
            default -> String.valueOf(v);
        };
    }

    // ------------------------------------------------------------------ estado de dibujo
    private static final class Lienzo {
        final PDDocument doc;
        final PDRectangle tam;
        final String titulo;
        PDPageContentStream cs;
        Pincel g;
        float y;

        Lienzo(PDDocument doc, PDRectangle tam, String titulo) {
            this.doc = doc;
            this.tam = tam;
            this.titulo = titulo;
        }

        void pagina(boolean primera) throws IOException {
            if (cs != null) cs.close();
            PDPage p = new PDPage(tam);
            doc.addPage(p);
            cs = new PDPageContentStream(doc, p);
            g = new Pincel(cs);
            float w = tam.getWidth(), h = tam.getHeight();
            if (primera) {
                g.rect(0, h - 64, w, 64, MORADO);
                g.rect(0, h - 67, w, 3, DORADO);
                g.texto("EVENTRIX", MARGEN, h - 36, NEGRITA, 21, BLANCO);
                g.texto("Gestión de Eventos", MARGEN, h - 51, NORMAL, 8.5f, DORADO);
                g.textoDerecha("Generado: " + ahora(), w - MARGEN, h - 36, NORMAL, 9, BLANCO);
                y = h - 67 - 26;
            } else {
                g.rect(0, h - 30, w, 30, MORADO);
                g.rect(0, h - 32, w, 2, DORADO);
                g.texto("EVENTRIX  |  " + titulo, MARGEN, h - 20, NEGRITA, 9, BLANCO);
                g.textoDerecha("Generado el " + ahora(), w - MARGEN, h - 20, NORMAL, 8, BLANCO);
                y = h - 32 - 20;
            }
        }

        void asegurar(float alto) throws IOException {
            if (y - alto < PIE) pagina(false);
        }

        void cerrar() throws IOException {
            if (cs != null) { cs.close(); cs = null; }
        }
    }

    // ------------------------------------------------------------------ API
    static byte[] generar(String titulo, List<String[]> resumen, List<String> columnas, List<List<Object>> filas) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDRectangle tam = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
            float disponible = tam.getWidth() - 2 * MARGEN;
            Lienzo l = new Lienzo(doc, tam, titulo);
            l.pagina(true);

            // ---- título
            l.g.texto(titulo, MARGEN, l.y, NEGRITA, 17, MORADO);
            l.y -= 8;
            l.g.linea(MARGEN, l.y, MARGEN + 46, l.y, DORADO, 2.2f);
            l.y -= 18;

            // ---- resumen (las mismas líneas "concepto: valor" de siempre, mejor presentadas)
            if (resumen != null && !resumen.isEmpty()) {
                List<String[]> filasResumen = new ArrayList<>();
                String filtros = null;
                for (String[] par : resumen) {
                    if ("Filtros".equalsIgnoreCase(par[0])) filtros = par[1];
                    else filasResumen.add(par);
                }
                int columnasPanel = filasResumen.size() > 4 ? 2 : 1;
                int porColumna = (int) Math.ceil(filasResumen.size() / (double) columnasPanel);
                float altoFila = 15f;
                float alto = 14 + (filtros != null ? altoFila + 4 : 0) + porColumna * altoFila;
                l.asegurar(alto + 10);
                l.g.rect(MARGEN, l.y - alto + 6, disponible, alto, FONDO);
                l.g.rect(MARGEN, l.y - alto + 6, 3.5f, alto, DORADO);
                float yy = l.y - 8;
                if (filtros != null) {
                    l.g.texto("Filtros: ", MARGEN + 14, yy, NEGRITA, 8.5f, MORADO);
                    l.g.texto(ajustar(NORMAL, filtros, 8.5f, disponible - 80), MARGEN + 14 + ancho(NEGRITA, "Filtros: ", 8.5f), yy, NORMAL, 8.5f, TEXTO);
                    yy -= altoFila + 4;
                }
                float anchoCol = (disponible - 28) / columnasPanel;
                for (int i = 0; i < filasResumen.size(); i++) {
                    int col = i / porColumna, fila = i % porColumna;
                    float x0 = MARGEN + 14 + col * anchoCol;
                    float x1 = x0 + anchoCol - (columnasPanel > 1 && col == 0 ? 26 : 0);
                    float y1 = yy - fila * altoFila;
                    String valor = filasResumen.get(i)[1];
                    if (valor != null && valor.matches("-?\\d+\\.\\d{2}")) valor = numero2(new BigDecimal(valor));
                    l.g.texto(ajustar(NORMAL, filasResumen.get(i)[0], 8.5f, x1 - x0 - 110), x0, y1, NORMAL, 8.5f, GRIS);
                    l.g.textoDerecha(valor == null ? "" : valor, x1, y1, NEGRITA, 9, MORADO);
                }
                l.y -= alto + 14;
            }

            // ---- tabla
            dibujarTabla(l, disponible, columnas, filas == null ? List.of() : filas);

            l.cerrar();
            numerarYPie(doc, "EVENTRIX  -  Reporte generado automáticamente por la plataforma.");
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No fue posible generar el archivo PDF.", e);
        }
    }

    // ------------------------------------------------------------------ tabla
    private static void dibujarTabla(Lienzo l, float disponible, List<String> columnas,
                                     List<List<Object>> filas) throws IOException {
        int n = Math.max(1, columnas.size());
        float tamTxt = n > 10 ? 7f : 7.8f;
        float pad = 4f;

        Tipo[] tipo = new Tipo[n];
        for (int i = 0; i < n; i++) tipo[i] = tipoColumna(columnas.get(i), filas, i);

        // anchos: las columnas cortas conservan su ancho natural; las de texto se reparten el resto
        float[] natural = new float[n];
        for (int i = 0; i < n; i++) {
            float palabra = 0;                                   // la palabra más larga del encabezado debe caber
            for (String p : columnas.get(i).split(" ")) palabra = Math.max(palabra, ancho(NEGRITA, p, tamTxt));
            float max = palabra;
            int limite = Math.min(150, filas.size());
            for (int r = 0; r < limite; r++) {
                List<Object> f = filas.get(r);
                if (i < f.size()) max = Math.max(max, ancho(NORMAL, celda(f.get(i), tipo[i]), tamTxt));
            }
            natural[i] = Math.max(palabra, max) + 2 * pad;
            float tope = tipo[i] == Tipo.TEXTO ? 150f : 96f;
            natural[i] = Math.min(natural[i], Math.max(tope, palabra + 2 * pad));
        }
        float[] w = natural.clone();
        float suma = suma(w);
        if (suma > disponible) {
            float fijas = 0, textos = 0;
            for (int i = 0; i < n; i++) { if (tipo[i] == Tipo.TEXTO) textos += natural[i]; else fijas += natural[i]; }
            float restante = disponible - fijas;
            if (textos > 0 && restante > 40f * n / 3f) {
                float esc = restante / textos;
                for (int i = 0; i < n; i++) if (tipo[i] == Tipo.TEXTO) w[i] = Math.max(natural[i] * esc, 44f);
            }
            suma = suma(w);
            if (suma > disponible) { float esc = disponible / suma; for (int i = 0; i < n; i++) w[i] *= esc; }
        } else if (suma < disponible) {                          // sobra espacio: se reparte entre las columnas de texto
            float textos = 0;
            for (int i = 0; i < n; i++) if (tipo[i] == Tipo.TEXTO) textos += natural[i];
            float extra = disponible - suma;
            for (int i = 0; i < n; i++) {
                if (textos > 0) { if (tipo[i] == Tipo.TEXTO) w[i] += extra * natural[i] / textos; }
                else w[i] += extra / n;
            }
        }

        dibujarEncabezado(l, columnas, tipo, w, tamTxt, pad);

        if (filas.isEmpty()) {
            l.asegurar(48);
            l.g.caja(MARGEN, l.y - 36, disponible, 40, FONDO, LINEA);
            l.g.textoCentro("No hay registros para los criterios seleccionados.", MARGEN + disponible / 2, l.y - 20, NORMAL, 9.5f, GRIS);
            l.y -= 48;
            return;
        }

        float interlinea = tamTxt + 2.4f;
        int idx = 0;
        for (List<Object> f : filas) {
            List<List<String>> lineasCelda = new ArrayList<>();
            int maxLin = 1;
            for (int i = 0; i < n; i++) {
                Object v = i < f.size() ? f.get(i) : null;
                String s = celda(v, tipo[i]);
                int lim = tipo[i] == Tipo.TEXTO || tipo[i] == Tipo.ESTADO ? 2 : 1;
                List<String> ln = lim == 1 ? List.of(ajustar(NORMAL, s, tamTxt, w[i] - 2 * pad)) : partir(NORMAL, s, tamTxt, w[i] - 2 * pad, lim);
                lineasCelda.add(ln);
                maxLin = Math.max(maxLin, ln.size());
            }
            float alto = maxLin * interlinea + 7;
            if (l.y - alto < PIE) {
                l.pagina(false);
                dibujarEncabezado(l, columnas, tipo, w, tamTxt, pad);
            }
            if (idx % 2 == 1) l.g.rect(MARGEN, l.y - alto, disponible, alto, FONDO);
            float x = MARGEN;
            for (int i = 0; i < n; i++) {
                List<String> ln = lineasCelda.get(i);
                for (int k = 0; k < ln.size(); k++) {
                    float py = l.y - 5 - tamTxt - k * interlinea + 2.5f;
                    String s = ln.get(k);
                    PDType1Font fuente = NORMAL;
                    Color color = TEXTO;
                    if (tipo[i] == Tipo.ESTADO) { fuente = NEGRITA; color = colorEstado(String.valueOf(f.get(i))); }
                    float px = switch (tipo[i]) {
                        case DINERO, ENTERO -> x + w[i] - pad - ancho(fuente, s, tamTxt);
                        case ID -> x + (w[i] - ancho(fuente, s, tamTxt)) / 2f;
                        default -> x + pad;
                    };
                    l.g.texto(s, px, py, fuente, tamTxt, color);
                }
                x += w[i];
            }
            l.y -= alto;
            l.g.linea(MARGEN, l.y, MARGEN + disponible, l.y, LINEA, 0.4f);
            idx++;
        }

        l.y -= 6;
    }

    private static void dibujarEncabezado(Lienzo l, List<String> columnas, Tipo[] tipo, float[] w,
                                          float tam, float pad) throws IOException {
        int n = Math.max(1, columnas.size());
        List<List<String>> lineas = new ArrayList<>();
        int max = 1;
        for (int i = 0; i < n; i++) {
            List<String> ln = partir(NEGRITA, columnas.get(i), tam, w[i] - 2 * pad, 2);
            lineas.add(ln);
            max = Math.max(max, ln.size());
        }
        float alto = max * (tam + 2.4f) + 9;
        l.asegurar(alto + 30);
        l.g.rect(MARGEN, l.y - alto, suma(w), alto, MORADO);
        float x = MARGEN;
        for (int i = 0; i < n; i++) {
            List<String> ln = lineas.get(i);
            for (int k = 0; k < ln.size(); k++) {
                float py = l.y - 5 - tam - k * (tam + 2.4f) + 2.5f;
                String s = ln.get(k);
                float px = switch (tipo[i]) {
                    case DINERO, ENTERO -> x + w[i] - pad - ancho(NEGRITA, s, tam);
                    case ID -> x + (w[i] - ancho(NEGRITA, s, tam)) / 2f;
                    default -> x + pad;
                };
                l.g.texto(s, px, py, NEGRITA, tam, BLANCO);
            }
            x += w[i];
        }
        l.y -= alto;
    }

    private static float suma(float[] a) {
        float s = 0;
        for (float v : a) s += v;
        return s;
    }
}
