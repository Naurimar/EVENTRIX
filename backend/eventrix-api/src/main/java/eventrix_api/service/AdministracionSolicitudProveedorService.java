package eventrix_api.service;

import eventrix_api.model.*;
import eventrix_api.repository.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class AdministracionSolicitudProveedorService {

    private final SolicitudProveedorRepository solicitudRepository;
    private final DocumentoSolicitudProveedorRepository documentoRepository;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PerfilProveedorRepository perfilRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailNotificacionService correoService;
    private final CargaDocumentoSolicitudService cargaService;
    private final Path directorioSolicitudes;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public AdministracionSolicitudProveedorService(
            SolicitudProveedorRepository solicitudRepository,
            DocumentoSolicitudProveedorRepository documentoRepository,
            UsuarioRepository usuarioRepository,
            RolRepository rolRepository,
            PerfilProveedorRepository perfilRepository,
            PasswordEncoder passwordEncoder,
            EmailNotificacionService correoService,
            CargaDocumentoSolicitudService cargaService,
            org.springframework.jdbc.core.JdbcTemplate jdbcTemplate,
            @Value("${eventrix.documentos.directorio:C:/eventrix-documentos}")
            String directorioDocumentos) {
        this.solicitudRepository = solicitudRepository;
        this.documentoRepository = documentoRepository;
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.perfilRepository = perfilRepository;
        this.passwordEncoder = passwordEncoder;
        this.correoService = correoService;
        this.cargaService = cargaService;
        this.jdbcTemplate = jdbcTemplate;
        this.directorioSolicitudes = Path.of(directorioDocumentos)
                .toAbsolutePath()
                .normalize()
                .resolve("solicitudes")
                .normalize();
    }

    private Usuario administrador(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        Usuario usuario = usuarioRepository.findByCorreo(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Administrador no encontrado"));

        if (!"ADMINISTRADOR".equalsIgnoreCase(usuario.getRol().getNombre())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "No tienes permisos administrativos");
        }
        return usuario;
    }

    private SolicitudProveedor buscar(Integer id) {
        return solicitudRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Solicitud no encontrada"));
    }

    private Map<String, Object> datosSolicitud(SolicitudProveedor s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("idSolicitud", s.getId());
        m.put("correo", s.getCorreo());
        m.put("tipoPersona", s.getTipoPersona());
        m.put("nombreCompleto", s.getNombreCompleto());
        m.put("tipoDocumentoTitular", s.getTipoDocumentoTitular());
        m.put("numeroDocumentoTitular", s.getNumeroDocumentoTitular());
        m.put("nit", s.getNit());
        m.put("digitoVerificacion", s.getDigitoVerificacion());
        m.put("razonSocial", s.getRazonSocial());
        m.put("nombreRepresentante", s.getNombreRepresentante());
        m.put("tipoDocumentoRepresentante", s.getTipoDocumentoRepresentante());
        m.put("numeroDocumentoRepresentante", s.getNumeroDocumentoRepresentante());
        m.put("telefonoContacto", s.getTelefonoContacto());
        m.put("idCiudad", s.getIdCiudad());
        m.put("categoriasSolicitadas", s.getCategoriasSolicitadas());
        m.put("estado", s.getEstadoSolicitud());
        m.put("estadoAnalisisIA", s.getEstadoAnalisisIA());
        m.put("observacionesAdmin", s.getObservacionesAdmin());
        m.put("motivoRechazo", s.getMotivoRechazo());
        m.put("fechaCreacion", s.getFechaCreacion());
        m.put("fechaDecision", s.getFechaDecision());
        return m;
    }

    private Map<String, Object> datosConFaltantes(SolicitudProveedor s) {
        Map<String, Object> m = datosSolicitud(s);
        List<Map<String, String>> faltantes = new ArrayList<>();
        for (DocumentoSolicitudProveedor.TipoDocumento tipo : cargaService.faltantesDe(s)) {
            faltantes.add(Map.of(
                    "tipo", tipo.name(),
                    "etiqueta", CargaDocumentoSolicitudService.etiqueta(tipo)));
        }
        m.put("documentosFaltantes", faltantes);
        boolean enlaceVigente = !faltantes.isEmpty()
                && s.getTokenCargaExpira() != null
                && s.getTokenCargaExpira().isAfter(LocalDateTime.now());
        m.put("enlaceDocumentosVigenteHasta",
                enlaceVigente ? s.getTokenCargaExpira() : null);
        return m;
    }

    private Map<String, Object> datosDocumento(DocumentoSolicitudProveedor d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("idDocumento", d.getId());
        m.put("tipoDocumento", d.getTipoDocumento());
        m.put("nombreArchivo", d.getNombreArchivo());
        m.put("tipoMime", d.getTipoMime());
        m.put("tamanoBytes", d.getTamanoBytes());
        m.put("estado", d.getEstadoDocumento());
        m.put("fechaCarga", d.getFechaCarga());
        m.put("urlArchivo", "/api/solicitudes-proveedor/admin/documentos/"
                + d.getId() + "/archivo");
        return m;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listar(Authentication auth) {
        administrador(auth);

        return solicitudRepository.findAll().stream()
                .filter(s -> s.getEstadoSolicitud()
                        == SolicitudProveedor.EstadoSolicitud.PENDIENTE_REVISION_ADMIN
                        || s.getEstadoSolicitud()
                        == SolicitudProveedor.EstadoSolicitud.RECIBIDA)
                .sorted(Comparator.comparing(
                        SolicitudProveedor::getId).reversed())
                .map(this::datosConFaltantes)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detalle(Integer id, Authentication auth) {
        administrador(auth);

        SolicitudProveedor s = buscar(id);
        Map<String, Object> resultado = datosConFaltantes(s);

        resultado.put("documentos", documentoRepository
                .findBySolicitud_Id(id).stream()
                .map(this::datosDocumento)
                .toList());

        return resultado;
    }

    @Transactional(readOnly = true)
    public String tipoMimeArchivo(Integer idDocumento, Authentication auth) {
        administrador(auth);

        DocumentoSolicitudProveedor documento = documentoRepository
                .findById(idDocumento)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Documento no encontrado"));

        String mime = documento.getTipoMime();

        if ("application/pdf".equalsIgnoreCase(mime)) {
            return "application/pdf";
        }
        if ("image/jpeg".equalsIgnoreCase(mime)) {
            return "image/jpeg";
        }
        if ("image/png".equalsIgnoreCase(mime)) {
            return "image/png";
        }

        return "application/octet-stream";
    }
    private String detectarMimeReal(byte[] contenido) {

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

        return null;
    }
    @Transactional(readOnly = true)
    public byte[] archivo(Integer idDocumento, Authentication auth) {
        administrador(auth);

        DocumentoSolicitudProveedor documento = documentoRepository
                .findById(idDocumento)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Documento no encontrado"));

        try {
            Path raizConfigurada = directorioSolicitudes
                    .toAbsolutePath()
                    .normalize();

            Path rutaDeclarada = Path.of(documento.getRutaAlmacenamiento())
                    .toAbsolutePath()
                    .normalize();

            if (!rutaDeclarada.startsWith(raizConfigurada)) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "El archivo no esta disponible");
            }

            Path raizReal = raizConfigurada.toRealPath();
            Path rutaReal = rutaDeclarada.toRealPath();

            if (!rutaReal.startsWith(raizReal)
                    || !Files.isRegularFile(rutaReal, LinkOption.NOFOLLOW_LINKS)) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "El archivo no esta disponible");
            }

            byte[] contenido = Files.readAllBytes(rutaReal);

            String hashAlmacenado = documento.getHashSha256();

            String hashCalculado = HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(contenido)
            );

            if (hashAlmacenado == null
                    || !MessageDigest.isEqual(
                            hashAlmacenado.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                            hashCalculado.getBytes(java.nio.charset.StandardCharsets.US_ASCII))) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "El documento no superó la verificación de integridad"
                );
            }

            String mimeReal = detectarMimeReal(contenido);

            if (mimeReal == null
                    || !mimeReal.equalsIgnoreCase(documento.getTipoMime())) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "El tipo de documento no coincide con su contenido"
                );
            }

            return contenido;

        } catch (ResponseStatusException e) {
            throw e;
        } catch (NoSuchFileException e) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "El archivo no esta disponible");
        } catch (Exception e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "No fue posible leer el documento");
        }
    }
    @Transactional
    public Map<String, Object> aprobar(Integer id, Authentication auth) {
        Usuario admin = administrador(auth);
        SolicitudProveedor s = buscar(id);

        if (s.getEstadoSolicitud()
                != SolicitudProveedor.EstadoSolicitud.PENDIENTE_REVISION_ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La solicitud no está pendiente de revisión administrativa");
        }

        if (usuarioRepository.existsByCorreoIgnoreCase(s.getCorreo())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ya existe una cuenta registrada con el correo de esta solicitud");
        }

        List<DocumentoSolicitudProveedor> documentos =
                documentoRepository.findBySolicitud_Id(id);

        int requeridos = s.getTipoPersona()
                == SolicitudProveedor.TipoPersona.NATURAL ? 2 : 3;

        if (documentos.size() != requeridos) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La solicitud no tiene todos los documentos requeridos");
        }

        Rol rolProveedor = rolRepository.findByNombreIgnoreCase("PROVEEDOR")
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "No existe el rol PROVEEDOR"));

        String nombre = s.getTipoPersona()
                == SolicitudProveedor.TipoPersona.NATURAL
                ? s.getNombreCompleto()
                : s.getRazonSocial();

        if (nombre == null || nombre.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "La solicitud no tiene un nombre válido");
        }

        Usuario nuevo = new Usuario();
        nuevo.setNombre(nombre.trim().length() > 100
                ? nombre.trim().substring(0, 100) : nombre.trim());
        nuevo.setCorreo(s.getCorreo().trim().toLowerCase(Locale.ROOT));
        nuevo.setClave(passwordEncoder.encode(
                UUID.randomUUID().toString() + UUID.randomUUID()));
        nuevo.setEstado(false);
        nuevo.setRol(rolProveedor);
        nuevo.setBienvenidaCompletada(false);
        nuevo.setIdCiudad(s.getIdCiudad());
        nuevo = usuarioRepository.save(nuevo);

        PerfilProveedor perfil = new PerfilProveedor();
        perfil.setUsuario(nuevo);
        perfil.setTipoPersona(
                PerfilProveedor.TipoPersona.valueOf(s.getTipoPersona().name()));
        perfil.setNombreCompleto(s.getNombreCompleto());
        perfil.setTipoDocumentoTitular(s.getTipoDocumentoTitular());
        perfil.setNumeroDocumentoTitular(s.getNumeroDocumentoTitular());
        perfil.setNit(s.getNit());
        perfil.setDigitoVerificacion(s.getDigitoVerificacion());
        perfil.setRazonSocial(s.getRazonSocial());
        perfil.setNombreRepresentante(s.getNombreRepresentante());
        perfil.setTipoDocumentoRepresentante(s.getTipoDocumentoRepresentante());
        perfil.setNumeroDocumentoRepresentante(s.getNumeroDocumentoRepresentante());
        perfil.setTelefonoContacto(s.getTelefonoContacto());
        perfil.setIdCiudad(s.getIdCiudad());
        if (s.getCategoriasSolicitadas() != null && !s.getCategoriasSolicitadas().isBlank()) {
            for (String c : s.getCategoriasSolicitadas().split(",")) {
                jdbcTemplate.update(
                        "INSERT IGNORE INTO proveedor_categoria (id_usuario, id_tipo) "
                        + "SELECT ?, id_tipo FROM tipo_servicio WHERE id_tipo = ?",
                        nuevo.getId(), Integer.parseInt(c.trim()));
            }
        }
        perfil.setEstadoVerificacion(
                PerfilProveedor.EstadoVerificacion.APROBADO);
        perfilRepository.save(perfil);

        String token = generarToken();
        s.setTokenActivacionHash(sha256(token));
        s.setTokenActivacionExpira(LocalDateTime.now().plusHours(48));
        s.setUsuarioCreado(nuevo);
        s.setAdministradorDecision(admin);
        s.setEstadoSolicitud(SolicitudProveedor.EstadoSolicitud.APROBADA);
        s.setObservacionesAdmin("Solicitud aprobada. Pendiente de activación de cuenta.");

        documentos.forEach(d -> d.setEstadoDocumento(
                DocumentoSolicitudProveedor.EstadoDocumento.APROBADO));

        solicitudRepository.save(s);
        documentoRepository.saveAll(documentos);

        String correoDestino = nuevo.getCorreo();
        String nombreDestino = s.getNombreCompleto();

        notificarDespuesDeGuardar(() ->
                correoService.enviarAprobacion(correoDestino, nombreDestino, token));

        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("mensaje", "Solicitud aprobada. La cuenta está pendiente de activación.");
        respuesta.put("idSolicitud", id);
        respuesta.put("correo", nuevo.getCorreo());
        respuesta.put("tokenActivacion", token);
        respuesta.put("expiraEn", s.getTokenActivacionExpira());
        respuesta.put("rutaActivacion", "/activar-proveedor");
        return respuesta;
    }

    @Transactional
    public Map<String, Object> rechazar(
            Integer id, String motivo, Authentication auth) {
        Usuario admin = administrador(auth);
        SolicitudProveedor s = buscar(id);

        if (s.getEstadoSolicitud()
                != SolicitudProveedor.EstadoSolicitud.PENDIENTE_REVISION_ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La solicitud no está pendiente de revisión administrativa");
        }

        if (motivo == null || motivo.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Debes indicar el motivo del rechazo");
        }

        final String motivoFinal = motivo.trim();
        if (motivoFinal.length() > 5000) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El motivo no puede superar 5000 caracteres");
        }

        s.setEstadoSolicitud(SolicitudProveedor.EstadoSolicitud.RECHAZADA);
        s.setMotivoRechazo(motivoFinal);
        s.setAdministradorDecision(admin);
        s.setTokenActivacionHash(null);
        s.setTokenActivacionExpira(null);

        List<DocumentoSolicitudProveedor> documentos =
                documentoRepository.findBySolicitud_Id(id);
        documentos.forEach(d -> {
            d.setEstadoDocumento(
                    DocumentoSolicitudProveedor.EstadoDocumento.RECHAZADO);
            d.setObservaciones(motivoFinal);
        });

        solicitudRepository.save(s);
        documentoRepository.saveAll(documentos);

        String correoDestino = s.getCorreo();
        String nombreDestino = s.getNombreCompleto();

        notificarDespuesDeGuardar(() ->
                correoService.enviarRechazo(correoDestino, nombreDestino, motivoFinal));

        return Map.of(
                "mensaje", "La solicitud fue rechazada.",
                "idSolicitud", id,
                "estado", "RECHAZADA",
                "motivo", motivoFinal
        );
    }

    /** Avisa al proveedor, por correo, de los documentos que le faltan y le da un enlace para subirlos. */
    @Transactional
    public Map<String, Object> solicitarDocumentos(Integer id, Authentication auth) {
        administrador(auth);
        SolicitudProveedor s = buscar(id);

        if (s.getEstadoSolicitud() != SolicitudProveedor.EstadoSolicitud.RECIBIDA
                && s.getEstadoSolicitud()
                != SolicitudProveedor.EstadoSolicitud.PENDIENTE_REVISION_ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Solo se pueden pedir documentos en solicitudes pendientes");
        }

        Set<DocumentoSolicitudProveedor.TipoDocumento> faltantes =
                cargaService.faltantesDe(s);

        if (faltantes.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A esta solicitud no le faltan documentos");
        }

        final String token = generarToken();
        s.setTokenCargaHash(sha256(token));
        s.setTokenCargaExpira(LocalDateTime.now().plusDays(7));
        solicitudRepository.save(s);

        final String correoDestino = s.getCorreo();
        final String nombreDestino = s.getTipoPersona()
                == SolicitudProveedor.TipoPersona.NATURAL
                ? s.getNombreCompleto()
                : s.getRazonSocial();
        final List<String> etiquetas = faltantes.stream()
                .map(CargaDocumentoSolicitudService::etiqueta)
                .toList();

        notificarDespuesDeGuardar(() ->
                correoService.enviarDocumentosFaltantes(
                        correoDestino, nombreDestino, token, etiquetas));

        return Map.of(
                "mensaje", "Le enviamos un correo al proveedor con el enlace para subir los documentos que faltan.",
                "idSolicitud", id,
                "faltantes", etiquetas
        );
    }

    @Transactional
    public Map<String, Object> activar(String token, String clave) {
        if (token == null || token.isBlank()
                || clave == null || clave.length() < 8
                || clave.length() > 72) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El enlace o la contraseña no son válidos. La contraseña debe tener entre 8 y 72 caracteres.");
        }
        Validaciones.clave(clave);

        SolicitudProveedor s = solicitudRepository
                .buscarTokenActivacionConBloqueo(sha256(token))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "El enlace de activación no es válido o ya fue utilizado"));

        if (s.getEstadoSolicitud()
                != SolicitudProveedor.EstadoSolicitud.APROBADA
                || s.getTokenActivacionExpira() == null
                || !s.getTokenActivacionExpira().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El enlace de activación venció o ya no está disponible");
        }

        Usuario usuario = s.getUsuarioCreado();
        if (usuario == null || Boolean.TRUE.equals(usuario.getEstado())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "La cuenta ya fue activada o no existe");
        }

        usuario.setClave(passwordEncoder.encode(clave));
        usuario.setEstado(true);
        usuarioRepository.save(usuario);

        s.setTokenActivacionHash(null);
        s.setTokenActivacionExpira(null);
        s.setObservacionesAdmin("Cuenta de proveedor activada por el titular.");
        solicitudRepository.save(s);

        return Map.of(
                "mensaje", "Tu cuenta de proveedor fue activada correctamente. Ya puedes iniciar sesión.",
                "correo", usuario.getCorreo()
        );
    }

    private String generarToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String valor) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(valor.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("No fue posible generar el token");
        }
    }

    private void notificarDespuesDeGuardar(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            try {
                                accion.run();
                            } catch (Exception e) {
                                System.err.println(
                                        "Error en notificación de EVENTRIX: "
                                                + e.getMessage());
                            }
                        }
                    }
            );
        } else {
            try {
                accion.run();
            } catch (Exception e) {
                System.err.println(
                        "Error en notificación de EVENTRIX: " + e.getMessage());
            }
        }
    }
}