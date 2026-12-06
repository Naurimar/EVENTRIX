package eventrix_api.controller;

import eventrix_api.service.ComboService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/combos")
public class ComboController {

    private final ComboService combos;

    public ComboController(ComboService combos) {
        this.combos = combos;
    }

    @GetMapping("/mios")
    public List<Map<String, Object>> mios(Authentication auth) {
        return combos.mios(auth);
    }

    @GetMapping("/catalogo")
    public List<Map<String, Object>> catalogo() {
        return combos.catalogo();
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> crear(@RequestBody Map<String, Object> d, Authentication auth) {
        combos.crear(d, auth);
        return ResponseEntity.ok(Map.of("mensaje", "Combo creado correctamente."));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Map<String, String>> actualizar(@PathVariable Integer id, @RequestBody Map<String, Object> d, Authentication auth) {
        combos.actualizar(id, d, auth);
        return ResponseEntity.ok(Map.of("mensaje", "Combo actualizado correctamente."));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> eliminar(@PathVariable Integer id, Authentication auth) {
        combos.eliminar(id, auth);
        return ResponseEntity.ok(Map.of("mensaje", "Combo eliminado correctamente."));
    }
}
