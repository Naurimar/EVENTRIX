package eventrix_api.config;

import java.math.BigDecimal;

/** Anticipo fijo de toda la plataforma: 50 % del valor del servicio. No depende de variables de entorno. */
public final class Anticipo {
    public static final int PORCENTAJE = 50;
    public static final BigDecimal TASA = new BigDecimal("0.50");

    private Anticipo() {}
}
