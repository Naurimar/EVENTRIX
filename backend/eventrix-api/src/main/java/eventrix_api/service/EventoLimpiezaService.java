package eventrix_api.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Elimina un evento junto con lo que depende solo de él: mesas, invitados y solicitudes ya canceladas o rechazadas.
 * Si el evento tiene solicitudes vigentes, pagos o reservas, no se elimina y se explica el motivo.
 */
@Service
public class EventoLimpiezaService {

    private final JdbcTemplate jdbc;

    public EventoLimpiezaService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public void eliminarDependencias(int idEvento) {
        Integer vigentes = jdbc.queryForObject(
                "SELECT COUNT(*) FROM solicitud_servicio WHERE id_evento = ? AND estado NOT IN ('CANCELADA','RECHAZADA')",
                Integer.class, idEvento);
        if (vigentes != null && vigentes > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Este evento tiene solicitudes de servicio vigentes. Cancélalas antes de eliminarlo.");
        }
        try {
            List<Integer> invitados = jdbc.queryForList("SELECT id_invitado FROM evento_invitado WHERE id_evento = ?", Integer.class, idEvento);
            jdbc.update("DELETE FROM evento_invitado WHERE id_evento = ?", idEvento);
            for (Integer id : invitados) {
                jdbc.update("DELETE FROM invitado WHERE id_invitado = ? AND NOT EXISTS (SELECT 1 FROM evento_invitado WHERE id_invitado = ?)", id, id);
            }
            jdbc.update("DELETE FROM mesa WHERE id_evento = ?", idEvento);
            List<Integer> canceladas = jdbc.queryForList("SELECT id_solicitud FROM solicitud_servicio WHERE id_evento = ?", Integer.class, idEvento);
            for (Integer s : canceladas) {
                jdbc.update("DELETE FROM mensaje_reserva WHERE id_solicitud = ?", s);
                jdbc.update("DELETE FROM visita_reserva WHERE id_solicitud = ?", s);
                jdbc.update("DELETE FROM solicitud_servicio WHERE id_solicitud = ?", s);
            }
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Este evento tiene pagos, reservas u otra información asociada y no se puede eliminar.");
        }
    }
}
