package eventrix_api.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Generador minimo de archivos .xlsx (Excel) sin dependencias externas.
 * Una hoja: titulo, bloque de resumen, encabezados en negrita y filas de datos.
 * Los numeros se guardan como numeros reales (se pueden sumar en Excel).
 */
public final class XlsxWriter {

    private XlsxWriter() { }

    private static String esc(String s) {
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&' -> b.append("&amp;");
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '"' -> b.append("&quot;");
                default -> {
                    // XML 1.0 no admite la mayoria de caracteres de control
                    if (c >= 0x20 || c == '\t' || c == '\n' || c == '\r') b.append(c);
                }
            }
        }
        return b.toString();
    }

    static String columna(int i) {
        StringBuilder s = new StringBuilder();
        int n = i + 1;
        while (n > 0) { int r = (n - 1) % 26; s.insert(0, (char) ('A' + r)); n = (n - 1) / 26; }
        return s.toString();
    }

    private static void celda(StringBuilder x, int col, int fila, Object v, int estilo) {
        String ref = columna(col) + fila;
        if (v == null) return;
        if (v instanceof Number n && !(v instanceof Double d && (d.isNaN() || d.isInfinite()))) {
            String num = v instanceof BigDecimal bd ? bd.toPlainString() : n.toString();
            x.append("<c r=\"").append(ref).append("\"").append(estilo > 0 ? " s=\"" + estilo + "\"" : "").append("><v>").append(num).append("</v></c>");
        } else {
            x.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"").append(estilo > 0 ? " s=\"" + estilo + "\"" : "")
             .append("><is><t xml:space=\"preserve\">").append(esc(String.valueOf(v))).append("</t></is></c>");
        }
    }

    public static byte[] escribir(String nombreHoja, String titulo, List<String[]> resumen,
                                  List<String> columnas, List<List<Object>> filas) {
        String hoja = nombreHoja == null ? "Reporte" : nombreHoja.replaceAll("[\\\\/?*\\[\\]:]", " ").trim();
        if (hoja.isEmpty()) hoja = "Reporte";
        if (hoja.length() > 31) hoja = hoja.substring(0, 31);

        StringBuilder x = new StringBuilder();
        x.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        x.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">");
        x.append("<cols>");
        for (int i = 0; i < Math.max(1, columnas.size()); i++)
            x.append("<col min=\"").append(i + 1).append("\" max=\"").append(i + 1).append("\" width=\"").append(i == 0 ? 22 : 18).append("\" customWidth=\"1\"/>");
        x.append("</cols><sheetData>");
        int fila = 1;
        x.append("<row r=\"").append(fila).append("\">"); celda(x, 0, fila, titulo, 1); x.append("</row>"); fila++;
        if (resumen != null) {
            for (String[] par : resumen) {
                x.append("<row r=\"").append(fila).append("\">");
                celda(x, 0, fila, par[0], 1);
                celda(x, 1, fila, par[1], 0);
                x.append("</row>"); fila++;
            }
        }
        fila++; // fila vacia
        x.append("<row r=\"").append(fila).append("\">");
        for (int i = 0; i < columnas.size(); i++) celda(x, i, fila, columnas.get(i), 1);
        x.append("</row>"); fila++;
        for (List<Object> f : filas) {
            x.append("<row r=\"").append(fila).append("\">");
            for (int i = 0; i < f.size(); i++) celda(x, i, fila, f.get(i), 0);
            x.append("</row>"); fila++;
        }
        x.append("</sheetData></worksheet>");

        String contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
            + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
            + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
            + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
            + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
            + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
            + "</Types>";
        String rels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
            + "</Relationships>";
        String workbook = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
            + "<sheets><sheet name=\"" + esc(hoja) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";
        String workbookRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
            + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
            + "</Relationships>";
        String styles = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
            + "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>"
            + "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills>"
            + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
            + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
            + "<cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
            + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/></cellXfs>"
            + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
            + "</styleSheet>";

        try (ByteArrayOutputStream out = new ByteArrayOutputStream(); ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            poner(zip, "[Content_Types].xml", contentTypes);
            poner(zip, "_rels/.rels", rels);
            poner(zip, "xl/workbook.xml", workbook);
            poner(zip, "xl/_rels/workbook.xml.rels", workbookRels);
            poner(zip, "xl/styles.xml", styles);
            poner(zip, "xl/worksheets/sheet1.xml", x.toString());
            zip.finish();
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No fue posible generar el archivo Excel.", e);
        }
    }

    private static void poner(ZipOutputStream zip, String nombre, String contenido) throws IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(contenido.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
