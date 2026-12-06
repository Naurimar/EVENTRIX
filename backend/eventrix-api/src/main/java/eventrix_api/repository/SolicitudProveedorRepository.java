package eventrix_api.repository;

import eventrix_api.model.SolicitudProveedor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface SolicitudProveedorRepository
        extends JpaRepository<SolicitudProveedor, Integer> {

    Optional<SolicitudProveedor> findByTokenCargaHash(String tokenCargaHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SolicitudProveedor s WHERE s.tokenCargaHash = :tokenHash")
    Optional<SolicitudProveedor> buscarTokenCargaConBloqueo(
            @Param("tokenHash") String tokenHash
    );

    Optional<SolicitudProveedor> findByTokenActivacionHash(String tokenActivacionHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SolicitudProveedor s WHERE s.tokenActivacionHash = :tokenHash")
    Optional<SolicitudProveedor> buscarTokenActivacionConBloqueo(
            @Param("tokenHash") String tokenHash
    );

    List<SolicitudProveedor> findByEstadoSolicitud(
            SolicitudProveedor.EstadoSolicitud estadoSolicitud
    );

    boolean existsByCorreoIgnoreCaseAndEstadoSolicitudIn(
            String correo,
            List<SolicitudProveedor.EstadoSolicitud> estados
    );
}
