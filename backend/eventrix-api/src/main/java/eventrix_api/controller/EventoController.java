package eventrix_api.controller;

import eventrix_api.model.Evento;
import eventrix_api.model.Usuario;
import eventrix_api.repository.EventoRepository;
import eventrix_api.repository.UsuarioRepository;
import eventrix_api.service.EventoService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/eventos")
public class EventoController {

    private final EventoService eventoService;
    private final UsuarioRepository usuarioRepository;
    private final EventoRepository eventoRepository;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public EventoController(
            EventoService eventoService,
            UsuarioRepository usuarioRepository,
            EventoRepository eventoRepository,
            org.springframework.jdbc.core.JdbcTemplate jdbc) {

        this.jdbc = jdbc;
        this.eventoService = eventoService;
        this.usuarioRepository = usuarioRepository;
        this.eventoRepository = eventoRepository;
    }

    private Optional<Usuario> obtenerUsuario(Authentication authentication) {

        if (authentication == null || authentication.getName() == null) {
            return Optional.empty();
        }

        return usuarioRepository.findByCorreo(authentication.getName());
    }

    private String obtenerRol(Usuario usuario) {

        if (usuario == null || usuario.getRol() == null) {
            return "";
        }

        return usuario.getRol().getNombre();
    }

    private boolean esAdministrador(Usuario usuario) {
        return "ADMINISTRADOR".equalsIgnoreCase(obtenerRol(usuario));
    }

    private boolean esCliente(Usuario usuario) {
        return "CLIENTE".equalsIgnoreCase(obtenerRol(usuario));
    }

    private boolean tieneAcceso(Usuario usuario, Evento evento) {

        if (usuario == null || evento == null) {
            return false;
        }

        if (esAdministrador(usuario)) {
            return true;
        }

        return esCliente(usuario)
                && evento.getIdUsuario() != null
                && evento.getIdUsuario().equals(usuario.getId());
    }

    // ADMINISTRADOR: todos los eventos.
    // CLIENTE: exclusivamente sus propios eventos.
    @GetMapping
    public ResponseEntity<?> listar(Authentication authentication) {

        Optional<Usuario> usuarioOptional = obtenerUsuario(authentication);

        if (usuarioOptional.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Usuario usuario = usuarioOptional.get();

        if (esAdministrador(usuario)) {
            return ResponseEntity.ok(eventoService.listarEventos());
        }

        if (esCliente(usuario)) {
            List<Evento> eventos = eventoRepository.findByIdUsuario(
                    usuario.getId());

            return ResponseEntity.ok(eventos);
        }

        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("mensaje",
                        "Tu rol no tiene acceso a la administración de eventos."));
    }

