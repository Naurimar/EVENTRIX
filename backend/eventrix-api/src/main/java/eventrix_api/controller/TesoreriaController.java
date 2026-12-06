package eventrix_api.controller;

import eventrix_api.service.TesoreriaService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMINISTRADOR')")
@RequestMapping("/api/tesoreria")
@CrossOrigin(origins = {"http://localhost:3000", "http://localhost:5173", "http://localhost:5174"})
public class TesoreriaController {

    private final TesoreriaService service;

    public TesoreriaController(TesoreriaService service) { this.service = service; }

    @GetMapping("/movimientos")
    public List<Map<String, Object>> movimientos(@RequestParam(required = false) String tipo,
                                                 @RequestParam(required = false) Integer proveedor,
                                                 @RequestParam(required = false) Integer cliente,
                                                 @RequestParam(required = false) Integer reserva,
                                                 @RequestParam(required = false) String desde,
                                                 @RequestParam(required = false) String hasta, Authentication a) {
        return service.movimientos(tipo, proveedor, cliente, reserva, desde, hasta, a);
    }

    @GetMapping("/actores")
    public Map<String, Object> actores(Authentication a) { return service.actores(a); }

    @GetMapping("/comisiones")
    public Map<String, Object> comisiones(Authentication a) { return service.comisiones(a); }
}
