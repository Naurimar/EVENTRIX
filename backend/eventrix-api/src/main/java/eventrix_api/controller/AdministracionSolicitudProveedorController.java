package eventrix_api.controller;

import eventrix_api.dto.ActivarProveedorRequest;
import eventrix_api.dto.RechazarSolicitudRequest;
import eventrix_api.service.AdministracionSolicitudProveedorService;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/solicitudes-proveedor")
public class AdministracionSolicitudProveedorController {

    private final AdministracionSolicitudProveedorService service;

    public AdministracionSolicitudProveedorController(
            AdministracionSolicitudProveedorService service) {
        this.service = service;
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<Map<String, Object>> listar(Authentication auth) {
        return service.listar(auth);
    }

    @GetMapping("/admin/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public Map<String, Object> detalle(
            @PathVariable Integer id, Authentication auth) {
        return service.detalle(id, auth);
    }

    @GetMapping("/admin/documentos/{idDocumento}/archivo")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<byte[]> archivo(
            @PathVariable Integer idDocumento, Authentication auth) {

        byte[] contenido = service.archivo(idDocumento, auth);
        String mime = service.tipoMimeArchivo(idDocumento, auth);

        String extension = switch (mime) {
            case "application/pdf" -> "pdf";
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            default -> "bin";
        };

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(mime))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline()
                                .filename("documento-" + idDocumento + "." + extension,
                                        StandardCharsets.UTF_8)
                                .build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(contenido);
    }
@PostMapping("/admin/{id}/aprobar")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public Map<String, Object> aprobar(
            @PathVariable Integer id, Authentication auth) {
        return service.aprobar(id, auth);
    }

    @PostMapping("/admin/{id}/rechazar")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public Map<String, Object> rechazar(
            @PathVariable Integer id,
            @RequestBody RechazarSolicitudRequest request,
            Authentication auth) {
        return service.rechazar(id,
                request == null ? null : request.motivo(), auth);
    }

    @PostMapping("/admin/{id}/solicitar-documentos")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public Map<String, Object> solicitarDocumentos(
            @PathVariable Integer id, Authentication auth) {
        return service.solicitarDocumentos(id, auth);
    }

    @PostMapping("/activar")
    public Map<String, Object> activar(
            @RequestBody ActivarProveedorRequest request) {
        return service.activar(
                request == null ? null : request.token(),
                request == null ? null : request.clave());
    }
}