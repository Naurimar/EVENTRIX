package eventrix_api.service;

import org.apache.pdfbox.pdmodel.PDPageContentStream;

import java.awt.Color;
import java.io.IOException;

import eventrix_api.service.PdfKit.Pincel;

/**
 * Formas e íconos vectoriales con el estilo visual de la aplicación (morado y dorado):
 * rectángulos redondeados, círculos, anillos, ondas, estrellas e íconos sencillos.
 * Todo se dibuja con trazos de PDFBox; no se usan imágenes externas.
 */
final class PdfDibujo {

    private PdfDibujo() { }

    // ---- Colores adicionales de las láminas ----
    static final Color LILA_FONDO = new Color(244, 238, 251);
    static final Color LILA_SUAVE = new Color(236, 227, 248);
    static final Color LILA_BORDE = new Color(214, 197, 238);
    static final Color LILA_SOMBRA = new Color(224, 211, 243);
    static final Color TARJETA = new Color(251, 249, 255);
    static final Color MORADO_MEDIO = new Color(91, 33, 160);
    static final Color LAVANDA = new Color(196, 175, 235);

    /** Colores de las porciones de gráficas (todos legibles sobre fondo claro). */
    static final Color[] SERIE = {
            new Color(76, 29, 149),
            new Color(147, 51, 234),
            new Color(212, 175, 55),
            new Color(167, 139, 250),
            new Color(192, 38, 211),
            new Color(110, 98, 140),
            new Color(236, 72, 153),
            new Color(60, 120, 200)
    };

    private static final float K = 0.5523f;

    // ------------------------------------------------------------------ formas básicas
    private static void trazoRedondo(PDPageContentStream cs, float x, float y, float w, float h, float r) throws IOException {
        r = Math.max(0f, Math.min(r, Math.min(w, h) / 2f));
        float k = K * r;
        cs.moveTo(x + r, y);
        cs.lineTo(x + w - r, y);
        cs.curveTo(x + w - r + k, y, x + w, y + r - k, x + w, y + r);
        cs.lineTo(x + w, y + h - r);
        cs.curveTo(x + w, y + h - r + k, x + w - r + k, y + h, x + w - r, y + h);
        cs.lineTo(x + r, y + h);
        cs.curveTo(x + r - k, y + h, x, y + h - r + k, x, y + h - r);
        cs.lineTo(x, y + r);
        cs.curveTo(x, y + r - k, x + r - k, y, x + r, y);
        cs.closePath();
    }

    static void rrect(Pincel g, float x, float y, float w, float h, float r, Color c) throws IOException {
        trazoRedondo(g.cs, x, y, w, h, r);
        g.cs.setNonStrokingColor(c);
        g.cs.fill();
    }

    static void rrectLinea(Pincel g, float x, float y, float w, float h, float r, Color c, float lw) throws IOException {
        trazoRedondo(g.cs, x, y, w, h, r);
        g.cs.setStrokingColor(c);
        g.cs.setLineWidth(lw);
        g.cs.stroke();
    }

    static void rrectBorde(Pincel g, float x, float y, float w, float h, float r, Color relleno, Color borde, float lw) throws IOException {
        rrect(g, x, y, w, h, r, relleno);
        rrectLinea(g, x, y, w, h, r, borde, lw);
    }

    /** Tarjeta con sombra suave, relleno claro y borde lila. */
    static void tarjeta(Pincel g, float x, float y, float w, float h, float r) throws IOException {
        rrect(g, x + 1.5f, y - 2f, w, h, r, LILA_SOMBRA);
        rrectBorde(g, x, y, w, h, r, TARJETA, LILA_BORDE, 0.8f);
    }

    static void elipse(Pincel g, float cx, float cy, float rx, float ry, Color c) throws IOException {
        PDPageContentStream cs = g.cs;
        float kx = K * rx, ky = K * ry;
        cs.moveTo(cx + rx, cy);
        cs.curveTo(cx + rx, cy + ky, cx + kx, cy + ry, cx, cy + ry);
        cs.curveTo(cx - kx, cy + ry, cx - rx, cy + ky, cx - rx, cy);
        cs.curveTo(cx - rx, cy - ky, cx - kx, cy - ry, cx, cy - ry);
        cs.curveTo(cx + kx, cy - ry, cx + rx, cy - ky, cx + rx, cy);
        cs.closePath();
        cs.setNonStrokingColor(c);
        cs.fill();
    }

