package eventrix_api.service;

import eventrix_api.dto.NotificacionDTO;
import eventrix_api.model.Notificacion;
import eventrix_api.model.Usuario;
import eventrix_api.repository.NotificacionRepository;
import eventrix_api.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class NotificacionService {

    private final NotificacionRepository notificacionRepository;
    private final UsuarioRepository usuarioRepository;

    public NotificacionService(
            NotificacionRepository notificacionRepository,
            UsuarioRepository usuarioRepository) {

        this.notificacionRepository = notificacionRepository;
        this.usuarioRepository = usuarioRepository;
    }

    private Usuario usuarioActual(Authentication auth) {

        if (auth == null || !auth.isAuthenticated()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Debes iniciar sesión");
        }

        Usuario usuario = usuarioRepository.findByCorreo(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Usuario no encontrado"));

        if (!Boolean.TRUE.equals(usuario.getEstado())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Tu cuenta no está activa");
        }

        return usuario;
    }

    private NotificacionDTO convertir(Notificacion n) {
        return new NotificacionDTO(
                n.getIdNotificacion(),
                n.getTitulo(),
                n.getMensaje(),
                n.getTipo(),
                n.getReferenciaId(),
                n.getReferenciaTipo(),
                n.getLeida(),
                n.getFechaCreacion()
        );
    }

    @Transactional
    public void crear(
            Integer idUsuario,
            String titulo,
            String mensaje,
            String tipo,
            Integer referenciaId,
            String referenciaTipo) {

        if (idUsuario == null) {
            return;
        }

        Usuario usuario = usuarioRepository.findById(idUsuario)
                .orElse(null);

        if (usuario == null) {
            return;
        }

        Notificacion n = new Notificacion();
        n.setUsuario(usuario);
        n.setTitulo(titulo);
        n.setMensaje(mensaje);
        n.setTipo(tipo);
        n.setReferenciaId(referenciaId);
        n.setReferenciaTipo(referenciaTipo);
        n.setLeida(false);

        notificacionRepository.save(n);
    }

    @Transactional(readOnly = true)
    public List<NotificacionDTO> listar(Authentication auth) {

        Usuario usuario = usuarioActual(auth);

        return notificacionRepository
                .findTop50ByUsuario_IdOrderByFechaCreacionDesc(
                        usuario.getId())
                .stream()
                .map(this::convertir)
                .toList();
    }

    @Transactional(readOnly = true)
    public long contarNoLeidas(Authentication auth) {

        Usuario usuario = usuarioActual(auth);

        return notificacionRepository
                .countByUsuario_IdAndLeidaFalse(usuario.getId());
    }

    @Transactional
    public NotificacionDTO marcarLeida(
            Integer id,
            Authentication auth) {

        Usuario usuario = usuarioActual(auth);

        Notificacion n = notificacionRepository
                .findByIdNotificacionAndUsuario_Id(
                        id, usuario.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Notificación no encontrada"));

        n.setLeida(true);

        return convertir(notificacionRepository.save(n));
    }

    @Transactional
    public int marcarTodasLeidas(Authentication auth) {

        Usuario usuario = usuarioActual(auth);

        return notificacionRepository
                .marcarTodasComoLeidas(usuario.getId());
    }
}
