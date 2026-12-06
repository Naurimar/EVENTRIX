package eventrix_api.controller;

import eventrix_api.service.PagosService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Pagos electronicos. El rol de cada operacion se valida ademas dentro del servicio. */
@RestController
@RequestMapping("/api/pagos-stripe")
@CrossOrigin(origins = {"http://localhost:3000", "http://localhost:5173", "http://localhost:5174"})
public class PagosController {

    private final PagosService service;

    public PagosController(PagosService service) { this.service = service; }

    @GetMapping("/estado")
    public Map<String, Object> estado() { return service.estadoPasarela(); }

    // ---- cliente
    @GetMapping("/solicitud/{id}")
    public Map<String, Object> listar(@PathVariable int id, Authentication a) { return service.listar(id, a); }

    @PostMapping("/solicitud/{id}/checkout")
    public Map<String, Object> checkout(@PathVariable int id, @RequestBody Map<String, Object> body, Authentication a) {
        return service.crearCheckout(id, body == null ? null : body.get("monto"), body == null ? null : body.get("medio"), a);
    }

    /** Servicios de un evento con su siguiente pago, para elegir cuales pagar juntos. */
    @GetMapping("/evento/{idEvento}/pendientes")
    public Map<String, Object> pendientes(@PathVariable int idEvento, Authentication a) { return service.pendientesDeEvento(idEvento, a); }

    /** Un solo cobro por varios servicios; la plataforma reparte despues a cada proveedor. */
    @PostMapping("/checkout-grupo")
    public Map<String, Object> checkoutGrupo(@RequestBody Map<String, Object> body, Authentication a) {
        Object ids = body == null ? null : body.get("idsSolicitud");
        return service.crearCheckoutGrupo(ids instanceof List<?> l ? l : null, body == null ? null : body.get("medio"), a);
    }

    @PostMapping("/sincronizar")
    public Map<String, Object> sincronizar(Authentication a) { return service.sincronizar(a); }

    // ---- proveedor
    @GetMapping("/proveedor/cuenta")
    public Map<String, Object> miCuenta(Authentication a) { return service.miCuenta(a); }

    @PostMapping("/proveedor/cuenta/vincular")
    public Map<String, Object> vincular(Authentication a) { return service.iniciarVinculacion(a); }

    @GetMapping("/proveedor/liquidaciones")
    public List<Map<String, Object>> misLiquidaciones(Authentication a) { return service.misLiquidaciones(a); }

    @GetMapping("/proveedor/pagos")
    public List<Map<String, Object>> misPagos(Authentication a) { return service.misPagos(a); }

    // ---- administrador
    @GetMapping("/admin/resumen")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMINISTRADOR')")
    public Map<String, Object> resumen(Authentication a) { return service.resumen(a); }

    @GetMapping("/admin/pagos")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<Map<String, Object>> pagos(@RequestParam(required = false) String estado,
                                           @RequestParam(required = false) Integer proveedor, Authentication a) {
        return service.pagos(estado, proveedor, a);
    }

    @GetMapping("/admin/liquidaciones")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<Map<String, Object>> liquidaciones(Authentication a) { return service.liquidaciones(a); }

    @GetMapping("/admin/proveedores")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<Map<String, Object>> proveedores(Authentication a) { return service.proveedoresStripe(a); }
}
