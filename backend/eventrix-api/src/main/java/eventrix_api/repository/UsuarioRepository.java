package eventrix_api.repository;

import eventrix_api.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {

    Optional<Usuario> findByCorreo(String correo);

    Optional<Usuario> findByGoogleSub(String googleSub);

    Optional<Usuario> findByResetTokenHash(String resetTokenHash);

    Optional<Usuario> findByCorreoIgnoreCase(String correo);

    boolean existsByCorreoIgnoreCase(String correo);

    boolean existsByRol_Id(Integer idRol);

    java.util.List<Usuario> findAllByRol_NombreIgnoreCase(String nombreRol);
}
