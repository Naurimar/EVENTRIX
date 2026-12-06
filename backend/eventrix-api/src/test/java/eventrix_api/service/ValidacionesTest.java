package eventrix_api.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Pruebas unitarias de las reglas de validación (plan ADSO-QA-01: CP-005, CP-019, CP-020, CP-021). */
class ValidacionesTest {

    @Test
    @DisplayName("CP-019 · Contraseña: 8 a 15 caracteres con letras y números")
    void clave() {
        assertDoesNotThrow(() -> Validaciones.clave("Eventrix2026"));
        assertThrows(ResponseStatusException.class, () -> Validaciones.clave("corta1"));          // menos de 8
        assertThrows(ResponseStatusException.class, () -> Validaciones.clave("SoloLetrasAqui"));  // sin números
        assertThrows(ResponseStatusException.class, () -> Validaciones.clave("12345678"));        // sin letras
        assertThrows(ResponseStatusException.class, () -> Validaciones.clave("Eventrix2026Largo99")); // más de 15
        assertThrows(ResponseStatusException.class, () -> Validaciones.clave(null));
    }

    @Test
    @DisplayName("CP-020 · Teléfono colombiano: celular (3…) o fijo con indicativo (60…) de 10 dígitos")
    void telefono() {
        assertEquals("3001234567", Validaciones.telefono("3001234567", "Teléfono", true));
        assertEquals("6045551234", Validaciones.telefono("6045551234", "Teléfono", true));
        assertThrows(ResponseStatusException.class, () -> Validaciones.telefono("2001234567", "Teléfono", true));
        assertThrows(ResponseStatusException.class, () -> Validaciones.telefono("30012345", "Teléfono", true));
        assertThrows(ResponseStatusException.class, () -> Validaciones.telefono("abcdefghij", "Teléfono", true));
    }

    @Test
    @DisplayName("CP-021 · Dirección de un lugar: obligatoria y con formato de dirección colombiana")
    void direccion() {
        assertDoesNotThrow(() -> Validaciones.direccion("Calle 72 # 45-30, Barranquilla"));
        assertDoesNotThrow(() -> Validaciones.direccion("Cra. 53 # 80-15"));
        assertDoesNotThrow(() -> Validaciones.direccion("Vereda La Esperanza, Guatapé"));
        assertThrows(ResponseStatusException.class, () -> Validaciones.direccion(""));
        assertThrows(ResponseStatusException.class, () -> Validaciones.direccion(null));
        assertThrows(ResponseStatusException.class, () -> Validaciones.direccion("asdfgh asdf"));
        assertThrows(ResponseStatusException.class, () -> Validaciones.direccion("Calle sin numero"));
        assertThrows(ResponseStatusException.class, () -> Validaciones.direccion("aaaaaaaaa"));
        assertThrows(ResponseStatusException.class, () -> Validaciones.direccion("Calle 1 <script>alert(1)</script>"));
    }

    @Test
    @DisplayName("CP-005 · Correo electrónico con formato válido")
    void correo() {
        assertEquals("ana@empresa.com.co", Validaciones.correo("ana@empresa.com.co", "Correo", true));
        assertThrows(ResponseStatusException.class, () -> Validaciones.correo("ana@gmail", "Correo", true));
        assertThrows(ResponseStatusException.class, () -> Validaciones.correo("ana.com", "Correo", true));
        assertThrows(ResponseStatusException.class, () -> Validaciones.correo("", "Correo", true));
    }
}
