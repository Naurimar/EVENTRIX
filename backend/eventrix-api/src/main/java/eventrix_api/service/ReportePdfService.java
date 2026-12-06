package eventrix_api.service;

import eventrix_api.model.ResumenReporte;
import eventrix_api.service.CrecimientoAnalitica.Escenario;
import eventrix_api.service.CrecimientoAnalitica.Estrategia;
import eventrix_api.service.CrecimientoAnalitica.Resultado;
import eventrix_api.service.PdfKit.Pincel;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reporte general de analítica en PDF: cinco láminas con el diseño de EVENTRIX
 * (portada, indicadores, análisis detallado, estadísticas complementarias y proyección).
 * La información es la del resumen; la proyección y las estrategias se calculan con las
 * estadísticas actuales (ver {@link CrecimientoAnalitica}).
 */
@Service
public class ReportePdfService {

    // Tamaño de lámina: mismas proporciones que el diseño de la portada.
    private static final float W = 595f;
    private static final float H = 693.2f;
    private static final float CAB = 41.8f;     // alto de la cabecera de imagen
    private static final float PIE = 29.5f;     // alto del pie de imagen
    private static final int TOTAL_LAMINAS = 5;
    private static final float MARGEN = 24;
    private static final float ANCHO = W - 2 * MARGEN;
    private static final float TOPE = 632;      // borde superior del contenido

    private static final PDType1Font N = PdfKit.NORMAL;
    private static final PDType1Font B = PdfKit.NEGRITA;

    private static final Color MORADO = PdfKit.MORADO;
    private static final Color VIOLETA = PdfKit.VIOLETA;
    private static final Color DORADO = PdfKit.DORADO;
    private static final Color TEXTO = PdfKit.TEXTO;
    private static final Color GRIS = PdfKit.GRIS;
    private static final Color BLANCO = PdfKit.BLANCO;
    private static final Color TINTA = new Color(30, 12, 70);

    private final NumberFormat formatoNumero =
            NumberFormat.getNumberInstance(new Locale("es", "CO"));

    /** Imágenes de diseño cargadas para un documento. */
    private static final class Recursos {
        PDImageXObject portada, cabecera, pie;
    }

    // ==========================================
    // GENERAR DOCUMENTO PDF
    // ==========================================

    public byte[] generarPdf(ResumenReporte resumen) throws IOException {

        formatoNumero.setMaximumFractionDigits(0);

        try (PDDocument documento = new PDDocument();
             ByteArrayOutputStream salida = new ByteArrayOutputStream()) {

            Recursos r = new Recursos();
            r.portada = PdfImagenes.cargar(documento, "portada.jpg");
            r.cabecera = PdfImagenes.cargar(documento, "lamina_cabecera.png");
            r.pie = PdfImagenes.cargar(documento, "lamina_pie.png");

            laminaPortada(documento, resumen, r);
            laminaIndicadores(documento, resumen, r);
            laminaDetalle(documento, resumen, r);
            laminaComplementarias(documento, resumen, r);
            laminaProyeccion(documento, resumen, r);

            documento.save(salida);
            return salida.toByteArray();
        }
    }

    private PDPage nuevaPagina(PDDocument doc) {
        PDPage pagina = new PDPage(new PDRectangle(W, H));
        doc.addPage(pagina);
        return pagina;
    }

    // ==========================================
    // LÁMINA 1: PORTADA
    // ==========================================

    private void laminaPortada(PDDocument doc, ResumenReporte resumen, Recursos r) throws IOException {
        PDPage pagina = nuevaPagina(doc);

        try (PDPageContentStream cs = new PDPageContentStream(doc, pagina)) {
            Pincel g = new Pincel(cs);

            if (r.portada != null) {
                cs.drawImage(r.portada, 0, 0, W, H);
                // La imagen trae "Fecha de Generación:"; el valor se escribe con la fecha real.
                g.texto(formatearFecha(resumen.getFechaGeneracion()), 202, 124, B, 14.5f, TINTA);
            } else {
                PdfDibujo.fondoLamina(g, W, H);
                PdfDibujo.elipse(g, W / 2, H - 90, 300, 130, MORADO);
                g.textoCentro("EVENTRIX", W / 2, H - 100, B, 34, BLANCO);
                g.textoCentro("Reporte General", W / 2, 400, B, 34, MORADO);
                g.textoCentro("de Analítica", W / 2, 360, B, 34, MORADO);
                g.textoCentro("Eventos, reservas, proveedores e invitados", W / 2, 320, B, 12, VIOLETA);
                g.texto("Fecha de generación:", 80, 160, N, 10, GRIS);
                g.texto(formatearFecha(resumen.getFechaGeneracion()), 80, 142, B, 14, MORADO);
            }
        }
    }

    // ==========================================
    // LÁMINA 2: INDICADORES PRINCIPALES
    // ==========================================

