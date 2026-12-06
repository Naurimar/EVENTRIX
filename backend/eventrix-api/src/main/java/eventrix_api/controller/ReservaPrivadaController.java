package eventrix_api.controller;

import eventrix_api.service.ReservaPrivadaService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reservas-privadas")
@CrossOrigin(origins = {"http://localhost:3000", "http://localhost:5173", "http://localhost:5174"})
public class ReservaPrivadaController {

    private final ReservaPrivadaService service;

    public ReservaPrivadaController(ReservaPrivadaService service) { this.service = service; }

    @GetMapping("/{id}/anticipo")
    public Map<String, Object> anticipo(@PathVariable int id, Authentication a) { return service.anticipo(id, a); }

    @GetMapping("/{id}/mensajes")
    public List<Map<String, Object>> mensajes(@PathVariable int id, Authentication a) { return service.mensajes(id, a); }

    @PostMapping("/{id}/mensajes")
    public ResponseEntity<?> enviar(@PathVariable int id, @RequestBody Map<String, Object> body, Authentication a) {
        String texto = body.get("texto") == null ? null : String.valueOf(body.get("texto"));
        return ResponseEntity.status(HttpStatus.CREATED).body(service.enviarMensaje(id, texto, a));
    }

    @GetMapping("/{id}/visitas")
    public List<Map<String, Object>> visitas(@PathVariable int id, Authentication a) { return service.visitas(id, a); }

    @PostMapping("/{id}/visitas")
    public ResponseEntity<?> solicitarVisita(@PathVariable int id, @RequestBody Map<String, Object> body, Authentication a) {
        String fecha = body.get("fechaHora") == null ? null : String.valueOf(body.get("fechaHora"));
        String nota = body.get("nota") == null ? null : String.valueOf(body.get("nota"));
        return ResponseEntity.status(HttpStatus.CREATED).body(service.solicitarVisita(id, fecha, nota, a));
    }

    @PutMapping("/visitas/{idVisita}")
    public Map<String, Object> responderVisita(@PathVariable long idVisita, @RequestBody Map<String, Object> body, Authentication a) {
        String estado = body.get("estado") == null ? null : String.valueOf(body.get("estado"));
        String motivo = body.get("motivo") == null ? null : String.valueOf(body.get("motivo"));
        return service.responderVisita(idVisita, estado, motivo, a);
    }

    @PutMapping("/visitas/{idVisita}/reprogramar")
    public Map<String, Object> reprogramarVisita(@PathVariable long idVisita, @RequestBody Map<String, Object> body, Authentication a) {
        String fecha = body.get("fechaHora") == null ? null : String.valueOf(body.get("fechaHora"));
        String nota = body.get("nota") == null ? null : String.valueOf(body.get("nota"));
        return service.reprogramarVisita(idVisita, fecha, nota, a);
    }

    @GetMapping("/servicio/{idServicio}/media")
    public List<Map<String, Object>> media(@PathVariable int idServicio, Authentication a) { return service.media(idServicio, a); }

    @PostMapping("/servicio/{idServicio}/media")
    public ResponseEntity<?> agregarMedia(@PathVariable int idServicio, @RequestBody Map<String, Object> body, Authentication a) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.agregarMedia(idServicio, body, a));
    }

    @DeleteMapping("/media/{idMedia}")
    public ResponseEntity<Void> eliminarMedia(@PathVariable int idMedia, Authentication a) {
        service.eliminarMedia(idMedia, a);
        return ResponseEntity.noContent().build();
    }
}
