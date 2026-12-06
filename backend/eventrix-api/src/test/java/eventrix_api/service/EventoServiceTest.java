package eventrix_api.service;

import eventrix_api.config.Anticipo;
import eventrix_api.config.Comision;
import eventrix_api.model.Evento;
import eventrix_api.repository.EventoRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import java.lang.reflect.Proxy;

/** Pruebas unitarias de reglas de eventos y de dinero (plan ADSO-QA-01: CP-004, CP-005, CP-022). */
class EventoServiceTest {

    // Repositorio de memoria: save devuelve el mismo evento (no se necesita base de datos).
    private final EventoRepository repo = (EventoRepository) Proxy.newProxyInstance(
            EventoRepository.class.getClassLoader(), new Class<?>[]{EventoRepository.class},
            (proxy, metodo, args) -> "save".equals(metodo.getName()) ? args[0] : null);
    private final EventoService servicio = new EventoService(repo);

    private Evento evento(String tipo, LocalDate fecha) {
        Evento e = new Evento();
        e.setNombre("Boda de Ana y Luis");
        e.setTipo(tipo);
        e.setFecha(fecha);
        e.setNumInvitados(80);
        e.setPresupuesto(new BigDecimal("1000000"));
        return e;
    }

    @Test
    @DisplayName("CP-004 · Se aceptan solo bodas, cumpleaños y quinceañeros (DEC-01)")
    void soloTresTipos() {
        LocalDate futura = LocalDate.now().plusDays(30);
        assertEquals("Boda", servicio.crearEvento(evento("Boda", futura)).getTipo());
        assertEquals("Cumpleaños", servicio.crearEvento(evento("cumpleanos", futura)).getTipo());
        assertEquals("Quinceañeros", servicio.crearEvento(evento("Quinceañeros", futura)).getTipo());
        assertThrows(ResponseStatusException.class, () -> servicio.crearEvento(evento("Evento corporativo", futura)));
        assertThrows(ResponseStatusException.class, () -> servicio.crearEvento(evento("Grado", futura)));
    }

    @Test
    @DisplayName("CP-005 · No se crean eventos con fecha pasada, sin fecha o con datos inválidos")
    void fechaYDatos() {
        assertThrows(ResponseStatusException.class, () -> servicio.crearEvento(evento("Boda", LocalDate.now().minusDays(1))));
        assertThrows(ResponseStatusException.class, () -> servicio.crearEvento(evento("Boda", null)));
        Evento negativo = evento("Boda", LocalDate.now().plusDays(10));
        negativo.setPresupuesto(new BigDecimal("-5"));
        assertThrows(ResponseStatusException.class, () -> servicio.crearEvento(negativo));
        Evento sinNombre = evento("Boda", LocalDate.now().plusDays(10));
        sinNombre.setNombre("  ");
        assertThrows(ResponseStatusException.class, () -> servicio.crearEvento(sinNombre));
    }

    @Test
    @DisplayName("CP-022 · Anticipo fijo del 50 % y comisión dentro de lo acordado")
    void reglasDeDinero() {
        assertEquals(50, Anticipo.PORCENTAJE);
        assertEquals(0, Anticipo.TASA.compareTo(new BigDecimal("0.50")));
        assertTrue(Comision.TASA.signum() >= 0 && Comision.TASA.compareTo(new BigDecimal("0.50")) <= 0);
        assertEquals(0, new BigDecimal(Comision.TEXTO).add(new BigDecimal(Comision.NETO_TEXTO)).compareTo(new BigDecimal("100")));
    }
}

