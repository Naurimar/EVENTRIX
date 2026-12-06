package eventrix_api.config;

import java.math.BigDecimal;

/**
 * Comision de EVENTRIX sobre cada pago. Se define con la variable de entorno EVENTRIX_COMISION_PCT
 * (porcentaje, por defecto 10). Ejemplo: EVENTRIX_COMISION_PCT=8. Debe estar entre 0 y 50.
 */
public final class Comision {
    public static final BigDecimal TASA;      // 0.10
    public static final String TEXTO;         // "10"
    public static final String NETO_TEXTO;    // "90" (porcentaje que le corresponde al proveedor)
    /** Costo estimado de la pasarela por cada cobro: porcentaje (EVENTRIX_PASARELA_PCT, defecto 2.9) + fijo en COP (EVENTRIX_PASARELA_FIJO, defecto 1200, o sea 0,30 USD). */
    public static final BigDecimal PASARELA_TASA;
    public static final BigDecimal PASARELA_FIJO;

    static {
        BigDecimal pct = new BigDecimal("10");
        try {
            String v = System.getenv("EVENTRIX_COMISION_PCT");
            if (v != null && !v.isBlank()) {
                BigDecimal x = new BigDecimal(v.trim().replace(',', '.'));
                if (x.signum() >= 0 && x.compareTo(new BigDecimal("50")) <= 0) pct = x;
            }
        } catch (NumberFormatException ignorado) { /* se queda en 10 */ }
        TASA = pct.divide(new BigDecimal("100"));
        TEXTO = pct.stripTrailingZeros().toPlainString();
        NETO_TEXTO = new BigDecimal("100").subtract(pct).stripTrailingZeros().toPlainString();
    }

    static {
        PASARELA_TASA = leer("EVENTRIX_PASARELA_PCT", "2.9", "20").divide(new BigDecimal("100"));
        PASARELA_FIJO = leer("EVENTRIX_PASARELA_FIJO", "1200", "100000");
    }

    private static BigDecimal leer(String variable, String defecto, String maximo) {
        BigDecimal r = new BigDecimal(defecto);
        try {
            String v = System.getenv(variable);
            if (v != null && !v.isBlank()) {
                BigDecimal x = new BigDecimal(v.trim().replace(',', '.'));
                if (x.signum() >= 0 && x.compareTo(new BigDecimal(maximo)) <= 0) r = x;
            }
        } catch (NumberFormatException ignorado) { /* se queda en el valor por defecto */ }
        return r;
    }

    private Comision() {}
}