    private void laminaIndicadores(PDDocument doc, ResumenReporte resumen, Recursos r) throws IOException {
        PDPage pagina = nuevaPagina(doc);

        Map<String, Object> reservas = resumen.getReservas();
        Map<String, Object> proveedores = resumen.getProveedores();
        Map<String, Object> invitados = resumen.getInvitados();

        try (PDPageContentStream cs = new PDPageContentStream(doc, pagina)) {
            Pincel g = new Pincel(cs);
            marco(g, r, 2);
            titulo(g, "barras", "Indicadores Principales", "Resumen general del sistema");

            String[][] indicadores = {
                    {"calendario", "Total de eventos", formatearNumero(resumen.getTotalEventos())},
                    {"calendarioCheck", "Total de reservas", formatearNumero(obtenerNumero(reservas, "totalReservas"))},
                    {"personas", "Invitados estimados en eventos", formatearNumero(resumen.getTotalInvitados())},
                    {"maletin", "Proveedores registrados", formatearNumero(obtenerNumero(proveedores, "totalProveedores"))},
                    {"monedas", "Presupuesto total", formatearMoneda(resumen.getPresupuestoTotal())},
                    {"estrella", "Presupuesto promedio", formatearMoneda(resumen.getPresupuestoPromedio())},
                    {"check", "Proveedores activos", formatearNumero(obtenerNumero(proveedores, "proveedoresActivos"))},
                    {"usuario", "Invitados registrados", formatearNumero(obtenerNumero(invitados, "totalInvitadosRegistrados"))}
            };

            float ancho = (ANCHO - 3 * 10) / 4f;
            float alto = 90;
            for (int i = 0; i < indicadores.length; i++) {
                int col = i % 4, fila = i / 4;
                float x = MARGEN + col * (ancho + 10);
                float y = TOPE - 60 - alto - fila * (alto + 10);
                PdfDibujo.tarjeta(g, x, y, ancho, alto, 12);
                PdfDibujo.icono(g, indicadores[i][0], x + ancho / 2, y + alto - 21, 24, VIOLETA, PdfDibujo.TARJETA);

                String valor = indicadores[i][2];
                float tam = tamanoQueCabe(B, valor, 20, 9.5f, ancho - 14);
                g.textoCentro(valor, x + ancho / 2, y + alto - 54, B, tam, TINTA);

                List<String> lineas = PdfKit.partir(N, indicadores[i][1], 8.5f, ancho - 14, 2);
                float base = lineas.size() == 1 ? y + 15 : y + 22;
                for (String l : lineas) {
                    g.textoCentro(l, x + ancho / 2, base, N, 8.5f, GRIS);
                    base -= 10.5f;
                }
            }

            float yTitulo = TOPE - 60 - 2 * alto - 10 - 30;
            PdfDibujo.info(g, MARGEN + 10, yTitulo + 4, 20, VIOLETA, PdfDibujo.LILA_FONDO);
            g.texto("Análisis de Eventos", MARGEN + 28, yTitulo, B, 14, TINTA);
            g.texto("Los indicadores reflejan la información disponible en el resumen almacenado en MongoDB.",
                    MARGEN + 28, yTitulo - 14, N, 8, GRIS);

            float panelTop = yTitulo - 28;
            panelDonut(g, MARGEN, 46, ANCHO, panelTop - 46, "Eventos por estado",
                    resumen.getEventosPorEstado(), "Eventos");
        }
    }

    // ==========================================
    // LÁMINA 3: ANÁLISIS DETALLADO
    // ==========================================

    private void laminaDetalle(PDDocument doc, ResumenReporte resumen, Recursos r) throws IOException {
        PDPage pagina = nuevaPagina(doc);

        try (PDPageContentStream cs = new PDPageContentStream(doc, pagina)) {
            Pincel g = new Pincel(cs);
            marco(g, r, 3);
            titulo(g, "calendario", "Análisis Detallado", null);

            float mitad = (ANCHO - 12) / 2f;
            float x2 = MARGEN + mitad + 12;

            float h1 = 214;
            float y1 = TOPE - 52 - h1;
            panelDonut(g, MARGEN, y1, mitad, h1, "Eventos por tipo", resumen.getEventosPorTipo(), "Eventos");
            panelBarrasMes(g, x2, y1, mitad, h1, "Eventos por mes", resumen.getEventosPorMes());

            float h2 = 160;
            float y2 = y1 - 12 - h2;
            panelLista(g, MARGEN, y2, mitad, h2, "calendarioCheck", "Análisis de Reservas",
                    "Reservas por estado", obtenerMapa(resumen.getReservas(), "reservasPorEstado"));
            panelLista(g, x2, y2, mitad, h2, "maletin", "Análisis de Proveedores",
                    "Proveedores por categoría", obtenerMapa(resumen.getProveedores(), "proveedoresPorCategoria"));

            float h3 = y2 - 12 - 46;
            panelLista(g, MARGEN, 46, ANCHO, h3, "personas", "Análisis de Invitados",
                    "Invitados registrados por estado", obtenerMapa(resumen.getInvitados(), "invitadosPorEstado"));
        }
    }

