package eventrix_api.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Imágenes de diseño de los PDF (ondas, portada, pie, mesa decorada).
 * Están en src/main/resources/pdf; si alguna falta, el documento se dibuja con formas vectoriales.
 */
final class PdfImagenes {

    private PdfImagenes() { }

    private static final Map<String, byte[]> CACHE = new ConcurrentHashMap<>();

    /** Devuelve la imagen lista para dibujar en el documento, o null si el archivo no existe. */
    static PDImageXObject cargar(PDDocument doc, String nombre) {
        try {
            byte[] bytes = CACHE.get(nombre);
            if (bytes == null) {
                try (InputStream in = PdfImagenes.class.getResourceAsStream("/pdf/" + nombre)) {
                    if (in == null) return null;
                    bytes = in.readAllBytes();
                }
                CACHE.put(nombre, bytes);
            }
            return PDImageXObject.createFromByteArray(doc, bytes, nombre);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
