package eventrix_api.service;

import eventrix_api.model.Evento;
import eventrix_api.repository.EventoRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

@Service
public class EventoService {

    private final EventoRepository eventoRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private EventoLimpiezaService limpieza;

    public EventoService(EventoRepository eventoRepository) {
        this.eventoRepository = eventoRepository;
    }

    @Transactional(readOnly = true)
    public List<Evento> listarEventos() {
        return eventoRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<Evento> buscarPorId(Integer id) {
        return eventoRepository.findById(id);
    }

    @Transactional
    public Evento crearEvento(Evento evento) {
        validar(evento);
        if (evento.getFecha().isBefore(java.time.LocalDate.now())) {
            throw invalido("La fecha del evento no puede ser anterior a hoy.");
        }
        evento.setIdEvento(null);
        return eventoRepository.save(evento);
    }

    @Transactional
    public Optional<Evento> actualizarEvento(Integer id, Evento datos) {
        validar(datos);
        return eventoRepository.findById(id)
                .map(evento -> {
                    if (!datos.getFecha().equals(evento.getFecha()) && datos.getFecha().isBefore(java.time.LocalDate.now())) {
                        throw invalido("La fecha del evento no puede ser anterior a hoy.");
                    }
                    evento.setNombre(datos.getNombre());
                    evento.setTipo(datos.getTipo());
                    evento.setFecha(datos.getFecha());
                    evento.setHoraInicio(datos.getHoraInicio());
                    evento.setPresupuesto(datos.getPresupuesto());
                    evento.setEstado(datos.getEstado());
                    evento.setTematica(datos.getTematica());
                    evento.setUbicacion(datos.getUbicacion());
                    evento.setNumInvitados(datos.getNumInvitados());
                    evento.setIdUsuario(datos.getIdUsuario());
                    evento.setIdCliente(datos.getIdCliente());
                    return eventoRepository.save(evento);
                });
    }

    private void validar(Evento e) {
        if (e == null) {
            throw invalido("Debes proporcionar los datos del evento.");
        }

        String nombre = e.getNombre() == null ? "" : e.getNombre().trim();

        if (nombre.length() < 3 || nombre.length() > 120 || !textoPermitido(nombre)) {
            throw invalido("El nombre debe tener entre 3 y 120 caracteres válidos.");
        }

        e.setNombre(nombre);

        if (e.getTipo() == null || e.getTipo().isBlank() || e.getTipo().length() > 60) {
            throw invalido("Selecciona el tipo de celebración.");
        }

        String tipo = TiposEvento.canonico(e.getTipo());
        if (tipo == null) {
            throw invalido("EVENTRIX solo gestiona bodas, cumpleaños y quinceañeros.");
        }
        e.setTipo(tipo);

        if (e.getFecha() == null) {
            throw invalido("Indica la fecha del evento.");
        }

        if (e.getPresupuesto() == null) {
            e.setPresupuesto(java.math.BigDecimal.ZERO);
        }

        if (e.getPresupuesto().signum() < 0 ||
            e.getPresupuesto().compareTo(new java.math.BigDecimal("999999999999")) > 0) {
            throw invalido("El presupuesto no es válido.");
        }

        if (e.getNumInvitados() == null) {
            e.setNumInvitados(0);
        }

        if (e.getNumInvitados() < 0 || e.getNumInvitados() > 100000) {
            throw invalido("La cantidad de invitados no es válida.");
        }

        if (e.getUbicacion() != null) {
            String ubicacion = e.getUbicacion().trim();

            if (ubicacion.length() > 200 || (!ubicacion.isEmpty() && !textoPermitido(ubicacion))) {
                throw invalido("La ubicación contiene caracteres no permitidos o es demasiado larga.");
            }

            e.setUbicacion(ubicacion.isEmpty() ? null : ubicacion);
        }
    }

    private boolean textoPermitido(String texto) {
        return texto.codePoints().allMatch(c ->
                Character.isLetterOrDigit(c) || " .,'#-/()".indexOf(c) >= 0
        );
    }

    private ResponseStatusException invalido(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }

    @Transactional
    public boolean eliminarEvento(Integer id) {
        if (!eventoRepository.existsById(id)) {
            return false;
        }

        if (limpieza != null) limpieza.eliminarDependencias(id);
        eventoRepository.deleteById(id);
        eventoRepository.flush();
        return true;
    }
}