    // ==========================================
    // LÁMINA 4: ESTADÍSTICAS COMPLEMENTARIAS
    // ==========================================

    private void laminaComplementarias(PDDocument doc, ResumenReporte resumen, Recursos r) throws IOException {
        PDPage pagina = nuevaPagina(doc);

        Map<String, Object> reservas = resumen.getReservas();
        Map<String, Object> proveedores = resumen.getProveedores();
        Map<String, Object> invitados = resumen.getInvitados();

        try (PDPageContentStream cs = new PDPageContentStream(doc, pagina)) {
            Pincel g = new Pincel(cs);
            marco(g, r, 4);
            titulo(g, "tendencia", "Estadísticas Complementarias", null);

            String[][] datos = {
                    {"monedas", "Costo total de reservas", formatearMoneda(obtenerValor(reservas, "costoTotalReservas"))},
                    {"barras", "Costo promedio por reserva", formatearMoneda(obtenerValor(reservas, "costoPromedioReserva"))},
                    {"usuario", "Proveedores inactivos", formatearNumero(obtenerNumero(proveedores, "proveedoresInactivos"))},
                    {"estrella", "Calificación promedio de proveedores", formatearDecimal(obtenerValor(proveedores, "calificacionPromedio"))},
                    {"personas", "Invitados asociados a eventos", formatearNumero(obtenerNumero(invitados, "totalInvitadosAsociados"))},
                    {"calendarioCheck", "Eventos con invitados asociados", formatearNumero(obtenerNumero(invitados, "eventosConInvitados"))}
            };

            float fila = 50;
            float h = fila * datos.length;
            float y = TOPE - 52 - h;
            PdfDibujo.tarjeta(g, MARGEN, y, ANCHO, h, 14);
            for (int i = 0; i < datos.length; i++) {
                float top = y + h - i * fila;
                float cy = top - fila / 2;
                PdfDibujo.icono(g, datos[i][0], MARGEN + 34, cy, 26, VIOLETA, PdfDibujo.TARJETA);
                g.texto(datos[i][1], MARGEN + 64, cy - 4, N, 12, TEXTO);
                g.textoDerecha(datos[i][2], MARGEN + ANCHO - 24, cy - 5, B, 14.5f, TINTA);
                if (i < datos.length - 1) {
                    g.linea(MARGEN + 20, top - fila, MARGEN + ANCHO - 20, top - fila, PdfDibujo.LILA_BORDE, 0.8f);
                }
            }

            // Nota sobre los datos
            float ny = 50;
            float nh = y - 14 - ny;
            PdfDibujo.rrect(g, MARGEN + 1.5f, ny - 2, ANCHO, nh, 14, PdfDibujo.LILA_SOMBRA);
            PdfDibujo.rrectBorde(g, MARGEN, ny, ANCHO, nh, 14, PdfDibujo.LILA_SUAVE, PdfDibujo.LILA_BORDE, 0.8f);
            PdfDibujo.icono(g, "bombilla", MARGEN + 52, ny + nh / 2 + 4, 56, DORADO, PdfDibujo.LILA_SUAVE);
            float tx = MARGEN + 100;
            g.texto("Nota sobre los datos", tx, ny + nh - 34, B, 14, TINTA);
            float yy = ny + nh - 56;
            String[] notas = {
                    "Los valores de este documento corresponden al resumen disponible en el momento de su generación.",
                    "Los campos sin registros se presentan sin datos o con valor cero, según la información almacenada en el sistema."
            };
            for (String nota : notas) {
                int lineas = parrafo(g, nota, tx, yy, ANCHO - 100 - 24, N, 10, TEXTO, 13.5f, 4);
                yy -= lineas * 13.5f + 10;
            }
        }
    }

    // ==========================================
    // LÁMINA 5: PROYECCIÓN DE CRECIMIENTO
    // ==========================================

