package eventrix_api.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** CP-014 / CP-015: la comisión de EVENTRIX se descuenta una sola vez, sobre el total de la reserva. */
class ComisionTest {

    private static BigDecimal d(String v) { return new BigDecimal(v); }

    @Test
    @DisplayName("CP-015 · El descuento total es el 10 %: el anticipo lleva el 10 % menos la pasarela y el saldo solo la pasarela")
    void totalDiezPorCiento() {
        BigDecimal total = d("1000000");
        BigDecimal primero = PagosService.comisionDelPago(total, d("0"), d("500000"));
        BigDecimal segundo = PagosService.comisionDelPago(total, d("500000"), d("500000"));
        assertEquals(0, d("84300.00").compareTo(primero));   // 100.000 - 15.700 (2,9 % de 500.000 + 1.200)
        assertEquals(0, d("15700.00").compareTo(segundo));
        assertEquals(0, d("100000.00").compareTo(primero.add(segundo)));
    }

    @Test
    @DisplayName("CP-015 · La comisión nunca supera lo pagado ni el porcentaje del total")
    void sinPasarseDelTotal() {
        assertEquals(0, d("50.00").compareTo(PagosService.comisionAcumulada(d("1000"), d("50"))));
        assertEquals(0, d("0.00").compareTo(PagosService.comisionAcumulada(d("1000"), d("500")))); // montos muy pequeños: la pasarela absorbe todo el 10 %
        assertEquals(0, d("100.00").compareTo(PagosService.comisionAcumulada(d("1000"), d("1000"))));
    }
}
