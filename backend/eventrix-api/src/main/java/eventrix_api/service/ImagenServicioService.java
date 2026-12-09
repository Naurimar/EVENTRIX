package eventrix_api.service;

import eventrix_api.model.Usuario;
import com.cloudinary.Cloudinary;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Guarda las fotos de los servicios en el disco del servidor. */
@Service
public class ImagenServicioService {

    public static final String RUTA_PUBLICA = "/api/servicios/imagen/";
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final long MAX_BYTES_VIDEO = 40L * 1024 * 1024;
    private static final Pattern NOMBRE_VALIDO = Pattern.compile("^[a-f0-9\\-]{36}\\.(jpg|png|webp|mp4|webm)$");

    private final Path directorio;
    private final ServicioProveedorService base;

    public ImagenServicioService(
            ServicioProveedorService base,
            @Value("${eventrix.imagenes.directorio:C:/eventrix-imagenes}") String directorio) {
        this.base = base;
        this.directorio = Paths.get(directorio).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.directorio);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo crear la carpeta de imágenes: " + this.directorio, e);
        }
    }

    /** Valida el archivo por su contenido real (no solo por la extensión) y lo guarda. */
    public String guardar(MultipartFile archivo, Authentication auth) {
        Usuario u = base.usuario(auth);
        String rol = base.rol(u);
        if (!"PROVEEDOR".equals(rol) && !"ADMINISTRADOR".equals(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo los proveedores suben imágenes");
        }
        if (archivo == null || archivo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona una imagen");
        }
        if (archivo.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La imagen no puede pesar más de 5 MB");
        }

        String extension;
        try (InputStream in = archivo.getInputStream()) {
            byte[] c = in.readNBytes(12);
            if (c.length >= 3 && (c[0] & 0xFF) == 0xFF && (c[1] & 0xFF) == 0xD8 && (c[2] & 0xFF) == 0xFF) {
                extension = "jpg";
            } else if (c.length >= 4 && (c[0] & 0xFF) == 0x89 && c[1] == 'P' && c[2] == 'N' && c[3] == 'G') {
                extension = "png";
            } else if (c.length >= 12 && c[0] == 'R' && c[1] == 'I' && c[2] == 'F' && c[3] == 'F'
                    && c[8] == 'W' && c[9] == 'E' && c[10] == 'B' && c[11] == 'P') {
                extension = "webp";
            } else {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solo se aceptan imágenes JPG, PNG o WEBP");
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pudo leer la imagen");
        }

        String cloudUrl = System.getenv("CLOUDINARY_URL");
        if (cloudUrl != null && !cloudUrl.isBlank()) {
            return subirCloudinary(archivo, extension);
        }

        String nombre = UUID.randomUUID() + "." + extension;
        Path destino = directorio.resolve(nombre).normalize();
        if (!destino.startsWith(directorio)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nombre de archivo no válido");
        }
        try (InputStream in = archivo.getInputStream()) {
            Files.copy(in, destino, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo guardar la imagen");
        }
        return RUTA_PUBLICA + nombre;
    }

    /** Foto (JPG, PNG, WEBP hasta 5 MB) o video (MP4, WEBM hasta 40 MB) del material de un servicio. */
    public Map<String, String> guardarMedia(MultipartFile archivo, Authentication auth) {
        Usuario u = base.usuario(auth);
        String rol = base.rol(u);
        if (!"PROVEEDOR".equals(rol) && !"ADMINISTRADOR".equals(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo los proveedores suben archivos");
        }
        if (archivo == null || archivo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona un archivo");
        }
        String extension;
        try (InputStream in = archivo.getInputStream()) {
            byte[] c = in.readNBytes(12);
            if (c.length >= 3 && (c[0] & 0xFF) == 0xFF && (c[1] & 0xFF) == 0xD8 && (c[2] & 0xFF) == 0xFF) {
                extension = "jpg";
            } else if (c.length >= 4 && (c[0] & 0xFF) == 0x89 && c[1] == 'P' && c[2] == 'N' && c[3] == 'G') {
                extension = "png";
            } else if (c.length >= 12 && c[0] == 'R' && c[1] == 'I' && c[2] == 'F' && c[3] == 'F'
                    && c[8] == 'W' && c[9] == 'E' && c[10] == 'B' && c[11] == 'P') {
                extension = "webp";
            } else if (c.length >= 8 && c[4] == 'f' && c[5] == 't' && c[6] == 'y' && c[7] == 'p') {
                extension = "mp4";
            } else if (c.length >= 4 && (c[0] & 0xFF) == 0x1A && (c[1] & 0xFF) == 0x45
                    && (c[2] & 0xFF) == 0xDF && (c[3] & 0xFF) == 0xA3) {
                extension = "webm";
            } else {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Solo se aceptan fotos JPG, PNG, WEBP o videos MP4, WEBM");
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pudo leer el archivo");
        }
        boolean esVideo = extension.equals("mp4") || extension.equals("webm");
        if (archivo.getSize() > (esVideo ? MAX_BYTES_VIDEO : MAX_BYTES)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    esVideo ? "El video no puede pesar más de 40 MB" : "La foto no puede pesar más de 5 MB");
        }
        String cloudUrl = System.getenv("CLOUDINARY_URL");
        if (cloudUrl != null && !cloudUrl.isBlank()) {
            return Map.of(
                "url", subirCloudinary(archivo, extension),
                "tipo", esVideo ? "VIDEO" : "FOTO"
            );
        }

        String nombre = UUID.randomUUID() + "." + extension;
        Path destino = directorio.resolve(nombre).normalize();
        if (!destino.startsWith(directorio)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nombre de archivo no válido");
        }
        try (InputStream in = archivo.getInputStream()) {
            Files.copy(in, destino, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo guardar el archivo");
        }
        return Map.of("url", RUTA_PUBLICA + nombre, "tipo", esVideo ? "VIDEO" : "FOTO");
    }



    private String subirCloudinary(
            MultipartFile archivo, String extension) {
        try {
            Cloudinary cloudinary = new Cloudinary(
                System.getenv("CLOUDINARY_URL").trim()
            );

            boolean video = extension.equals("mp4")
                    || extension.equals("webm");

            Map<?, ?> resultado = cloudinary.uploader().upload(
                archivo.getBytes(),
                Map.of(
                    "resource_type", video ? "video" : "image",
                    "public_id", UUID.randomUUID().toString(),
                    "overwrite", false
                )
            );

            Object url = resultado.get("secure_url");

            if (url == null || url.toString().isBlank()) {
                throw new IOException("URL no disponible");
            }

            System.out.println("EVENTRIX CLOUDINARY: Subida exitosa");

            return url.toString();

        } catch (Exception e) {
            String m = String.valueOf(e.getMessage())
                .toLowerCase(java.util.Locale.ROOT);

            String motivo = "Error desconocido";

            if (m.contains("signature")) {
                motivo = "Firma invalida";
            } else if (m.contains("api_key") || m.contains("api key")) {
                motivo = "API Key invalida";
            } else if (m.contains("ssl") || m.contains("handshake")) {
                motivo = "Error SSL";
            } else if (m.contains("timeout")) {
                motivo = "Tiempo de espera agotado";
            } else if (m.contains("401") || m.contains("403")) {
                motivo = "Autenticacion rechazada";
            } else if (m.contains("limit")) {
                motivo = "Limite excedido";
            }

            System.err.println(
                "EVENTRIX CLOUDINARY: "
                + e.getClass().getSimpleName()
                + " - " + motivo
            );

            throw new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "No se pudo subir el archivo a Cloudinary"
            );
        }
    }

    public Resource cargar(String nombre) {
        if (nombre == null || !NOMBRE_VALIDO.matcher(nombre).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Imagen no encontrada");
        }
        Path archivo = directorio.resolve(nombre).normalize();
        if (!archivo.startsWith(directorio) || !Files.isRegularFile(archivo)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Imagen no encontrada");
        }
        return new PathResource(archivo);
    }

    public static String tipo(String nombre) {
        if (nombre.endsWith(".mp4")) return "video/mp4";
        if (nombre.endsWith(".webm")) return "video/webm";
        return nombre.endsWith(".png") ? "image/png" : nombre.endsWith(".webp") ? "image/webp" : "image/jpeg";
    }
}
