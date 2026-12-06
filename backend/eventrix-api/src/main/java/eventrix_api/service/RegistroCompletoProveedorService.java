package eventrix_api.service;

import eventrix_api.dto.SolicitudProveedorRequest;
import eventrix_api.dto.SolicitudProveedorResponse;
import eventrix_api.model.Usuario;
import eventrix_api.repository.UsuarioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
public class RegistroCompletoProveedorService {

    private final SolicitudProveedorService solicitudService;
    private final CargaDocumentoSolicitudService cargaDocumentoService;
    private final UsuarioRepository usuarioRepository;
    private final NotificacionService notificacionService;

    public RegistroCompletoProveedorService(
            SolicitudProveedorService solicitudService,
            CargaDocumentoSolicitudService cargaDocumentoService,
            UsuarioRepository usuarioRepository,
            NotificacionService notificacionService) {

        this.solicitudService = solicitudService;
        this.cargaDocumentoService = cargaDocumentoService;
        this.usuarioRepository = usuarioRepository;
        this.notificacionService = notificacionService;
    }

    @Transactional(rollbackFor = Exception.class)
    public ResultadoRegistro registrar(
            SolicitudProveedorRequest request,
            List<String> tipos,
            List<MultipartFile> documentos) {

        SolicitudProveedorResponse solicitud =
                solicitudService.registrar(request);

        int cantidad = cargaDocumentoService.cargarDocumentos(
                solicitud.getTokenCarga(),
                tipos,
                documentos
        );

        List<Usuario> administradores =
                usuarioRepository.findAllByRol_NombreIgnoreCase("ADMINISTRADOR");

        for (Usuario administrador : administradores) {
            notificacionService.crear(
                    administrador.getId(),
                    "Nueva solicitud de proveedor",
                    "Hay una nueva solicitud de proveedor pendiente de revisión. Solicitud #" +
                            solicitud.getIdSolicitud(),
                    "SOLICITUD_PROVEEDOR",
                    solicitud.getIdSolicitud(),
                    "SOLICITUD_PROVEEDOR"
            );
        }

        return new ResultadoRegistro(
                solicitud.getIdSolicitud(),
                cantidad
        );
    }

    public record ResultadoRegistro(
            Integer idSolicitud,
            int cantidadDocumentos) {
    }
}