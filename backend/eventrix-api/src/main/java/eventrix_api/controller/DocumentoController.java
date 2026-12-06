package eventrix_api.controller;

import eventrix_api.service.DocumentoService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/documentos")
@CrossOrigin(origins = {"http://localhost:3000", "http://localhost:5173", "http://localhost:5174"})
public class DocumentoController {

    private final DocumentoService service;

    public DocumentoController(DocumentoService service) { this.service = service; }

    @GetMapping
    public List<Map<String, Object>> listar(@RequestParam(required = false) String tipo, Authentication a) {
        return service.listar(tipo, a);
    }

    @GetMapping("/grupo/{idGrupo}/pdf")
    public ResponseEntity<byte[]> pdfGrupo(@PathVariable int idGrupo, Authentication a) {
        byte[] bytes = service.pdfGrupo(idGrupo, a);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"factura-grupo-" + idGrupo + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @GetMapping("/{idSolicitud}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable int idSolicitud, @RequestParam(required = false) String tipo, Authentication a) {
        byte[] bytes = service.pdf(idSolicitud, tipo, a);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"documento-" + idSolicitud + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }
}