    // Imagen de cada evento: la del servicio que el cliente eligió, solo cuando ya pagó el anticipo (50 %).
    // Si hay un lugar entre los servicios, se usa su imagen; si no, la del primer servicio con imagen.
    @GetMapping("/imagenes")
    public ResponseEntity<?> imagenes(Authentication authentication) {

        Optional<Usuario> usuarioOptional = obtenerUsuario(authentication);

        if (usuarioOptional.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Usuario usuario = usuarioOptional.get();

        if (!esAdministrador(usuario) && !esCliente(usuario)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        String sql = """
                SELECT sl.id_evento AS idEvento, s.imagen_url AS imagenUrl
                  FROM solicitud_servicio sl
                  JOIN servicio s ON s.id_servicio = sl.id_servicio
                  JOIN tipo_servicio t ON t.id_tipo = s.id_tipo
                  JOIN evento e ON e.id_evento = sl.id_evento
                 WHERE sl.estado IN ('CONFIRMADA','EN_EJECUCION','FINALIZADA')
                   AND s.imagen_url IS NOT NULL AND s.imagen_url <> ''
                   AND (SELECT COALESCE(SUM(p.monto),0) FROM pago_servicio p
                         WHERE p.id_solicitud = sl.id_solicitud AND p.estado = 'CONFIRMADO')
                       >= sl.cantidad * sl.precio_unitario * 0.50
                """ + (esAdministrador(usuario) ? "" : " AND e.id_usuario = ? ")
                + " ORDER BY (t.nombre_tipo LIKE 'Lugares%') DESC, sl.id_solicitud";

        List<Map<String, Object>> filas = esAdministrador(usuario)
                ? jdbc.queryForList(sql)
                : jdbc.queryForList(sql, usuario.getId());

        Map<String, String> resultado = new java.util.LinkedHashMap<>();
        for (Map<String, Object> f : filas) {
            resultado.putIfAbsent(String.valueOf(f.get("idEvento")), String.valueOf(f.get("imagenUrl")));
        }
        return ResponseEntity.ok(resultado);
    }

    // Consultar un evento respetando su propietario.
    @GetMapping("/{id}")
    public ResponseEntity<?> buscar(
            @PathVariable Integer id,
            Authentication authentication) {

        Optional<Usuario> usuarioOptional = obtenerUsuario(authentication);

        if (usuarioOptional.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Optional<Evento> eventoOptional = eventoService.buscarPorId(id);

        if (eventoOptional.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Usuario usuario = usuarioOptional.get();
        Evento evento = eventoOptional.get();

        if (!tieneAcceso(usuario, evento)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("mensaje",
                            "No tienes permiso para consultar este evento."));
        }

        return ResponseEntity.ok(evento);
    }

    // El propietario del evento se obtiene de la sesión.
    @PostMapping
    public ResponseEntity<?> crear(
            @RequestBody Evento evento,
            Authentication authentication) {

        Optional<Usuario> usuarioOptional = obtenerUsuario(authentication);

        if (usuarioOptional.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Usuario usuario = usuarioOptional.get();

        if (evento == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "Debes proporcionar los datos del evento."));
        }

        if (esCliente(usuario)) {
            evento.setIdUsuario(usuario.getId());

        } else if (esAdministrador(usuario)) {

            if (evento.getIdUsuario() == null) {
                evento.setIdUsuario(usuario.getId());
            }

        } else {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("mensaje",
                            "Tu rol no tiene permiso para crear eventos."));
        }

        Evento nuevo = eventoService.crearEvento(evento);

        return ResponseEntity.status(HttpStatus.CREATED).body(nuevo);
    }

    // La actualización nunca permite cambiar el propietario del evento.
    @PutMapping("/{id}")
    public ResponseEntity<?> actualizar(
            @PathVariable Integer id,
            @RequestBody Evento datos,
            Authentication authentication) {

        Optional<Usuario> usuarioOptional = obtenerUsuario(authentication);

        if (usuarioOptional.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        if (datos == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("mensaje", "Debes proporcionar los datos del evento."));
        }

        Optional<Evento> eventoOptional = eventoService.buscarPorId(id);

        if (eventoOptional.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Usuario usuario = usuarioOptional.get();
        Evento existente = eventoOptional.get();

        if (!tieneAcceso(usuario, existente)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("mensaje",
                            "No tienes permiso para modificar este evento."));
        }

        // Se conserva el propietario original, ignorando el enviado por el cliente.
        datos.setIdUsuario(existente.getIdUsuario());

        return eventoService.actualizarEvento(id, datos)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // Solo el administrador o el cliente propietario pueden eliminar.
    @DeleteMapping("/{id}")
    public ResponseEntity<?> eliminar(
            @PathVariable Integer id,
            Authentication authentication) {

        Optional<Usuario> usuarioOptional = obtenerUsuario(authentication);

        if (usuarioOptional.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Optional<Evento> eventoOptional = eventoService.buscarPorId(id);

        if (eventoOptional.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Usuario usuario = usuarioOptional.get();
        Evento evento = eventoOptional.get();

        if (!tieneAcceso(usuario, evento)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("mensaje",
                            "No tienes permiso para eliminar este evento."));
        }

        boolean eliminado = eventoService.eliminarEvento(id);

        return eliminado
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}