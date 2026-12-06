package eventrix_api.service;

import java.text.Normalizer;
import java.util.Locale;

/** Tipos de celebración del alcance del proyecto (decisión DEC-01): bodas, cumpleaños y quinceañeros. */
public final class TiposEvento {

    private TiposEvento() {}

    /** Devuelve el nombre oficial del tipo o null si no pertenece al alcance. */
    public static String canonico(String valor) {
        if (valor == null) return null;
        String t = Normalizer.normalize(valor.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return switch (t) {
            case "boda" -> "Boda";
            case "cumpleanos" -> "Cumpleaños";
            case "quinceaneros", "quinceanero" -> "Quinceañeros";
            default -> null;
        };
    }
}
