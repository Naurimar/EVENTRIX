package eventrix_api.repository;

import eventrix_api.model.Notificacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface NotificacionRepository
        extends JpaRepository<Notificacion, Integer> {

    List<Notificacion> findTop50ByUsuario_IdOrderByFechaCreacionDesc(
            Integer idUsuario);

    long countByUsuario_IdAndLeidaFalse(Integer idUsuario);

    Optional<Notificacion> findByIdNotificacionAndUsuario_Id(
            Integer idNotificacion,
            Integer idUsuario);

    @Modifying
    @Transactional
    @Query("""
        UPDATE Notificacion n
        SET n.leida = true
        WHERE n.usuario.id = :idUsuario
          AND n.leida = false
        """)
    int marcarTodasComoLeidas(@Param("idUsuario") Integer idUsuario);
}
