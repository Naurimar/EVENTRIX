package eventrix_api.controller;

import eventrix_api.dto.InvitadoEventoRequest;
import eventrix_api.model.Evento;
import eventrix_api.model.Invitado;
import eventrix_api.model.Usuario;
import eventrix_api.repository.EventoRepository;
import eventrix_api.repository.InvitadoRepository;
import eventrix_api.repository.UsuarioRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/invitados")
public class InvitadoController {

    private final InvitadoRepository invitadoRepository;
    private final EventoRepository eventoRepository;
    private final UsuarioRepository usuarioRepository;

    public InvitadoController(
            InvitadoRepository invitadoRepository,
            EventoRepository eventoRepository,
            UsuarioRepository usuarioRepository) {

        this.invitadoRepository = invitadoRepository;
        this.eventoRepository = eventoRepository;
        this.usuarioRepository = usuarioRepository;
    }

    private Optional<Usuario> obtenerUsuario(
            Authentication authentication) {

        if (authentication == null
                || authentication.getName() == null) {
            return Optional.empty();
        }

        return usuarioRepository.findByCorreo(
                authentication.getName());
    }

    private String obtenerRol(Usuario usuario) {

        if (usuario == null || usuario.getRol() == null) {
            return "";
        }

        return usuario.getRol().getNombre();
    }

    private boolean esAdministrador(Usuario usuario) {
        return "ADMINISTRADOR".equalsIgnoreCase(
                obtenerRol(usuario));
    }

    private boolean esCliente(Usuario usuario) {
        return "CLIENTE".equalsIgnoreCase(
                obtenerRol(usuario));
    }