    private void laminaProyeccion(PDDocument doc, ResumenReporte resumen, Recursos r) throws IOException {
        PDPage pagina = nuevaPagina(doc);

        Resultado crecimiento = CrecimientoAnalitica.calcular(
                resumen.getUsuarios(),
                resumen.getEventosPorMes(),
                resumen.getTotalEventos(),
                resumen.getReservas(),
                resumen.getProveedores(),
                resumen.getPerfilesProveedor());

        try (PDPageContentStream cs = new PDPageContentStream(doc, pagina)) {
            Pincel g = new Pincel(cs);
            marco(g, r, 5);
            titulo(g, "tendencia", "Proyección de Crecimiento", "Se recalcula con las estadísticas de cada mes");

            // --- Escenarios ---
            float eh = 138;
            float ey = TOPE - 52 - eh;
            PdfDibujo.tarjeta(g, MARGEN, ey, ANCHO, eh, 14);
            PdfDibujo.icono(g, "tendencia", MARGEN + 24, ey + eh - 21, 20, VIOLETA, PdfDibujo.TARJETA);
            g.texto("Escenarios de captación de usuarios", MARGEN + 42, ey + eh - 25, B, 11.5f, TINTA);

            float cw = (ANCHO - 24 - 24) / 3f;
            for (int i = 0; i < crecimiento.escenarios.size(); i++) {
                Escenario e = crecimiento.escenarios.get(i);
                float cx = MARGEN + 12 + i * (cw + 12);
                float cy = ey + 10;
                float ch = eh - 44;
                PdfDibujo.rrectBorde(g, cx, cy, cw, ch, 10, PdfDibujo.LILA_SUAVE, PdfDibujo.LILA_BORDE, 0.7f);
                g.textoCentro(e.nombre(), cx + cw / 2, cy + ch - 16, B, 10, TINTA);
                g.textoCentro("(" + e.nuevosPorMes() + " usuarios/mes)", cx + cw / 2, cy + ch - 28, N, 8, GRIS);
                PdfDibujo.rrect(g, cx + 14, cy + 32, cw - 28, 32, 16, BLANCO);
                String numero = formatearNumero(e.nuevos());
                float tam = tamanoQueCabe(B, numero, 22, 11, cw - 44);
                g.textoCentro(numero, cx + cw / 2, cy + 42, B, tam, VIOLETA);
                g.textoCentro("nuevos", cx + cw / 2, cy + 20, B, 9, TEXTO);
                g.textoCentro("Total: " + formatearNumero(e.total()) + " usuarios", cx + cw / 2, cy + 7, N, 7, GRIS);
            }

            // --- Estrategias ---
            float sh = 214;
            float sy = ey - 8 - sh;
            PdfDibujo.tarjeta(g, MARGEN, sy, ANCHO, sh, 14);
            PdfDibujo.icono(g, "check", MARGEN + 24, sy + sh - 21, 20, VIOLETA, PdfDibujo.TARJETA);
            g.texto("Estrategias para aumentar los usuarios", MARGEN + 42, sy + sh - 25, B, 11.5f, TINTA);

            float filaH = 35;
            float top = sy + sh - 36;
            for (int i = 0; i < crecimiento.estrategias.size(); i++) {
                Estrategia e = crecimiento.estrategias.get(i);
                float yy = top - i * filaH;
                PdfDibujo.circulo(g, MARGEN + 28, yy - 14, 9, i < 2 ? DORADO : VIOLETA);
                g.textoCentro(String.valueOf(i + 1), MARGEN + 28, yy - 17.5f, B, 9.5f, i < 2 ? MORADO : BLANCO);
                g.texto(PdfKit.ajustar(B, e.titulo(), 9.5f, ANCHO - 70), MARGEN + 46, yy - 8, B, 9.5f, TINTA);
                parrafo(g, e.descripcion(), MARGEN + 46, yy - 19, ANCHO - 66, N, 8, TEXTO, 9.5f, 2);
                if (i < crecimiento.estrategias.size() - 1) {
                    g.linea(MARGEN + 16, yy - filaH + 4, MARGEN + ANCHO - 16, yy - filaH + 4, PdfDibujo.LILA_BORDE, 0.6f);
                }
            }

            // --- Metodología ---
            float mh = 122;
            float my = sy - 8 - mh;
            PdfDibujo.tarjeta(g, MARGEN, my, ANCHO, mh, 14);
            PdfDibujo.icono(g, "engranaje", MARGEN + 24, my + mh - 21, 20, VIOLETA, PdfDibujo.TARJETA);
            g.texto("Metodología de la proyección", MARGEN + 42, my + mh - 25, B, 11.5f, TINTA);

            float textoAncho = ANCHO - 36 - 150;
            float yy = my + mh - 44;
            List<String> notas = new ArrayList<>();
            notas.add("Se estiman nuevos usuarios durante seis meses.");
            notas.add("Son escenarios hipotéticos, no resultados garantizados.");
            String sujeto = crecimiento.serieDeUsuarios ? "registros" : "eventos";
            if (crecimiento.serieDeUsuarios && crecimiento.mesesHistorial > 0) {
                notas.add("Ritmo actual: " + formatearDecimal1(crecimiento.promedioMensual)
                        + " registros por mes (promedio de " + crecimiento.mesesHistorial
                        + (crecimiento.mesesHistorial == 1 ? " mes)." : " meses)."));
            } else {
                notas.add("Aún no hay historial mensual de registros: se parte de "
                        + crecimiento.ritmoBase + " usuarios por mes.");
            }
            if (crecimiento.mesesHistorial >= 2) {
                String signo = crecimiento.variacion > 0 ? "+" : "";
                notas.add("Tendencia de " + sujeto + ": " + crecimiento.tendencia + " (" + signo
                        + Math.round(crecimiento.variacion) + " % frente al periodo anterior).");
            } else {
                notas.add("Tendencia de " + sujeto + ": " + crecimiento.tendencia + ".");
            }
            notas.add("Moderado y optimista multiplican el ritmo por 2 y por 3; las estrategias se reordenan cada mes.");
            for (String nota : notas) {
                int lineas = parrafo(g, nota, MARGEN + 18, yy, textoAncho, N, 8, TEXTO, 9.5f, 2);
                yy -= lineas * 9.5f + 4;
            }

            float gx = MARGEN + ANCHO - 150, gy = my + 10, gw = 132, gh = mh - 46;
            g.texto(crecimiento.serieDeUsuarios ? "Registros por mes" : "Eventos por mes", gx, my + mh - 40, B, 8.5f, TINTA);
            miniBarras(g, gx, gy, gw, gh, crecimiento.etiquetas, crecimiento.valores);

            // --- Cierre ---
            float bh = 44;
            float by = my - 8 - bh;
            PdfDibujo.rrect(g, MARGEN, by, ANCHO, bh, 14, MORADO);
            PdfDibujo.rrectLinea(g, MARGEN + 3, by + 3, ANCHO - 6, bh - 6, 11, DORADO, 0.8f);
            PdfDibujo.logo(g, MARGEN + 32, by + bh / 2, 28, DORADO, MORADO);
            g.texto("EVENTRIX", MARGEN + 58, by + 24, B, 15, BLANCO);
            g.texto("Crece junto a ti", MARGEN + 58, by + 11, N, 9.5f, new Color(225, 210, 245));
            PdfDibujo.corazon(g, MARGEN + ANCHO - 34, by + bh / 2 - 2, 16, DORADO);
        }
    }

