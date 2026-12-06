package eventrix_api.controller;

import eventrix_api.model.Usuario;
import eventrix_api.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/usuario/bienvenida")
public class BienvenidaController {

    private final UsuarioRepository usuarioRepository;

    public BienvenidaController(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @GetMapping
    public ResponseEntity<Map<String, Boolean>> consultar(
            Authentication authentication) {

        Usuario usuario = obtenerUsuario(authentication);

        return ResponseEntity.ok(
                Map.of(
                        "bienvenidaCompletada",
                        Boolean.TRUE.equals(usuario.getBienvenidaCompletada())
                )
        );
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> completar(
            Authentication authentication) {

        Usuario usuario = obtenerUsuario(authentication);

        usuario.setBienvenidaCompletada(true);
        usuarioRepository.save(usuario);

        return ResponseEntity.ok(
                Map.of(
                        "mensaje", "Bienvenida completada correctamente",
                        "bienvenidaCompletada", true
                )
        );
    }

    private Usuario obtenerUsuario(Authentication authentication) {

        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Debes iniciar sesión"
            );
        }

        return usuarioRepository.findByCorreo(authentication.getName())
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "No se encontró la cuenta autenticada"
                        )
                );
    }
}