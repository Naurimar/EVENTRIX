package eventrix_api.service;

import eventrix_api.model.DocumentoSolicitudProveedor;
import eventrix_api.model.SolicitudProveedor;
import eventrix_api.repository.DocumentoSolicitudProveedorRepository;
import eventrix_api.repository.SolicitudProveedorRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class CargaDocumentoSolicitudService {

    private static final long TAMANO_MAXIMO = 10L * 1024 * 1024;

    private final SolicitudProveedorRepository solicitudRepository;
    private final DocumentoSolicitudProveedorRepository documentoRepository;
    private final Path directorioDocumentos;

    public CargaDocumentoSolicitudService(
            SolicitudProveedorRepository solicitudRepository,
            DocumentoSolicitudProveedorRepository documentoRepository,
            @Value("${eventrix.documentos.directorio:C:/eventrix-documentos}")
            String directorioDocumentos) {

        this.solicitudRepository = solicitudRepository;
        this.documentoRepository = documentoRepository;
        this.directorioDocumentos = Paths.get(directorioDocumentos)
                .toAbsolutePath()
                .normalize();
    }

    @Transactional
    public int cargarDocumentos(
            String token,
            List<String> tipos,
            List<MultipartFile> archivos) {

        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("El enlace de carga no es válido.");
        }

        if (tipos == null || archivos == null
                || tipos.isEmpty() || tipos.size() != archivos.size()) {
            throw new IllegalArgumentException(
                    "Debes seleccionar todos los documentos requeridos."
            );
        }

        String tokenHash = sha256(
                token.getBytes(java.nio.charset.StandardCharsets.UTF_8)
        );

        SolicitudProveedor solicitud = solicitudRepository
                .buscarTokenCargaConBloqueo(tokenHash)
                .orElseThrow(() -> new IllegalArgumentException(
                        "El enlace de carga no existe o no es válido."
                ));

        LocalDateTime ahora = LocalDateTime.now();

        if (solicitud.getTokenCargaExpira() == null
                || !solicitud.getTokenCargaExpira().isAfter(ahora)) {
            throw new IllegalArgumentException(
                    "El enlace de carga ha vencido. Contacta a EVENTRIX."
            );
        }

        SolicitudProveedor.EstadoSolicitud estado = solicitud.getEstadoSolicitud();

        if (estado != SolicitudProveedor.EstadoSolicitud.RECIBIDA
                && estado != SolicitudProveedor.EstadoSolicitud.PENDIENTE_REVISION_ADMIN) {
            throw new IllegalArgumentException(
                    "Esta solicitud ya no permite cargar documentos."
            );
        }

        // Solo se cargan los documentos que todavía faltan (al registrarse son todos).
        Set<DocumentoSolicitudProveedor.TipoDocumento> requeridos =
                faltantesDe(solicitud);

        if (requeridos.isEmpty()) {
            throw new IllegalArgumentException(
                    "Esta solicitud ya tiene todos sus documentos cargados."
            );
        }

        if (archivos.size() != requeridos.size()) {
            throw new IllegalArgumentException(
                    "Debes cargar todos los documentos que faltan."
            );
        }

        List<DocumentoSolicitudProveedor.TipoDocumento> tiposConvertidos =
                new ArrayList<>();

        Set<DocumentoSolicitudProveedor.TipoDocumento> tiposUnicos =
                new HashSet<>();

        for (String tipo : tipos) {
            try {
                DocumentoSolicitudProveedor.TipoDocumento convertido =
                        DocumentoSolicitudProveedor.TipoDocumento.valueOf(
                                tipo.trim().toUpperCase(Locale.ROOT)
                        );

                if (!requeridos.contains(convertido)
                        || !tiposUnicos.add(convertido)) {
                    throw new IllegalArgumentException(
                            "Hay documentos duplicados o no correspondientes."
                    );
                }

                tiposConvertidos.add(convertido);

            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "Uno de los tipos de documento no es válido."
                );
            }
        }

        if (!tiposUnicos.equals(requeridos)) {
            throw new IllegalArgumentException(
                    "Faltan documentos obligatorios para este tipo de proveedor."
            );
        }

        List<Path> archivosGuardados = new ArrayList<>();

        try {
            Path carpetaSolicitud = directorioDocumentos
                    .resolve("solicitudes")
                    .resolve(String.valueOf(solicitud.getId()))
                    .normalize();

            if (!carpetaSolicitud.startsWith(directorioDocumentos)) {
                throw new IllegalStateException(
                        "No se pudo determinar la ubicación de almacenamiento."
                );
            }

            Files.createDirectories(carpetaSolicitud);

            List<DocumentoSolicitudProveedor> documentos =
                    new ArrayList<>();

            for (int i = 0; i < archivos.size(); i++) {

                MultipartFile archivo = archivos.get(i);

                if (archivo == null || archivo.isEmpty()) {
                    throw new IllegalArgumentException(
                            "Uno de los documentos está vacío."
                    );
                }

                if (archivo.getSize() > TAMANO_MAXIMO) {
                    throw new IllegalArgumentException(
                            "Cada documento debe pesar máximo 10 MB."
                    );
                }

                byte[] contenido = archivo.getBytes();

                String nombreOriginal = obtenerNombreSeguro(
                        archivo.getOriginalFilename()
                );

                String extension = obtenerExtension(nombreOriginal);

                String mime = detectarMime(contenido);

                if (!extension.equals(mime.equals("application/pdf")
                        ? "pdf"
                        : mime.equals("image/jpeg") ? "jpg" : "png")) {
                    throw new IllegalArgumentException(
                            "La extensión del archivo no coincide con su contenido real."
                    );
                }

                String nombreAlmacenado =
                        UUID.randomUUID() + "." + extension;

                Path destino = carpetaSolicitud
                        .resolve(nombreAlmacenado)
                        .normalize();

                if (!destino.startsWith(carpetaSolicitud)) {
                    throw new IllegalStateException(
                            "No se pudo guardar el documento de forma segura."
                    );
                }

                Files.write(
                        destino,
                        contenido,
                        StandardOpenOption.CREATE_NEW,
                        StandardOpenOption.WRITE
                );

                archivosGuardados.add(destino);

                DocumentoSolicitudProveedor documento =
                        new DocumentoSolicitudProveedor();

                documento.setSolicitud(solicitud);
                documento.setTipoDocumento(tiposConvertidos.get(i));
                documento.setNombreArchivo(nombreOriginal);
                documento.setNombreArchivoAlmacenado(nombreAlmacenado);
                documento.setRutaAlmacenamiento(destino.toString());
                documento.setTipoMime(mime);
                documento.setTamanoBytes((long) contenido.length);
                documento.setHashSha256(sha256(contenido));
                documento.setEstadoDocumento(
                        DocumentoSolicitudProveedor.EstadoDocumento.CARGADO
                );

                documentos.add(documento);
            }

            documentoRepository.saveAllAndFlush(documentos);

            solicitud.setEstadoSolicitud(
                    SolicitudProveedor.EstadoSolicitud.PENDIENTE_REVISION_ADMIN
            );

            solicitud.setTokenCargaExpira(ahora);

            solicitudRepository.saveAndFlush(solicitud);

            return documentos.size();

        } catch (IOException e) {
            eliminarArchivos(archivosGuardados);

            throw new IllegalStateException(
                    "No fue posible almacenar los documentos."
            );

        } catch (RuntimeException e) {
            eliminarArchivos(archivosGuardados);
            throw e;
        }
    }

    /** Documentos que exige EVENTRIX según el tipo de proveedor. */
    public static Set<DocumentoSolicitudProveedor.TipoDocumento> requeridosDe(
            SolicitudProveedor solicitud) {

        return solicitud.getTipoPersona() == SolicitudProveedor.TipoPersona.NATURAL
                ? new LinkedHashSet<>(List.of(
                        DocumentoSolicitudProveedor.TipoDocumento.CEDULA_TITULAR,
                        DocumentoSolicitudProveedor.TipoDocumento.RUT))
                : new LinkedHashSet<>(List.of(
                        DocumentoSolicitudProveedor.TipoDocumento.RUT,
                        DocumentoSolicitudProveedor.TipoDocumento.CAMARA_COMERCIO,
                        DocumentoSolicitudProveedor.TipoDocumento.CEDULA_REPRESENTANTE));
    }

    /** Documentos exigidos que el proveedor todavía no ha subido. */
    public Set<DocumentoSolicitudProveedor.TipoDocumento> faltantesDe(
            SolicitudProveedor solicitud) {

        Set<DocumentoSolicitudProveedor.TipoDocumento> faltan =
                requeridosDe(solicitud);

        for (DocumentoSolicitudProveedor d
                : documentoRepository.findBySolicitud_Id(solicitud.getId())) {
            faltan.remove(d.getTipoDocumento());
        }

        return faltan;
    }

    public static String etiqueta(DocumentoSolicitudProveedor.TipoDocumento tipo) {
        return switch (tipo) {
            case CEDULA_TITULAR -> "Cédula del titular";
            case RUT -> "Registro Único Tributario (RUT)";
            case CAMARA_COMERCIO -> "Cámara de Comercio";
            case CEDULA_REPRESENTANTE -> "Cédula del representante legal";
        };
    }

    /** Datos que necesita la página pública para pedir los documentos faltantes. */
    @Transactional
    public Map<String, Object> infoCarga(String token) {

        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("El enlace no es válido.");
        }

        SolicitudProveedor solicitud = solicitudRepository
                .buscarTokenCargaConBloqueo(
                        sha256(token.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .orElseThrow(() -> new IllegalArgumentException(
                        "El enlace no existe o no es válido."));

        if (solicitud.getTokenCargaExpira() == null
                || !solicitud.getTokenCargaExpira().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException(
                    "El enlace ha vencido. Contacta a EVENTRIX para recibir uno nuevo.");
        }

        SolicitudProveedor.EstadoSolicitud estado = solicitud.getEstadoSolicitud();

        if (estado != SolicitudProveedor.EstadoSolicitud.RECIBIDA
                && estado != SolicitudProveedor.EstadoSolicitud.PENDIENTE_REVISION_ADMIN) {
            throw new IllegalArgumentException(
                    "Esta solicitud ya no permite cargar documentos.");
        }

        List<Map<String, String>> faltantes = new ArrayList<>();
        for (DocumentoSolicitudProveedor.TipoDocumento tipo : faltantesDe(solicitud)) {
            faltantes.add(Map.of("tipo", tipo.name(), "etiqueta", etiqueta(tipo)));
        }

        if (faltantes.isEmpty()) {
            throw new IllegalArgumentException(
                    "Esta solicitud ya tiene todos sus documentos cargados.");
        }

        String nombre = solicitud.getTipoPersona() == SolicitudProveedor.TipoPersona.NATURAL
                ? solicitud.getNombreCompleto()
                : solicitud.getRazonSocial();

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("nombre", nombre == null ? "" : nombre);
        info.put("faltantes", faltantes);
        info.put("vence", solicitud.getTokenCargaExpira().toString());
        return info;
    }

    private String obtenerNombreSeguro(String nombre) {

        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException(
                    "Uno de los archivos no tiene nombre válido."
            );
        }

        String limpio = nombre.replace('\\', '/');

        limpio = limpio.substring(limpio.lastIndexOf('/') + 1)
                .replaceAll("[\\p{Cntrl}]", "")
                .trim();

        if (limpio.isBlank() || limpio.length() > 255) {
            throw new IllegalArgumentException(
                    "El nombre de uno de los archivos no es válido."
            );
        }

        return limpio;
    }

    private String obtenerExtension(String nombre) {

        int punto = nombre.lastIndexOf('.');

        if (punto < 0) {
            throw new IllegalArgumentException(
                    "Solo se permiten archivos PDF, JPG y PNG."
            );
        }

        String extension = nombre.substring(punto + 1)
                .toLowerCase(Locale.ROOT);

        if (!Set.of("pdf", "jpg", "jpeg", "png").contains(extension)) {
            throw new IllegalArgumentException(
                    "Solo se permiten archivos PDF, JPG y PNG."
            );
        }

        return extension.equals("jpeg") ? "jpg" : extension;
    }

    private String detectarMime(byte[] contenido) {

        if (contenido.length >= 5
                && contenido[0] == '%'
                && contenido[1] == 'P'
                && contenido[2] == 'D'
                && contenido[3] == 'F'
                && contenido[4] == '-') {
            return "application/pdf";
        }

        if (contenido.length >= 3
                && (contenido[0] & 0xFF) == 0xFF
                && (contenido[1] & 0xFF) == 0xD8
                && (contenido[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }

        byte[] firmaPng = {
                (byte) 0x89, 0x50, 0x4E, 0x47,
                0x0D, 0x0A, 0x1A, 0x0A
        };

        if (contenido.length >= firmaPng.length) {
            boolean coincide = true;

            for (int i = 0; i < firmaPng.length; i++) {
                if (contenido[i] != firmaPng[i]) {
                    coincide = false;
                    break;
                }
            }

            if (coincide) {
                return "image/png";
            }
        }

        throw new IllegalArgumentException(
                "El contenido del archivo no corresponde a un PDF, JPG o PNG válido."
        );
    }

    private String sha256(byte[] contenido) {

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            return HexFormat.of().formatHex(
                    digest.digest(contenido)
            );

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    "No fue posible calcular la huella del archivo."
            );
        }
    }

    private void eliminarArchivos(List<Path> archivos) {

        for (Path archivo : archivos) {
            try {
                Files.deleteIfExists(archivo);
            } catch (IOException ignored) {
                // No ocultar el error original.
            }
        }
    }
}