package eventrix_api.dto;

import java.time.LocalDateTime;

public record NotificacionDTO(
        Integer idNotificacion,
        String titulo,
        String mensaje,
        String tipo,
        Integer referenciaId,
        String referenciaTipo,
        Boolean leida,
        LocalDateTime fechaCreacion
) {}
