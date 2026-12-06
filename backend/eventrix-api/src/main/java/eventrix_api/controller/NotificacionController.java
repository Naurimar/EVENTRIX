package eventrix_api.controller;

import eventrix_api.dto.NotificacionDTO;
import eventrix_api.service.NotificacionService;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notificaciones")
public class NotificacionController {

    private final NotificacionService notificacionService;

    public NotificacionController(
            NotificacionService notificacionService) {
        this.notificacionService = notificacionService;
    }

    @GetMapping
    public List<NotificacionDTO> listar(Authentication auth) {
        return notificacionService.listar(auth);
    }

    @GetMapping("/no-leidas")
    public Map<String, Long> contarNoLeidas(Authentication auth) {
        return Map.of(
                "noLeidas",
                notificacionService.contarNoLeidas(auth)
        );
    }

    @PatchMapping("/{id}/leer")
    public NotificacionDTO marcarLeida(
            @PathVariable Integer id,
            Authentication auth) {
        return notificacionService.marcarLeida(id, auth);
    }

    @PatchMapping("/leer-todas")
    public Map<String, Integer> marcarTodasLeidas(
            Authentication auth) {
        return Map.of(
                "actualizadas",
                notificacionService.marcarTodasLeidas(auth)
        );
    }
}