    static void circulo(Pincel g, float cx, float cy, float r, Color c) throws IOException {
        elipse(g, cx, cy, r, r, c);
    }

    static void anillo(Pincel g, float cx, float cy, float r, float lw, Color c) throws IOException {
        PDPageContentStream cs = g.cs;
        float k = K * r;
        cs.moveTo(cx + r, cy);
        cs.curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r);
        cs.curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy);
        cs.curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r);
        cs.curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy);
        cs.closePath();
        cs.setStrokingColor(c);
        cs.setLineWidth(lw);
        cs.stroke();
    }

    static void poligono(Pincel g, float[] xs, float[] ys, Color c) throws IOException {
        PDPageContentStream cs = g.cs;
        cs.moveTo(xs[0], ys[0]);
        for (int i = 1; i < xs.length; i++) cs.lineTo(xs[i], ys[i]);
        cs.closePath();
        cs.setNonStrokingColor(c);
        cs.fill();
    }

    /** Línea quebrada abierta (trazo). */
    static void trazo(Pincel g, float[] xs, float[] ys, Color c, float lw) throws IOException {
        PDPageContentStream cs = g.cs;
        cs.setLineCapStyle(1);
        cs.setLineJoinStyle(1);
        cs.moveTo(xs[0], ys[0]);
        for (int i = 1; i < xs.length; i++) cs.lineTo(xs[i], ys[i]);
        cs.setStrokingColor(c);
        cs.setLineWidth(lw);
        cs.stroke();
    }

    static void estrella(Pincel g, float cx, float cy, float r, Color c) throws IOException {
        float[] xs = new float[10], ys = new float[10];
        for (int i = 0; i < 10; i++) {
            double ang = Math.PI / 2 + i * Math.PI / 5;
            float rr = (i % 2 == 0) ? r : r * 0.42f;
            xs[i] = cx + (float) (rr * Math.cos(ang));
            ys[i] = cy + (float) (rr * Math.sin(ang));
        }
        poligono(g, xs, ys, c);
    }

    static void corazon(Pincel g, float cx, float cy, float s, Color c) throws IOException {
        int n = 36;
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            double t = 2 * Math.PI * i / n;
            double x = 16 * Math.pow(Math.sin(t), 3);
            double y = 13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t);
            xs[i] = cx + (float) (x * s / 34.0);
            ys[i] = cy + (float) ((y + 2.5) * s / 34.0);
        }
        poligono(g, xs, ys, c);
    }

    /** Porción de anillo entre los ángulos a0 y a1 (grados, sentido horario desde las 12 en punto). */
    static void sector(Pincel g, float cx, float cy, float rExt, float rInt, double a0, double a1, Color c) throws IOException {
        double paso = 4.0;
        int n = Math.max(2, (int) Math.ceil(Math.abs(a1 - a0) / paso));
        PDPageContentStream cs = g.cs;
        for (int i = 0; i <= n; i++) {
            double a = Math.toRadians(90 - (a0 + (a1 - a0) * i / n));
            float x = cx + (float) (rExt * Math.cos(a)), y = cy + (float) (rExt * Math.sin(a));
            if (i == 0) cs.moveTo(x, y); else cs.lineTo(x, y);
        }
        for (int i = n; i >= 0; i--) {
            double a = Math.toRadians(90 - (a0 + (a1 - a0) * i / n));
            cs.lineTo(cx + (float) (rInt * Math.cos(a)), cy + (float) (rInt * Math.sin(a)));
        }
        cs.closePath();
        cs.setNonStrokingColor(c);
        cs.fill();
    }

    /** Gráfica de anillo: una porción por valor, empezando arriba y en sentido horario. */
    static void donut(Pincel g, float cx, float cy, float rExt, float rInt, double[] valores, Color fondoCentro) throws IOException {
        double total = 0;
        for (double v : valores) total += Math.max(0, v);
        if (total <= 0) {
            circulo(g, cx, cy, rExt, LILA_BORDE);
            circulo(g, cx, cy, rInt, fondoCentro);
            return;
        }
        double ang = 0;
        for (int i = 0; i < valores.length; i++) {
            double v = Math.max(0, valores[i]);
            if (v <= 0) continue;
            double fin = ang + 360.0 * v / total;
            sector(g, cx, cy, rExt, rInt, ang, Math.min(fin, 360.0), SERIE[i % SERIE.length]);
            ang = fin;
        }
    }

    // ------------------------------------------------------------------ ondas y fondos
    /** Camino de una onda entre x=0 y x=w; la altura baja desde yIzq hasta yDer con curva suave. */
    private static void trazoOnda(PDPageContentStream cs, float w, float yIzq, float yDer, float amp) throws IOException {
        cs.moveTo(0, yIzq);
        cs.curveTo(w * 0.30f, yIzq - amp, w * 0.62f, yDer + amp, w, yDer);
    }

    /** Franja superior morada con onda dorada (cabecera de lámina). Devuelve la altura de la banda. */
    static void bandaSuperior(Pincel g, float w, float h, float alto) throws IOException {
        PDPageContentStream cs = g.cs;
        // onda violeta de fondo
        trazoOnda(cs, w, h - alto - 6, h - alto + 14, 16);
        cs.lineTo(w, h);
        cs.lineTo(0, h);
        cs.closePath();
        cs.setNonStrokingColor(PdfKit.VIOLETA);
        cs.fill();
        // línea dorada
        trazoOnda(cs, w, h - alto + 2, h - alto + 20, 16);
        cs.setStrokingColor(PdfKit.DORADO);
        cs.setLineWidth(1.8f);
        cs.stroke();
        // banda principal
        trazoOnda(cs, w, h - alto - 2, h - alto + 18, 16);
        cs.lineTo(w, h);
        cs.lineTo(0, h);
        cs.closePath();
        cs.setNonStrokingColor(PdfKit.MORADO);
        cs.fill();
    }

    /** Franja inferior morada con onda dorada (pie de lámina). */
    static void bandaInferior(Pincel g, float w, float alto) throws IOException {
        PDPageContentStream cs = g.cs;
        cs.moveTo(0, alto + 6);
        cs.curveTo(w * 0.35f, alto + 22, w * 0.68f, alto - 8, w, alto + 8);
        cs.setStrokingColor(PdfKit.DORADO);
        cs.setLineWidth(1.6f);
        cs.stroke();
        cs.moveTo(0, alto + 2);
        cs.curveTo(w * 0.35f, alto + 18, w * 0.68f, alto - 12, w, alto + 4);
        cs.lineTo(w, 0);
        cs.lineTo(0, 0);
        cs.closePath();
        cs.setNonStrokingColor(PdfKit.MORADO);
        cs.fill();
    }

    /** Fondo lila con círculos suaves para dar profundidad. */
    static void fondoLamina(Pincel g, float w, float h) throws IOException {
        g.rect(0, 0, w, h, LILA_FONDO);
        circulo(g, w - 40, 120, 120, new Color(238, 229, 249));
        circulo(g, 30, 60, 90, new Color(240, 232, 250));
        circulo(g, w * 0.55f, h - 60, 140, new Color(242, 235, 251));
    }

    // ------------------------------------------------------------------ íconos
    /** Logo de EVENTRIX: calendario dorado con una estrella. */
    static void logo(Pincel g, float cx, float cy, float s, Color color, Color fondo) throws IOException {
        float x = cx - s * 0.44f, y = cy - s * 0.42f, w = s * 0.88f, h = s * 0.80f;
        rrectLinea(g, x, y, w, h, s * 0.12f, color, Math.max(1.4f, s * 0.085f));
        rrect(g, x, y + h * 0.70f, w, h * 0.30f, s * 0.10f, color);
        g.rect(x + w * 0.04f, y + h * 0.70f, w * 0.92f, h * 0.10f, color);
        rrect(g, x + w * 0.22f, y + h - s * 0.04f, s * 0.09f, s * 0.20f, s * 0.04f, color);
        rrect(g, x + w * 0.70f, y + h - s * 0.04f, s * 0.09f, s * 0.20f, s * 0.04f, color);
        estrella(g, cx, y + h * 0.34f, s * 0.20f, color);
    }

    static void calendario(Pincel g, float cx, float cy, float s, Color c) throws IOException {
        float x = cx - s * 0.42f, y = cy - s * 0.40f, w = s * 0.84f, h = s * 0.78f;
        rrectLinea(g, x, y, w, h, s * 0.10f, c, s * 0.08f);
        rrect(g, x, y + h * 0.68f, w, h * 0.32f, s * 0.09f, c);
        g.rect(x + w * 0.03f, y + h * 0.68f, w * 0.94f, h * 0.10f, c);
        rrect(g, x + w * 0.22f, y + h - s * 0.05f, s * 0.08f, s * 0.18f, s * 0.04f, c);
        rrect(g, x + w * 0.70f, y + h - s * 0.05f, s * 0.08f, s * 0.18f, s * 0.04f, c);
        float d = s * 0.11f;
        for (int fila = 0; fila < 2; fila++) {
            for (int col = 0; col < 3; col++) {
                g.rect(x + w * 0.16f + col * (d + s * 0.10f), y + h * 0.40f - fila * (d + s * 0.07f), d, d, c);
            }
        }
    }

    static void marca(Pincel g, float cx, float cy, float s, Color c, float lw) throws IOException {
        trazo(g, new float[]{cx - s * 0.30f, cx - s * 0.06f, cx + s * 0.34f},
                new float[]{cy - s * 0.02f, cy - s * 0.26f, cy + s * 0.26f}, c, lw);
    }

    static void calendarioCheck(Pincel g, float cx, float cy, float s, Color c, Color fondo) throws IOException {
        calendario(g, cx - s * 0.04f, cy + s * 0.02f, s * 0.92f, c);
        circulo(g, cx + s * 0.30f, cy - s * 0.26f, s * 0.24f, fondo);
        circulo(g, cx + s * 0.30f, cy - s * 0.26f, s * 0.20f, c);
        marca(g, cx + s * 0.30f, cy - s * 0.26f, s * 0.30f, fondo, Math.max(1f, s * 0.05f));
    }

    private static void persona(Pincel g, float cx, float cy, float s, Color c) throws IOException {
        circulo(g, cx, cy + s * 0.20f, s * 0.15f, c);
        rrect(g, cx - s * 0.24f, cy - s * 0.26f, s * 0.48f, s * 0.36f, s * 0.18f, c);
    }

    static void usuario(Pincel g, float cx, float cy, float s, Color c) throws IOException {
        persona(g, cx, cy, s * 1.1f, c);
    }

    static void personas(Pincel g, float cx, float cy, float s, Color c) throws IOException {
        persona(g, cx - s * 0.30f, cy - s * 0.06f, s * 0.70f, c);
        persona(g, cx + s * 0.30f, cy - s * 0.06f, s * 0.70f, c);
        persona(g, cx, cy + s * 0.04f, s * 0.86f, c);
    }

    static void maletin(Pincel g, float cx, float cy, float s, Color c, Color fondo) throws IOException {
        rrectLinea(g, cx - s * 0.14f, cy + s * 0.14f, s * 0.28f, s * 0.22f, s * 0.05f, c, s * 0.07f);
        rrect(g, cx - s * 0.42f, cy - s * 0.34f, s * 0.84f, s * 0.54f, s * 0.08f, c);
        g.rect(cx - s * 0.42f, cy - s * 0.06f, s * 0.84f, s * 0.04f, fondo);
        rrect(g, cx - s * 0.06f, cy - s * 0.12f, s * 0.12f, s * 0.12f, s * 0.02f, fondo);
    }

    static void monedas(Pincel g, float cx, float cy, float s, Color c, Color fondo) throws IOException {
        for (int i = 0; i < 3; i++) {
            float y = cy - s * 0.34f + i * s * 0.22f;
            rrect(g, cx - s * 0.40f, y - 1f, s * 0.80f, s * 0.20f, s * 0.10f, fondo);
            rrect(g, cx - s * 0.38f, y, s * 0.76f, s * 0.17f, s * 0.085f, c);
        }
    }

    static void barras(Pincel g, float cx, float cy, float s, Color c) throws IOException {
        float w = s * 0.20f;
        rrect(g, cx - s * 0.40f, cy - s * 0.38f, w, s * 0.30f, s * 0.04f, c);
        rrect(g, cx - s * 0.10f, cy - s * 0.38f, w, s * 0.54f, s * 0.04f, c);
        rrect(g, cx + s * 0.20f, cy - s * 0.38f, w, s * 0.78f, s * 0.04f, c);
    }

    static void tendencia(Pincel g, float cx, float cy, float s, Color c) throws IOException {
        float lw = Math.max(1.4f, s * 0.10f);
        trazo(g, new float[]{cx - s * 0.40f, cx - s * 0.10f, cx + s * 0.08f, cx + s * 0.36f},
                new float[]{cy - s * 0.30f, cy - s * 0.02f, cy - s * 0.14f, cy + s * 0.30f}, c, lw);
        poligono(g, new float[]{cx + s * 0.42f, cx + s * 0.16f, cx + s * 0.44f},
                new float[]{cy + s * 0.38f, cy + s * 0.34f, cy + s * 0.10f}, c);
    }

    static void info(Pincel g, float cx, float cy, float s, Color c, Color fondo) throws IOException {
        circulo(g, cx, cy, s * 0.46f, c);
        circulo(g, cx, cy + s * 0.20f, s * 0.07f, fondo);
        rrect(g, cx - s * 0.05f, cy - s * 0.22f, s * 0.10f, s * 0.32f, s * 0.04f, fondo);
    }

    static void circuloCheck(Pincel g, float cx, float cy, float s, Color c, Color fondo) throws IOException {
        circulo(g, cx, cy, s * 0.46f, c);
        marca(g, cx, cy, s * 0.56f, fondo, Math.max(1.2f, s * 0.10f));
    }

    static void bombilla(Pincel g, float cx, float cy, float s, Color c) throws IOException {
        circulo(g, cx, cy + s * 0.10f, s * 0.26f, c);
        rrect(g, cx - s * 0.12f, cy - s * 0.24f, s * 0.24f, s * 0.14f, s * 0.04f, c);
        rrect(g, cx - s * 0.09f, cy - s * 0.38f, s * 0.18f, s * 0.08f, s * 0.04f, c);
        float lw = Math.max(1f, s * 0.05f);
        g.linea(cx, cy + s * 0.46f, cx, cy + s * 0.56f, c, lw);
        g.linea(cx - s * 0.36f, cy + s * 0.30f, cx - s * 0.44f, cy + s * 0.36f, c, lw);
        g.linea(cx + s * 0.36f, cy + s * 0.30f, cx + s * 0.44f, cy + s * 0.36f, c, lw);
    }

    static void documento(Pincel g, float cx, float cy, float s, Color c) throws IOException {
        float x = cx - s * 0.30f, y = cy - s * 0.40f, w = s * 0.60f, h = s * 0.80f;
        rrectLinea(g, x, y, w, h, s * 0.07f, c, s * 0.07f);
        float lw = Math.max(1f, s * 0.05f);
        g.linea(x + w * 0.22f, y + h * 0.70f, x + w * 0.78f, y + h * 0.70f, c, lw);
        g.linea(x + w * 0.22f, y + h * 0.52f, x + w * 0.78f, y + h * 0.52f, c, lw);
        g.linea(x + w * 0.22f, y + h * 0.34f, x + w * 0.56f, y + h * 0.34f, c, lw);
    }

    static void sobre(Pincel g, float cx, float cy, float s, Color c) throws IOException {
        float x = cx - s * 0.42f, y = cy - s * 0.28f, w = s * 0.84f, h = s * 0.56f;
        rrectLinea(g, x, y, w, h, s * 0.06f, c, s * 0.07f);
        trazo(g, new float[]{x + w * 0.06f, cx, x + w * 0.94f}, new float[]{y + h * 0.90f, cy - s * 0.04f, y + h * 0.90f}, c, s * 0.06f);
    }

    static void ubicacion(Pincel g, float cx, float cy, float s, Color c, Color fondo) throws IOException {
        circulo(g, cx, cy + s * 0.12f, s * 0.26f, c);
        poligono(g, new float[]{cx - s * 0.22f, cx + s * 0.22f, cx},
                new float[]{cy + s * 0.02f, cy + s * 0.02f, cy - s * 0.40f}, c);
        circulo(g, cx, cy + s * 0.12f, s * 0.10f, fondo);
    }

    static void engranaje(Pincel g, float cx, float cy, float s, Color c, Color fondo) throws IOException {
        float lw = s * 0.14f;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            g.linea(cx + (float) (Math.cos(a) * s * 0.28f), cy + (float) (Math.sin(a) * s * 0.28f),
                    cx + (float) (Math.cos(a) * s * 0.42f), cy + (float) (Math.sin(a) * s * 0.42f), c, lw);
        }
        circulo(g, cx, cy, s * 0.32f, c);
        circulo(g, cx, cy, s * 0.13f, fondo);
    }

    static void usuarioMas(Pincel g, float cx, float cy, float s, Color c) throws IOException {
        persona(g, cx - s * 0.08f, cy, s * 0.90f, c);
        float lw = Math.max(1.2f, s * 0.07f);
        g.linea(cx + s * 0.30f, cy + s * 0.02f, cx + s * 0.46f, cy + s * 0.02f, c, lw);
        g.linea(cx + s * 0.38f, cy - s * 0.06f, cx + s * 0.38f, cy + s * 0.10f, c, lw);
    }

    /** Selector de ícono por nombre (para listas de datos). */
    static void icono(Pincel g, String nombre, float cx, float cy, float s, Color c, Color fondo) throws IOException {
        switch (nombre) {
            case "calendario" -> calendario(g, cx, cy, s, c);
            case "calendarioCheck" -> calendarioCheck(g, cx, cy, s, c, fondo);
            case "personas" -> personas(g, cx, cy, s, c);
            case "usuario" -> usuario(g, cx, cy, s, c);
            case "maletin" -> maletin(g, cx, cy, s, c, fondo);
            case "monedas" -> monedas(g, cx, cy, s, c, fondo);
            case "estrella" -> estrella(g, cx, cy, s * 0.46f, c);
            case "barras" -> barras(g, cx, cy, s, c);
            case "tendencia" -> tendencia(g, cx, cy, s, c);
            case "info" -> info(g, cx, cy, s, c, fondo);
            case "check" -> circuloCheck(g, cx, cy, s, c, fondo);
            case "bombilla" -> bombilla(g, cx, cy, s, c);
            case "documento" -> documento(g, cx, cy, s, c);
            case "sobre" -> sobre(g, cx, cy, s, c);
            case "ubicacion" -> ubicacion(g, cx, cy, s, c, fondo);
            case "engranaje" -> engranaje(g, cx, cy, s, c, fondo);
            case "usuarioMas" -> usuarioMas(g, cx, cy, s, c);
            case "corazon" -> corazon(g, cx, cy, s, c);
            default -> circulo(g, cx, cy, s * 0.3f, c);
        }
    }

    /** Ícono dentro de un cuadro redondeado lila (se usa junto a los títulos). */
    static void iconoEnCaja(Pincel g, String nombre, float x, float y, float lado) throws IOException {
        rrect(g, x + 1f, y - 1.5f, lado, lado, lado * 0.26f, LILA_SOMBRA);
        rrectBorde(g, x, y, lado, lado, lado * 0.26f, LILA_SUAVE, LILA_BORDE, 0.7f);
        icono(g, nombre, x + lado / 2f, y + lado / 2f, lado * 0.58f, PdfKit.VIOLETA, LILA_SUAVE);
    }
}