    // ==========================================
    // COMPONENTES DE LÁMINA
    // ==========================================

    /** Fondo degradado, cabecera con la marca e indicador "Página N / 5", y pie con ondas. */
    private void marco(Pincel g, Recursos r, int numero) throws IOException {
        // degradado lila de arriba hacia abajo
        int tiras = 24;
        for (int i = 0; i < tiras; i++) {
            float t = i / (float) (tiras - 1);
            Color c = new Color(Math.round(251 - 8 * t), Math.round(245 - 12 * t), 254);
            g.rect(0, H - (i + 1) * (H / tiras) - 0.5f, W, H / tiras + 1, c);
        }

        if (r.cabecera != null) g.cs.drawImage(r.cabecera, 0, H - CAB, W, CAB);
        else PdfDibujo.bandaSuperior(g, W, H, 44);
        if (r.pie != null) g.cs.drawImage(r.pie, 0, 0, W, PIE);
        else PdfDibujo.bandaInferior(g, W, 26);

        float bw = 104, bx = W - 22 - bw, by = H - CAB + 8;
        PdfDibujo.rrect(g, bx, by, bw, 25, 12.5f, new Color(84, 22, 140));
        g.textoCentro("Página " + numero + " / " + TOTAL_LAMINAS, bx + bw / 2, by + 8, B, 10.5f, BLANCO);
    }

    private void titulo(Pincel g, String icono, String texto, String subtitulo) throws IOException {
        float y = TOPE - 42;
        PdfDibujo.iconoEnCaja(g, icono, MARGEN, y, 42);
        if (subtitulo == null) {
            g.texto(texto, MARGEN + 54, y + 14, B, 21, TINTA);
        } else {
            g.texto(texto, MARGEN + 54, y + 22, B, 21, TINTA);
            g.texto(subtitulo, MARGEN + 54, y + 6, N, 10.5f, GRIS);
        }
    }

