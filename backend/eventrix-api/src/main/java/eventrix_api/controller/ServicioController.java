package eventrix_api.controller;

import eventrix_api.service.ImagenServicioService;
import eventrix_api.service.ServicioProveedorService;

import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.concurrent.TimeUnit;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/servicios")
public class ServicioController {

    private final ServicioProveedorService servicio;
    private final ImagenServicioService imagenes;

    public ServicioController(ServicioProveedorService servicio, ImagenServicioService imagenes) {
        this.servicio = servicio;
        this.imagenes = imagenes;
    }

    private ResponseEntity<Map<String, String>> ok(String mensaje) {
        return ResponseEntity.ok(Map.of("mensaje", mensaje));
    }

    @PostMapping(value = "/imagen", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> subirImagen(@RequestParam("archivo") MultipartFile archivo, Authentication auth) {
        return Map.of("url", imagenes.guardar(archivo, auth));
    }

    @PostMapping(value = "/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> subirMedia(@RequestParam("archivo") MultipartFile archivo, Authentication auth) {
        return imagenes.guardarMedia(archivo, auth);
    }

    /** Pública: las etiquetas <img> no envían la sesión. El nombre es un código aleatorio. */
    @GetMapping("/imagen/{nombre}")
    public ResponseEntity<Resource> verImagen(@PathVariable String nombre) {
        Resource recurso = imagenes.cargar(nombre);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(ImagenServicioService.tipo(nombre)))
                .cacheControl(CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic())
                .header("X-Content-Type-Options", "nosniff")
                .body(recurso);
    }

    @GetMapping("/categorias")
    public List<Map<String, Object>> categorias() { return servicio.categorias(); }

    @GetMapping("/mis-categorias")
    public List<Integer> misCategorias(Authentication auth) { return servicio.misCategorias(auth); }

    @PutMapping("/mis-categorias")
    public ResponseEntity<Map<String, String>> guardarCategorias(@RequestBody Map<String, Object> d, Authentication auth) {
        servicio.guardarMisCategorias((List<?>) d.get("categorias"), auth);
        return ok("Categorías guardadas");
    }

    @GetMapping("/mios")
    public List<Map<String, Object>> mios(Authentication auth) { return servicio.listarMios(auth); }

    @PostMapping
    public ResponseEntity<Map<String, String>> crear(@RequestBody Map<String, Object> d, Authentication auth) {
        servicio.crear(d, auth);
        return ok("Servicio creado");
    }

    @PutMapping("/{id}")
    public ResponseEntity<Map<String, String>> actualizar(@PathVariable Integer id, @RequestBody Map<String, Object> d, Authentication auth) {
        servicio.actualizar(id, d, auth);
        return ok("Servicio actualizado");
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> desactivar(@PathVariable Integer id, Authentication auth) {
        servicio.desactivar(id, auth);
        return ok("Servicio desactivado");
    }

    @DeleteMapping("/{id}/definitivo")
    public ResponseEntity<Map<String, String>> eliminar(@PathVariable Integer id, Authentication auth) {
        servicio.eliminar(id, auth);
        return ok("Servicio eliminado");
    }

    @GetMapping("/{id}/disponibilidad")
    public Map<String, Object> disponibilidad(@PathVariable Integer id) { return servicio.disponibilidad(id); }

    @GetMapping("/catalogo")
    public List<Map<String, Object>> catalogo(
            @RequestParam(required = false) Integer idTipo,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String orden,
            @RequestParam(required = false) Integer idCiudad,
            @RequestParam(required = false) Integer idDepartamento) {
        return servicio.catalogo(idTipo, q, orden, idCiudad, idDepartamento);
    }

    @GetMapping("/plantillas")
    public List<Map<String, Object>> plantillas(@RequestParam(defaultValue = "true") boolean soloActivas) {
        return servicio.plantillas(soloActivas);
    }

    @PostMapping("/plantillas")
    public ResponseEntity<Map<String, String>> crearPlantilla(@RequestBody Map<String, Object> d, Authentication auth) {
        servicio.crearPlantilla(d, auth);
        return ok("Paquete creado");
    }

    @PutMapping("/plantillas/{id}")
    public ResponseEntity<Map<String, String>> actualizarPlantilla(@PathVariable Integer id, @RequestBody Map<String, Object> d, Authentication auth) {
        servicio.actualizarPlantilla(id, d, auth);
        return ok("Paquete actualizado");
    }

    @DeleteMapping("/plantillas/{id}")
    public ResponseEntity<Map<String, String>> eliminarPlantilla(@PathVariable Integer id, Authentication auth) {
        servicio.eliminarPlantilla(id, auth);
        return ok("Paquete eliminado");
    }
}
