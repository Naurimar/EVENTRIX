package eventrix_api.controller;

import eventrix_api.service.SolicitudServicioService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/solicitudes-servicio")
public class SolicitudServicioController {

    private final SolicitudServicioService servicio;

    public SolicitudServicioController(SolicitudServicioService servicio) {
        this.servicio = servicio;
    }

    private ResponseEntity<Map<String, String>> ok(String m) { return ResponseEntity.ok(Map.of("mensaje", m)); }

    @PostMapping
    public List<Map<String, Object>> crear(@RequestBody Map<String, Object> d, Authentication auth) {
        return servicio.crear(d, auth);
    }

    @GetMapping("/evento/{idEvento}")
    public Map<String, Object> deEvento(@PathVariable Integer idEvento, Authentication auth) {
        return servicio.deEvento(idEvento, auth);
    }

    @GetMapping("/mis-eventos")
    public List<Map<String, Object>> misEventos(Authentication auth) { return servicio.misEventos(auth); }

    @GetMapping("/recibidas")
    public List<Map<String, Object>> recibidas(Authentication auth) { return servicio.recibidas(auth); }

    @GetMapping("/resumen")
    public Map<String, Object> resumen(Authentication auth) { return servicio.resumen(auth); }

    @PatchMapping("/{id}/responder")
    public ResponseEntity<Map<String, String>> responder(@PathVariable Integer id, @RequestBody Map<String, String> d, Authentication auth) {
        servicio.responder(id, d.get("estado"), d.get("motivo"), auth);
        return ok("Solicitud actualizada");
    }

    @PatchMapping("/{id}/avance")
    public ResponseEntity<Map<String, String>> avance(@PathVariable Integer id, @RequestBody Map<String, String> d, Authentication auth) {
        servicio.avance(id, d.get("estado"), auth);
        return ok("Estado actualizado");
    }

    @PatchMapping("/{id}/cancelar")
    public ResponseEntity<Map<String, String>> cancelar(@PathVariable Integer id, @RequestBody(required = false) Map<String, String> d, Authentication auth) {
        servicio.cancelar(id, d == null ? null : d.get("motivo"), auth);
        return ok("Solicitud cancelada");
    }

    @PostMapping("/{id}/cancelacion")
    public ResponseEntity<Map<String, String>> solicitarCancelacion(@PathVariable Integer id, @RequestBody Map<String, String> d, Authentication auth) {
        servicio.solicitarCancelacion(id, d.get("motivo"), auth);
        return ResponseEntity.ok(Map.of("mensaje", "Solicitud de cancelación enviada"));
    }

    @PatchMapping("/{id}/cancelacion")
    public ResponseEntity<Map<String, String>> resolverCancelacion(@PathVariable Integer id, @RequestBody Map<String, String> d, Authentication auth) {
        servicio.resolverCancelacion(id, d.get("accion"), d.get("motivo"), auth);
        return ResponseEntity.ok(Map.of("mensaje", "Cancelación resuelta"));
    }

    @PostMapping("/{id}/cambio-fecha")
    public ResponseEntity<Map<String, String>> solicitarCambioFecha(@PathVariable Integer id, @RequestBody Map<String, String> d, Authentication auth) {
        servicio.solicitarCambioFecha(id, d.get("fecha"), d.get("motivo"), auth);
        return ResponseEntity.ok(Map.of("mensaje", "Solicitud de cambio de fecha enviada al proveedor"));
    }

    @PatchMapping("/{id}/cambio-fecha")
    public ResponseEntity<Map<String, String>> resolverCambioFecha(@PathVariable Integer id, @RequestBody Map<String, String> d, Authentication auth) {
        servicio.resolverCambioFecha(id, d.get("accion"), d.get("motivo"), auth);
        return ResponseEntity.ok(Map.of("mensaje", "Cambio de fecha resuelto"));
    }

    @PostMapping("/{id}/calificar")
    public ResponseEntity<Map<String, String>> calificar(@PathVariable Integer id, @RequestBody Map<String, Object> d, Authentication auth) {
        Integer c = d.get("calificacion") == null ? null : Integer.valueOf(String.valueOf(d.get("calificacion")));
        servicio.calificar(id, c, d.get("comentario") == null ? null : String.valueOf(d.get("comentario")), auth);
        return ok("¡Gracias por tu calificación!");
    }
}