    /** Panel con gráfica de anillo y leyenda (nombre y cantidad por cada categoría). */
    private void panelDonut(Pincel g, float x, float y, float w, float h, String titulo,
                            Map<String, Object> datos, String etiquetaCentro) throws IOException {

        PdfDibujo.tarjeta(g, x, y, w, h, 14);
        g.texto(titulo, x + 18, y + h - 24, B, 12, TINTA);

        List<Map.Entry<String, Double>> filas = positivos(datos);
        if (mensajeVacio(g, x, y, w, h, datos, filas)) return;

        boolean vertical = w < 340;
        filas = agrupar(filas, vertical ? 6 : 12);

        double[] valores = new double[filas.size()];
        double suma = 0;
        for (int i = 0; i < valores.length; i++) {
            valores[i] = filas.get(i).getValue();
            suma += valores[i];
        }

        if (vertical) {
            float radio = 42;
            float cx = x + w / 2, cy = y + h - 50 - radio;
            PdfDibujo.donut(g, cx, cy, radio, radio * 0.58f, valores, PdfDibujo.TARJETA);
            g.textoCentro(formatearNumero(suma), cx, cy + 1, B, 16, TINTA);
            g.textoCentro(etiquetaCentro, cx, cy - 10, N, 7.5f, GRIS);

            float colAncho = (w - 36) / 2f;
            float ly = cy - radio - 22;
            for (int i = 0; i < filas.size(); i++) {
                int col = i % 2, fila = i / 2;
                float xx = x + 18 + col * colAncho;
                float yy = ly - fila * 17;
                PdfDibujo.circulo(g, xx + 4, yy + 3, 4, PdfDibujo.SERIE[i % PdfDibujo.SERIE.length]);
                g.texto(PdfKit.ajustar(N, nombre(filas.get(i).getKey()), 8.5f, colAncho - 44), xx + 13, yy, N, 8.5f, TEXTO);
                g.textoDerecha(formatearNumero(filas.get(i).getValue()), xx + colAncho - 8, yy, B, 8.5f, TINTA);
            }
            return;
        }

        float radio = Math.min(72, (h - 60) / 2f);
        float cx = x + 24 + radio, cy = y + (h - 34) / 2f;
        PdfDibujo.donut(g, cx, cy, radio, radio * 0.58f, valores, PdfDibujo.TARJETA);
        g.textoCentro(formatearNumero(suma), cx, cy + 2, B, 22, TINTA);
        g.textoCentro(etiquetaCentro, cx, cy - 12, N, 9, GRIS);

        float lx = cx + radio + 30;
        float colAncho = x + w - 22 - lx;
        double mayor = 0;
        for (Map.Entry<String, Double> e : filas) mayor = Math.max(mayor, e.getValue());
        float paso = Math.min(26, (h - 70) / Math.max(1, filas.size()));
        for (int i = 0; i < filas.size(); i++) {
            float yy = y + h - 62 - i * paso;
            Color color = PdfDibujo.SERIE[i % PdfDibujo.SERIE.length];
            PdfDibujo.circulo(g, lx + 4, yy + 3, 4.5f, color);
            g.texto(PdfKit.ajustar(N, nombre(filas.get(i).getKey()), 10, 100), lx + 16, yy, N, 10, TEXTO);
            g.textoDerecha(formatearNumero(filas.get(i).getValue()), lx + colAncho, yy, B, 10, TINTA);
            float bx = lx + 124, bw = colAncho - 124 - 34;
            PdfDibujo.rrect(g, bx, yy + 1, bw, 5, 2.5f, PdfDibujo.LILA_BORDE);
            PdfDibujo.rrect(g, bx, yy + 1, Math.max(5, (float) (bw * filas.get(i).getValue() / mayor)), 5, 2.5f, color);
        }
    }

    /** Panel con barras verticales (eventos por mes). */
    private void panelBarrasMes(Pincel g, float x, float y, float w, float h, String titulo,
                                Map<String, Object> datos) throws IOException {

        PdfDibujo.tarjeta(g, x, y, w, h, 14);
        g.texto(titulo, x + 18, y + h - 24, B, 12, TINTA);

        List<Map.Entry<String, Double>> filas = positivos(datos);
        if (mensajeVacio(g, x, y, w, h, datos, filas)) return;

        if (filas.size() > 12) filas = new ArrayList<>(filas.subList(filas.size() - 12, filas.size()));

        double maximo = 0;
        for (Map.Entry<String, Double> e : filas) maximo = Math.max(maximo, e.getValue());
        int tope = (int) Math.ceil(maximo);
        int paso = tope <= 5 ? 1 : (int) Math.ceil(tope / 4.0);
        tope = (int) (Math.ceil(tope / (double) paso) * paso);

        float px = x + 38, pw = w - 38 - 16;
        float pyBase = y + 32, pyTope = y + h - 48;
        for (int v = 0; v <= tope; v += paso) {
            float yy = pyBase + (pyTope - pyBase) * v / tope;
            g.linea(px, yy, px + pw, yy, PdfDibujo.LILA_BORDE, v == 0 ? 1f : 0.5f);
            g.textoDerecha(String.valueOf(v), px - 7, yy - 3, N, 8, GRIS);
        }

        float ranura = pw / filas.size();
        float barra = Math.min(40, ranura * 0.55f);
        for (int i = 0; i < filas.size(); i++) {
            float alto = (float) ((pyTope - pyBase) * filas.get(i).getValue() / tope);
            float bx = px + i * ranura + (ranura - barra) / 2;
            PdfDibujo.rrect(g, bx, pyBase, barra, Math.max(alto, 3), Math.min(4, barra / 2), VIOLETA);
            g.textoCentro(formatearNumero(filas.get(i).getValue()), bx + barra / 2, pyBase + alto + 5, B, 9, TINTA);
            String etiqueta = filas.get(i).getKey();
            if (ranura < 56 && etiqueta.matches("\\d{4}-\\d{2}")) {
                etiqueta = etiqueta.substring(5, 7) + "/" + etiqueta.substring(2, 4);
            }
            g.textoCentro(etiqueta, bx + barra / 2, pyBase - 14, N, 8, TEXTO);
        }
    }

