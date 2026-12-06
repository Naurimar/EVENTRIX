package eventrix_api.controller;

import eventrix_api.service.ReporteFinancieroService;
import eventrix_api.service.ReporteFinancieroService.Filtros;
import eventrix_api.service.ReporteFinancieroService.Tabla;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMINISTRADOR')")
@RequestMapping("/api/reportes-financieros")
@CrossOrigin(origins = {"http://localhost:3000", "http://localhost:5173", "http://localhost:5174"})
public class ReporteFinancieroController {

    private final ReporteFinancieroService service;

    public ReporteFinancieroController(ReporteFinancieroService service) { this.service = service; }

    /** Vista en pantalla (JSON). */
    @GetMapping("/{tipo}")
    public Map<String, Object> ver(@PathVariable String tipo,
                                   @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                   @RequestParam(required = false) String proveedor, @RequestParam(required = false) String cliente,
                                   @RequestParam(required = false) String reserva, @RequestParam(required = false) String factura,
                                   @RequestParam(required = false) String estado, Authentication a) {
        Filtros f = service.filtros(desde, hasta, proveedor, cliente, reserva, factura, estado);
        Tabla t = service.generar(tipo, f, a);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("titulo", t.titulo());
        r.put("columnas", t.columnas());
        r.put("filas", t.filas());
        r.put("resumen", t.resumen());
        return r;
    }

    @GetMapping("/{tipo}/excel")
    public ResponseEntity<byte[]> excel(@PathVariable String tipo,
                                        @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                        @RequestParam(required = false) String proveedor, @RequestParam(required = false) String cliente,
                                        @RequestParam(required = false) String reserva, @RequestParam(required = false) String factura,
                                        @RequestParam(required = false) String estado, Authentication a) {
        Tabla t = service.generar(tipo, service.filtros(desde, hasta, proveedor, cliente, reserva, factura, estado), a);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"reporte-" + tipo + "-" + LocalDate.now() + ".xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(service.excel(t));
    }

    @GetMapping("/{tipo}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable String tipo,
                                      @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
                                      @RequestParam(required = false) String proveedor, @RequestParam(required = false) String cliente,
                                      @RequestParam(required = false) String reserva, @RequestParam(required = false) String factura,
                                      @RequestParam(required = false) String estado, Authentication a) {
        Tabla t = service.generar(tipo, service.filtros(desde, hasta, proveedor, cliente, reserva, factura, estado), a);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"reporte-" + tipo + "-" + LocalDate.now() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(service.pdf(t));
    }
}