    // Devuelve null cuando el usuario tiene acceso al evento.
    private ResponseEntity<?> validarAccesoEvento(
            Integer idEvento,
            Authentication authentication) {

        Optional<Usuario> usuarioOptional = obtenerUsuario(
                authentication);

        if (usuarioOptional.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensaje",
                            "Debes iniciar sesión para realizar esta operación."));
        }

        Optional<Evento> eventoOptional = eventoRepository.findById(
                idEvento);

        if (eventoOptional.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Usuario usuario = usuarioOptional.get();
        Evento evento = eventoOptional.get();

        if (esAdministrador(usuario)) {
            return null;
        }

        if (esCliente(usuario)
                && evento.getIdUsuario() != null
                && evento.getIdUsuario().equals(usuario.getId())) {
            return null;
        }

        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("mensaje",
                        "No tienes permiso para administrar los invitados de este evento."));
    }

    private ResponseEntity<?> validarInvitado(Invitado invitado) {

        if (invitado == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje",
                            "Debes proporcionar los datos del invitado."));
        }

        if (invitado.getNombre() == null
                || invitado.getNombre().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje",
                            "El nombre del invitado es obligatorio."));
        }

        if (invitado.getNombre().length() > 100) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje",
                            "El nombre no puede superar los 100 caracteres."));
        }

        try {
            invitado.setNombre(eventrix_api.service.Validaciones.nombre(invitado.getNombre(), "El nombre del invitado", true));
            invitado.setCorreo(eventrix_api.service.Validaciones.correo(invitado.getCorreo(), "El correo", false));
            invitado.setTelefono(eventrix_api.service.Validaciones.telefono(invitado.getTelefono(), "El teléfono del invitado", true));
            invitado.setRestriccionDietetica(eventrix_api.service.Validaciones.mixto(
                    invitado.getRestriccionDietetica(), "La restricción dietética", 1, 100, false));
        } catch (org.springframework.web.server.ResponseStatusException e) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", e.getReason()));
        }

        if (invitado.getCorreo() != null
                && invitado.getCorreo().length() > 150) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje",
                            "El correo no puede superar los 150 caracteres."));
        }

        if (invitado.getTelefono() != null
                && invitado.getTelefono().length() > 30) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje",
                            "El teléfono no puede superar los 30 caracteres."));
        }

        if (invitado.getRestriccionDietetica() != null
                && invitado.getRestriccionDietetica().length() > 100) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje",
                            "La restricción dietética no puede superar los 100 caracteres."));
        }

        return null;
    }

    private boolean estadoRsvpValido(String estado) {
        return estado != null
                && ("Pendiente".equalsIgnoreCase(estado)
                || "Confirmado".equalsIgnoreCase(estado)
                || "Rechazado".equalsIgnoreCase(estado));
    }

    // ADMINISTRADOR: todos los eventos.
    // CLIENTE: solamente sus eventos.
    @GetMapping("/eventos")
    public ResponseEntity<?> listarEventos(
            Authentication authentication) {

        Optional<Usuario> usuarioOptional = obtenerUsuario(
                authentication);

        if (usuarioOptional.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Usuario usuario = usuarioOptional.get();

        if (esAdministrador(usuario)) {
            return ResponseEntity.ok(
                    invitadoRepository.listarEventos());
        }

        if (esCliente(usuario)) {
            return ResponseEntity.ok(
                    invitadoRepository.listarEventosPorUsuario(
                            usuario.getId()));
        }

        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("mensaje",
                        "Tu rol no tiene acceso a la administración de invitados."));
    }

    // LISTAR MESAS DE UN EVENTO AUTORIZADO
    @GetMapping("/eventos/{idEvento}/mesas")
    public ResponseEntity<?> listarMesasPorEvento(
            @PathVariable Integer idEvento,
            Authentication authentication) {

        ResponseEntity<?> acceso = validarAccesoEvento(
                idEvento, authentication);

        if (acceso != null) {
            return acceso;
        }

        return ResponseEntity.ok(
                invitadoRepository.listarMesasPorEvento(idEvento));
    }

    // AGREGAR UNA MESA AL EVENTO
    @PostMapping("/eventos/{idEvento}/mesas")
    public ResponseEntity<?> agregarMesa(
            @PathVariable Integer idEvento,
            @RequestBody(required = false) Map<String, Integer> datos,
            Authentication authentication) {

        ResponseEntity<?> acceso = validarAccesoEvento(
                idEvento, authentication);

        if (acceso != null) {
            return acceso;
        }

        int cantidad = datos != null && datos.get("cantidad") != null ? datos.get("cantidad") : 1;
        int capacidad = datos != null && datos.get("capacidad") != null ? datos.get("capacidad") : 10;
        if (cantidad < 1 || cantidad > 500 || capacidad < 1 || capacidad > 50) {
            return ResponseEntity.badRequest().body(Map.of("mensaje",
                    "Indica entre 1 y 500 mesas, con capacidad de 1 a 50 personas."));
        }
        invitadoRepository.agregarMesas(idEvento, cantidad, capacidad);
        return ResponseEntity.ok(
                invitadoRepository.listarMesasPorEvento(idEvento));
    }

    // CAMBIAR CAPACIDAD DE UNA MESA, O DE TODAS (idMesa = 0)
    @PatchMapping("/eventos/{idEvento}/mesas/{idMesa}")
    public ResponseEntity<?> cambiarCapacidadMesa(
            @PathVariable Integer idEvento,
            @PathVariable Integer idMesa,
            @RequestBody Map<String, Integer> datos,
            Authentication authentication) {

        ResponseEntity<?> acceso = validarAccesoEvento(idEvento, authentication);
        if (acceso != null) {
            return acceso;
        }
        Integer capacidad = datos == null ? null : datos.get("capacidad");
        if (capacidad == null || capacidad < 1 || capacidad > 50) {
            return ResponseEntity.badRequest().body(Map.of("mensaje",
                    "La capacidad debe estar entre 1 y 50 personas."));
        }
        String error = idMesa == 0
                ? invitadoRepository.cambiarCapacidadTodas(idEvento, capacidad)
                : invitadoRepository.cambiarCapacidadMesa(idEvento, idMesa, capacidad);
        if (error != null) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", error));
        }
        return ResponseEntity.ok(invitadoRepository.listarMesasPorEvento(idEvento));
    }

    // ELIMINAR UNA MESA VACÍA
    @DeleteMapping("/eventos/{idEvento}/mesas/{idMesa}")
    public ResponseEntity<?> eliminarMesa(
            @PathVariable Integer idEvento,
            @PathVariable Integer idMesa,
            Authentication authentication) {

        ResponseEntity<?> acceso = validarAccesoEvento(idEvento, authentication);
        if (acceso != null) {
            return acceso;
        }
        String error = invitadoRepository.eliminarMesa(idEvento, idMesa);
        if (error != null) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", error));
        }
        return ResponseEntity.ok(invitadoRepository.listarMesasPorEvento(idEvento));
    }

    // LISTAR INVITADOS DEL EVENTO AUTORIZADO
    @GetMapping("/eventos/{idEvento}/invitados")
    public ResponseEntity<?> listarInvitadosPorEvento(
            @PathVariable Integer idEvento,
            Authentication authentication) {

        ResponseEntity<?> acceso = validarAccesoEvento(
                idEvento, authentication);

        if (acceso != null) {
            return acceso;
        }

        return ResponseEntity.ok(
                invitadoRepository.listarInvitadosPorEvento(idEvento));
    }

    // CREAR INVITADO DIRECTAMENTE DENTRO DEL EVENTO
    @PostMapping("/eventos/{idEvento}/invitados")
    public ResponseEntity<?> registrarEnEvento(
            @PathVariable Integer idEvento,
            @RequestBody(required = false) InvitadoEventoRequest datos,
            Authentication authentication) {

        ResponseEntity<?> acceso = validarAccesoEvento(
                idEvento, authentication);

        if (acceso != null) {
            return acceso;
        }

        if (datos == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje",
                            "Debes proporcionar los datos del invitado."));
        }

        Invitado invitado = new Invitado();
        invitado.setNombre(datos.getNombre());
        invitado.setCorreo(datos.getCorreo());
        invitado.setTelefono(datos.getTelefono());
        invitado.setRestriccionDietetica(
                datos.getRestriccionDietetica());

        ResponseEntity<?> validacion = validarInvitado(invitado);

        if (validacion != null) {
            return validacion;
        }

        String estadoRsvp = datos.getEstadoRsvp();

        if (estadoRsvp == null || estadoRsvp.isBlank()) {
            estadoRsvp = "Pendiente";
        }

        if (!estadoRsvpValido(estadoRsvp)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje",
                            "El estado RSVP no es válido."));
        }

        try {
            Integer idInvitado = invitadoRepository.registrarEnEvento(
                    invitado,
                    idEvento,
                    datos.getIdMesa(),
                    estadoRsvp);

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(Map.of(
                            "mensaje",
                            "Invitado registrado en el evento correctamente.",
                            "idInvitado",
                            idInvitado));

        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("mensaje", e.getMessage()));

        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("mensaje",
                            "No se pudo registrar el invitado. Verifica los datos y la mesa seleccionada."));
        }
    }

    // ACTUALIZAR DATOS DE UN INVITADO DEL EVENTO
    @PutMapping("/eventos/{idEvento}/invitados/{idInvitado}")
    public ResponseEntity<?> actualizarInvitado(
            @PathVariable Integer idEvento,
            @PathVariable Integer idInvitado,
            @RequestBody(required = false) Invitado invitado,
            Authentication authentication) {

        ResponseEntity<?> acceso = validarAccesoEvento(
                idEvento, authentication);

        if (acceso != null) {
            return acceso;
        }

        ResponseEntity<?> validacion = validarInvitado(invitado);

        if (validacion != null) {
            return validacion;
        }

        boolean actualizado =
                invitadoRepository.actualizarDatosInvitadoEnEvento(
                        idEvento,
                        idInvitado,
                        invitado);

        if (!actualizado) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(
                Map.of("mensaje",
                        "Datos del invitado actualizados correctamente."));
    }

    // ACTUALIZAR RSVP
    @PatchMapping("/eventos/{idEvento}/invitados/{idInvitado}/rsvp")
    public ResponseEntity<?> actualizarRsvp(
            @PathVariable Integer idEvento,
            @PathVariable Integer idInvitado,
            @RequestBody(required = false) Map<String, String> datos,
            Authentication authentication) {

        ResponseEntity<?> acceso = validarAccesoEvento(
                idEvento, authentication);

        if (acceso != null) {
            return acceso;
        }

        if (datos == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje",
                            "Debes proporcionar el estado RSVP."));
        }

        String estadoRsvp = datos.get("estadoRsvp");

        if (!estadoRsvpValido(estadoRsvp)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje",
                            "El estado RSVP no es válido."));
        }

        boolean actualizado = invitadoRepository.actualizarRsvp(
                idEvento,
                idInvitado,
                estadoRsvp);

        if (!actualizado) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(
                Map.of("mensaje",
                        "Estado RSVP actualizado correctamente."));
    }

    // ACTUALIZAR MESA
    @PatchMapping("/eventos/{idEvento}/invitados/{idInvitado}/mesa")
    public ResponseEntity<?> actualizarMesa(
            @PathVariable Integer idEvento,
            @PathVariable Integer idInvitado,
            @RequestBody(required = false) Map<String, Integer> datos,
            Authentication authentication) {

        ResponseEntity<?> acceso = validarAccesoEvento(
                idEvento, authentication);

        if (acceso != null) {
            return acceso;
        }

        if (datos == null || !datos.containsKey("idMesa")) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje",
                            "Debes proporcionar idMesa. Usa null para retirar la asignación."));
        }

        Integer idMesa = datos.get("idMesa");

        try {
            boolean actualizado = invitadoRepository.actualizarMesa(
                    idEvento,
                    idInvitado,
                    idMesa);

            if (!actualizado) {
                return ResponseEntity.notFound().build();
            }

            return ResponseEntity.ok(
                    Map.of("mensaje",
                            "Mesa actualizada correctamente."));

        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("mensaje", e.getMessage()));
        }
    }

    // ELIMINAR EL INVITADO DEL EVENTO
    @DeleteMapping("/eventos/{idEvento}/invitados/{idInvitado}")
    public ResponseEntity<?> eliminarInvitado(
            @PathVariable Integer idEvento,
            @PathVariable Integer idInvitado,
            Authentication authentication) {

        ResponseEntity<?> acceso = validarAccesoEvento(
                idEvento, authentication);

        if (acceso != null) {
            return acceso;
        }

        try {
            boolean eliminado = invitadoRepository.eliminarDeEvento(
                    idEvento,
                    idInvitado);

            if (!eliminado) {
                return ResponseEntity.notFound().build();
            }

            return ResponseEntity.ok(
                    Map.of("mensaje",
                            "Invitado eliminado del evento correctamente."));

        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("mensaje", e.getMessage()));

        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("mensaje",
                            "No se pudo eliminar el invitado porque tiene información relacionada."));
        }
    }
}