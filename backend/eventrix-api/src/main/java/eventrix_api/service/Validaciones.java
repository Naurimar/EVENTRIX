package eventrix_api.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Validaciones de entrada del lado del servidor (el frontend valida igual, pero nunca se confia solo en el).
 * Todos los metodos lanzan 400 con un mensaje claro en espanol y devuelven el valor ya limpio.
 */
public final class Validaciones {

    private Validaciones() { }

    private static final Pattern LETRAS = Pattern.compile("^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+(?:[ '\\-][A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)*$");
    private static final Pattern MIXTO = Pattern.compile("^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ0-9 .,'#()/&\\-]+$");
    private static final Pattern DIGITOS = Pattern.compile("^[0-9]+$");
    /** Colombia: celular de 10 dígitos que empieza por 3, o fijo con indicativo (60 + 8 dígitos). */
    private static final Pattern TELEFONO = Pattern.compile("^(3[0-9]{9}|60[0-9]{8})$");
    private static final Pattern CORREO = Pattern.compile("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$");
    private static final Pattern DECIMAL = Pattern.compile("^[0-9]+(\\.[0-9]{1,2})?$");

    private static ResponseStatusException mal(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }

    private static String limpio(String v) { return v == null ? "" : v.trim().replaceAll("\\s{2,}", " "); }

    public static String texto(String v, String campo, int min, int max, boolean obligatorio) {
        String s = limpio(v);
        if (s.isEmpty()) { if (obligatorio) throw mal(campo + " es obligatorio."); return null; }
        if (s.length() < min) throw mal(campo + " debe tener al menos " + min + " caracteres.");
        if (s.length() > max) throw mal(campo + " no puede superar " + max + " caracteres.");
        return s;
    }

    /** Nombres y apellidos: solo letras, tildes, ene, espacios, apostrofe y guion. */
    public static String nombre(String v, String campo, boolean obligatorio) {
        String s = texto(v, campo, 2, 120, obligatorio);
        if (s != null && !LETRAS.matcher(s).matches()) throw mal(campo + " solo admite letras y espacios.");
        return s;
    }

    /** Campos mixtos (nombre de servicio, evento, direccion): letras, numeros y signos basicos. */
    public static String mixto(String v, String campo, int min, int max, boolean obligatorio) {
        String s = texto(v, campo, min, max, obligatorio);
        if (s != null && !MIXTO.matcher(s).matches()) throw mal(campo + " contiene caracteres no permitidos.");
        return s;
    }

    /** Cedula, NIT, numero de cuenta, cantidades: solo digitos. */
    public static String digitos(String v, String campo, int min, int max, boolean obligatorio) {
        String s = limpio(v);
        if (s.isEmpty()) { if (obligatorio) throw mal(campo + " es obligatorio."); return null; }
        if (!DIGITOS.matcher(s).matches()) throw mal(campo + " solo admite numeros.");
        if (s.length() < min || s.length() > max)
            throw mal(campo + " debe tener entre " + min + " y " + max + " digitos.");
        return s;
    }

    public static String telefono(String v, String campo, boolean obligatorio) {
        String s = limpio(v).replaceAll("[ ()\\-+]", "");
        if (s.isEmpty()) { if (obligatorio) throw mal(campo + " es obligatorio."); return null; }
        if (!TELEFONO.matcher(s).matches()) throw mal(campo + " debe tener 10 dígitos: celular (empieza por 3) o fijo con indicativo (empieza por 60).");
        return s;
    }

    /** Contraseña: 8 a 15 caracteres, con al menos una letra y un número. */
    public static void clave(String c) {
        if (c == null || c.length() < 8) throw mal("La contraseña debe tener mínimo 8 caracteres.");
        if (c.length() > 15) throw mal("La contraseña no puede superar 15 caracteres.");
        if (!c.matches(".*[A-Za-z].*") || !c.matches(".*[0-9].*"))
            throw mal("La contraseña debe incluir letras y números.");
    }

    private static final String VIAS_URBANAS = "calle|cl|carrera|cra|cr|kr|avenida|av|diagonal|dg|diag|transversal|tv|trans|circular|autopista|ak|ac";
    private static final String VIAS_RURALES = "kilometro|km|vereda|finca|hacienda|lote|predio|parcelacion|corregimiento|sector|manzana|mz|via|barrio|urbanizacion|conjunto|torre|edificio|centro comercial|club|hotel|casa|salon";

    /** Dirección colombiana de un lugar: obligatoria, con tipo de vía y numeración (o zona rural reconocible). */
    public static String direccion(String valor) {
        String d = valor == null ? "" : valor.trim().replaceAll("\\s+", " ");
        if (d.isEmpty()) throw mal("La dirección del lugar es obligatoria.");
        if (d.length() < 8) throw mal("Escribe la dirección completa, por ejemplo: Calle 72 # 45-30, Barranquilla.");
        if (d.length() > 150) throw mal("La dirección no puede superar 150 caracteres.");
        String n = java.text.Normalizer.normalize(d, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT);
        if (!n.matches("[a-z0-9 #\\-.,°ºª/]+")) throw mal("La dirección tiene caracteres no permitidos.");
        if (!n.matches(".*[a-z]{3}.*") || n.matches(".*(.)\\1{4,}.*")) throw mal("La dirección no es válida.");
        boolean urbana = java.util.regex.Pattern.compile("^(" + VIAS_URBANAS + ")\\b").matcher(n).find();
        boolean rural = java.util.regex.Pattern.compile("^(" + VIAS_RURALES + ")\\b").matcher(n).find();
        if (!urbana && !rural) {
            throw mal("La dirección debe empezar con el tipo de vía y el número, por ejemplo: Carrera 53 # 80-15, o una vereda, finca o barrio con su nombre.");
        }
        if (urbana && !n.matches(".*\\d.*")) throw mal("Incluye el número de la vía, por ejemplo: Calle 72 # 45-30.");
        return d;
    }

    public static String correo(String v, String campo, boolean obligatorio) {
        String s = limpio(v).toLowerCase();
        if (s.isEmpty()) { if (obligatorio) throw mal(campo + " es obligatorio."); return null; }
        if (s.length() > 150 || !CORREO.matcher(s).matches()) throw mal(campo + " no tiene un formato válido.");
        return s;
    }

    /** Valores monetarios: numeros con hasta dos decimales, mayor que cero (o cero si se permite). */
    public static BigDecimal monto(Object v, String campo, boolean permitirCero, BigDecimal maximo) {
        String s = v == null ? "" : String.valueOf(v).trim();
        if (s.isEmpty()) throw mal(campo + " es obligatorio.");
        if (!DECIMAL.matcher(s).matches()) throw mal(campo + " debe ser un número válido (máximo 2 decimales).");
        BigDecimal b = new BigDecimal(s);
        if (b.signum() < 0 || (!permitirCero && b.signum() == 0)) throw mal(campo + " debe ser mayor que cero.");
        if (maximo != null && b.compareTo(maximo) > 0) throw mal(campo + " es demasiado alto.");
        return b;
    }

    public static int entero(Object v, String campo, int min, int max) {
        String s = v == null ? "" : String.valueOf(v).trim();
        if (!DIGITOS.matcher(s).matches()) throw mal(campo + " solo admite numeros enteros.");
        try {
            int n = Integer.parseInt(s);
            if (n < min || n > max) throw mal(campo + " debe estar entre " + min + " y " + max + ".");
            return n;
        } catch (NumberFormatException e) {
            throw mal(campo + " no es válido.");
        }
    }
}
