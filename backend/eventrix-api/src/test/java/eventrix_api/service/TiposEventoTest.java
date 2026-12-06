package eventrix_api.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** CP-004: el sistema solo acepta bodas, cumpleaños y quinceañeros (decisión DEC-01). */
class TiposEventoTest {

    @Test
    @DisplayName("CP-004 · Tipos permitidos y rechazo de cualquier otro")
    void tipos() {
        assertEquals("Boda", TiposEvento.canonico("boda"));
        assertEquals("Cumpleaños", TiposEvento.canonico(" Cumpleaños "));
        assertEquals("Cumpleaños", TiposEvento.canonico("CUMPLEANOS"));
        assertEquals("Quinceañeros", TiposEvento.canonico("Quinceañeros"));
        assertEquals("Quinceañeros", TiposEvento.canonico("quinceanero"));
        assertNull(TiposEvento.canonico("Evento corporativo"));
        assertNull(TiposEvento.canonico("Grado"));
        assertNull(TiposEvento.canonico(""));
        assertNull(TiposEvento.canonico(null));
    }
}