    /** Panel con título de sección y una lista de barras horizontales (reservas, proveedores, invitados). */
    private void panelLista(Pincel g, float x, float y, float w, float h, String icono, String seccion,
                            String subtitulo, Map<String, Object> datos) throws IOException {

        PdfDibujo.tarjeta(g, x, y, w, h, 14);
        PdfDibujo.icono(g, icono, x + 26, y + h - 22, 20, VIOLETA, PdfDibujo.TARJETA);
        g.texto(seccion, x + 44, y + h - 26, B, 11, TINTA);
        g.texto(subtitulo, x + 18, y + h - 46, N, 9.5f, GRIS);

        List<Map.Entry<String, Double>> filas = positivos(datos);
        float zonaH = h - 56;
        float cajaY = y + h - 62 - 52;
        if (datos == null || datos.isEmpty()) {
            mensajeCaja(g, x + 14, cajaY, w - 28, 52, "Sin datos disponibles para esta distribución.");
            return;
        }
        if (filas.isEmpty()) {
            mensajeCaja(g, x + 14, cajaY, w - 28, 52, "Sin registros con valores mayores que cero.");
            return;
        }

        filas = agrupar(filas, 8);
        double maximo = 0;
        for (Map.Entry<String, Double> e : filas) maximo = Math.max(maximo, e.getValue());

        float paso = Math.min(22, (zonaH - 14) / filas.size());
        float yy = y + h - 66;
        float anchoBarra = w - 36;
        for (int i = 0; i < filas.size(); i++) {
            Map.Entry<String, Double> e = filas.get(i);
            g.texto(PdfKit.ajustar(N, nombre(e.getKey()), 8.5f, anchoBarra - 40), x + 18, yy, N, 8.5f, TEXTO);
            g.textoDerecha(formatearNumero(e.getValue()), x + w - 18, yy, B, 8.5f, TINTA);
            float largo = (float) (anchoBarra * e.getValue() / maximo);
            PdfDibujo.rrect(g, x + 18, yy - 7, anchoBarra, 4, 2, PdfDibujo.LILA_BORDE);
            PdfDibujo.rrect(g, x + 18, yy - 7, Math.max(largo, 4), 4, 2, PdfDibujo.SERIE[i % PdfDibujo.SERIE.length]);
            yy -= paso;
        }
    }

    private void miniBarras(Pincel g, float x, float y, float w, float h, List<String> etiquetas, List<Long> valores) throws IOException {
        long maximo = 1;
        for (Long v : valores) maximo = Math.max(maximo, v);
        float ranura = w / valores.size();
        float barra = ranura * 0.58f;
        g.linea(x, y + 12, x + w, y + 12, PdfDibujo.LILA_BORDE, 1f);
        for (int i = 0; i < valores.size(); i++) {
            float alto = Math.max(2, (h - 28) * valores.get(i) / maximo);
            float bx = x + i * ranura + (ranura - barra) / 2;
            PdfDibujo.rrect(g, bx, y + 12, barra, alto, 2, i == valores.size() - 1 ? DORADO : VIOLETA);
            g.textoCentro(String.valueOf(valores.get(i)), bx + barra / 2, y + 12 + alto + 3, B, 7, TINTA);
            String et = etiquetas.get(i);
            g.textoCentro(et.length() >= 7 ? et.substring(5, 7) : et, bx + barra / 2, y, N, 7, GRIS);
        }
    }

    private boolean mensajeVacio(Pincel g, float x, float y, float w, float h,
                                 Map<String, Object> datos, List<Map.Entry<String, Double>> filas) throws IOException {
        float cajaY = y + h - 40 - 52;
        if (datos == null || datos.isEmpty()) {
            mensajeCaja(g, x + 18, cajaY, w - 36, 52, "Sin datos disponibles para esta distribución.");
            return true;
        }
        if (filas.isEmpty()) {
            mensajeCaja(g, x + 18, cajaY, w - 36, 52, "Sin registros con valores mayores que cero.");
            return true;
        }
        return false;
    }

