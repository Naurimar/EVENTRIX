package eventrix_api.repository;

import eventrix_api.model.SolicitudProveedor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


import java.util.List;
import java.util.Optional;

public interface SolicitudProveedorRepository
        extends JpaRepository<SolicitudProveedor, Integer> {

    Optional<SolicitudProveedor> findByTokenCargaHash(String tokenCargaHash);

    @Query(value = "SELECT * FROM solicitud_proveedor WHERE token_carga_hash = :tokenHash FOR UPDATE", nativeQuery = true)
    Optional<SolicitudProveedor> buscarTokenCargaConBloqueo(
            @Param("tokenHash") String tokenHash
    );

    Optional<SolicitudProveedor> findByTokenActivacionHash(String tokenActivacionHash);

    @Query(value = "SELECT * FROM solicitud_proveedor WHERE token_activacion_hash = :tokenHash FOR UPDATE", nativeQuery = true)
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