    private void mensajeCaja(Pincel g, float x, float y, float w, float h, String mensaje) throws IOException {
        PdfDibujo.rrectBorde(g, x, y, w, h, 10, PdfDibujo.LILA_SUAVE, PdfDibujo.LILA_BORDE, 0.7f);
        float cy = y + h / 2;
        PdfDibujo.info(g, x + 22, cy, 15, VIOLETA, PdfDibujo.LILA_SUAVE);
        parrafo(g, mensaje, x + 40, cy + 4, w - 50, N, 9, TEXTO, 11.5f, 2);
    }

    // ==========================================
    // FUNCIONES AUXILIARES
    // ==========================================

    /** Texto en varias líneas; devuelve cuántas líneas dibujó. */
    private int parrafo(Pincel g, String texto, float x, float y, float ancho, PDType1Font fuente,
                        float tam, Color color, float interlineado, int maxLineas) throws IOException {
        List<String> lineas = PdfKit.partir(fuente, texto, tam, ancho, maxLineas);
        float yy = y;
        for (String l : lineas) {
            g.texto(l, x, yy, fuente, tam, color);
            yy -= interlineado;
        }
        return lineas.size();
    }

    private float tamanoQueCabe(PDType1Font fuente, String texto, float tam, float minimo, float max) throws IOException {
        float t = tam;
        while (t > minimo && PdfKit.ancho(fuente, texto, t) > max) t -= 0.5f;
        return t;
    }

    private String nombre(String clave) {
        return clave == null ? "" : clave.replace("_", " ");
    }

    private List<Map.Entry<String, Double>> positivos(Map<String, Object> datos) {
        List<Map.Entry<String, Double>> filas = new ArrayList<>();
        if (datos == null) return filas;
        for (Map.Entry<String, Object> e : datos.entrySet()) {
            double v = convertirNumero(e.getValue());
            if (v > 0) filas.add(new java.util.AbstractMap.SimpleEntry<>(e.getKey(), v));
        }
        return filas;
    }

    /** Si hay más categorías que espacio, las menores se suman en "Otros". */
    private List<Map.Entry<String, Double>> agrupar(List<Map.Entry<String, Double>> filas, int maximo) {
        if (filas.size() <= maximo) return filas;
        List<Map.Entry<String, Double>> orden = new ArrayList<>(filas);
        orden.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        List<Map.Entry<String, Double>> res = new ArrayList<>(orden.subList(0, maximo - 1));
        double resto = 0;
        for (int i = maximo - 1; i < orden.size(); i++) resto += orden.get(i).getValue();
        res.add(new java.util.AbstractMap.SimpleEntry<>("Otros (" + (orden.size() - maximo + 1) + ")", resto));
        return res;
    }

    private Map<String, Object> obtenerMapa(Map<String, Object> datos, String campo) {
        if (datos == null) {
            return Map.of();
        }

        Object valor = datos.get(campo);

        if (!(valor instanceof Map<?, ?> mapa)) {
            return Map.of();
        }

        LinkedHashMap<String, Object> resultado = new LinkedHashMap<>();
        mapa.forEach((clave, dato) -> resultado.put(String.valueOf(clave), dato));
        return resultado;
    }

    private Object obtenerValor(Map<String, Object> datos, String campo) {
        if (datos == null) {
            return 0;
        }
        return datos.getOrDefault(campo, 0);
    }

    private long obtenerNumero(Map<String, Object> datos, String campo) {
        return (long) convertirNumero(obtenerValor(datos, campo));
    }

    private double convertirNumero(Object valor) {
        if (valor instanceof Number numero) {
            return numero.doubleValue();
        }
        if (valor == null) {
            return 0;
        }
        try {
            return Double.parseDouble(valor.toString());
        } catch (NumberFormatException error) {
            return 0;
        }
    }

    private String formatearNumero(Number valor) {
        return formatoNumero.format(valor);
    }

    private String formatearMoneda(Object valor) {
        try {
            BigDecimal numero = new BigDecimal(valor == null ? "0" : valor.toString());
            return "$ " + formatoNumero.format(numero) + " COP";
        } catch (NumberFormatException error) {
            return "$ 0 COP";
        }
    }

    private String formatearDecimal(Object valor) {
        try {
            double numero = Double.parseDouble(valor == null ? "0" : valor.toString());
            return String.format(Locale.US, "%.2f", numero);
        } catch (NumberFormatException error) {
            return "0.00";
        }
    }

    private String formatearDecimal1(double valor) {
        return valor == Math.rint(valor)
                ? String.valueOf((long) valor)
                : String.format(new Locale("es", "CO"), "%.1f", valor);
    }

    private String formatearFecha(Object fecha) {
        if (fecha == null) {
            return "Fecha no disponible";
        }

        String texto = fecha.toString().replace('T', ' ');

        if (texto.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}.*")) {
            return texto.substring(8, 10) + "/" + texto.substring(5, 7) + "/"
                    + texto.substring(0, 4) + " " + texto.substring(11, 16);
        }

        return texto;
    }
}
