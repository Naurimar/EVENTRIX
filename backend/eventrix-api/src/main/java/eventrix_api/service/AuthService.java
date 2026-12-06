
package eventrix_api.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;

import eventrix_api.dto.LoginRequest;
import eventrix_api.dto.RegistroRequest;
import eventrix_api.model.Rol;
import eventrix_api.model.Usuario;
import eventrix_api.repository.RolRepository;
import eventrix_api.repository.UsuarioRepository;
import eventrix_api.security.JwtService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collections;
import java.util.Locale;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final String googleClientId;
    private final NotificacionService notificacionService;
    private final EmailNotificacionService emailService;
    private final eventrix_api.repository.CiudadRepository ciudadRepository;
    private final CuentaEstadoService cuentaEstado;

    public AuthService(
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            UsuarioRepository usuarioRepository,
            RolRepository rolRepository,
            PasswordEncoder passwordEncoder,
            @Value("${google.client-id}") String googleClientId,
            NotificacionService notificacionService,
            EmailNotificacionService emailService,
            eventrix_api.repository.CiudadRepository ciudadRepository,
            CuentaEstadoService cuentaEstado) {

        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
        this.googleClientId = googleClientId;
        this.notificacionService = notificacionService;
        this.emailService = emailService;
        this.ciudadRepository = ciudadRepository;
        this.cuentaEstado = cuentaEstado;
    }

    public String iniciarSesion(LoginRequest solicitud) {

        // Cuenta desactivada por el administrador: se avisa (solo si la contraseña es correcta).
        String correoLogin = solicitud.getCorreo().trim().toLowerCase(Locale.ROOT);
        String aviso = cuentaEstado.mensajeSiDesactivada(correoLogin);
        if (aviso != null) {
            Usuario u = usuarioRepository.findByCorreoIgnoreCase(correoLogin).orElse(null);
            if (u != null && solicitud.getClave() != null
                    && passwordEncoder.matches(solicitud.getClave(), u.getClave())) {
                throw new org.springframework.security.authentication.DisabledException(aviso);
            }
        }

        Authentication autenticacion =
                authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(
                        solicitud.getCorreo().trim().toLowerCase(Locale.ROOT),
                        solicitud.getClave()
                    )
                );

        return jwtService.generarToken(
                (UserDetails) autenticacion.getPrincipal()
        );
    }

    @Transactional
    public String registrarUsuario(RegistroRequest solicitud) {
        try { Validaciones.clave(solicitud.getClave()); }
        catch (org.springframework.web.server.ResponseStatusException e) { throw new IllegalArgumentException(e.getReason()); }

        String correo = solicitud.getCorreo()
                .trim()
                .toLowerCase(Locale.ROOT);

        if (usuarioRepository.existsByCorreoIgnoreCase(correo)) {
            String inactiva = cuentaEstado.mensajeSiDesactivada(correo);
            throw new IllegalArgumentException(
                    inactiva != null ? inactiva : "Este correo electrónico ya está registrado"
            );
        }

        if ("PROVEEDOR".equalsIgnoreCase(solicitud.getTipoCuenta().trim())) {
            throw new IllegalArgumentException(
                    "Para registrarte como proveedor debes completar una solicitud y obtener la aprobación de EVENTRIX."
            );
        }

        Rol rol = obtenerRolPermitido(solicitud.getTipoCuenta());

        if (solicitud.getIdCiudad() == null
                || !ciudadRepository.existsById(solicitud.getIdCiudad())) {
            throw new IllegalArgumentException(
                    "Selecciona el departamento y la ciudad donde te encuentras."
            );
        }

        Usuario usuario = new Usuario();
        usuario.setIdCiudad(solicitud.getIdCiudad());
        usuario.setNombre(solicitud.getNombre().trim());
        usuario.setCorreo(correo);
        usuario.setClave(passwordEncoder.encode(solicitud.getClave()));
        usuario.setEstado(true);
        usuario.setRol(rol);

        usuario = usuarioRepository.save(usuario);
        notificarAdministradoresNuevoCliente(usuario);

        return generarTokenUsuario(usuario);
    }

    @Transactional
    public String iniciarSesionConGoogle(
            String credential,
            String tipoCuenta) {

        GoogleIdToken idToken;

        try {
            GoogleIdTokenVerifier verifier =
                    new GoogleIdTokenVerifier.Builder(
                            new NetHttpTransport(),
                            GsonFactory.getDefaultInstance()
                    )
                    .setAudience(Collections.singletonList(googleClientId))
                    .build();

            idToken = verifier.verify(credential);

        } catch (GeneralSecurityException | IOException | IllegalArgumentException e) {
            throw new BadCredentialsException(
                    "No fue posible verificar la identidad de Google"
            );
        }

        if (idToken == null) {
            throw new BadCredentialsException(
                    "La credencial de Google no es válida"
            );
        }

        GoogleIdToken.Payload payload = idToken.getPayload();

        String issuer = payload.getIssuer();
        String googleSub = payload.getSubject();
        String correo = payload.getEmail();

        if (!"accounts.google.com".equals(issuer)
                && !"https://accounts.google.com".equals(issuer)) {
            throw new BadCredentialsException(
                    "El emisor de la credencial no es válido"
            );
        }

        if (!Boolean.TRUE.equals(payload.getEmailVerified())
                || correo == null || correo.isBlank()
                || googleSub == null || googleSub.isBlank()) {
            throw new BadCredentialsException(
                    "Google no ha verificado el correo de esta cuenta"
            );
        }

        correo = correo.trim().toLowerCase(Locale.ROOT);

        Usuario usuario = usuarioRepository.findByGoogleSub(googleSub)
                .orElse(null);

        if (usuario != null) {

            if (!usuario.getCorreo().equalsIgnoreCase(correo)) {
                throw new BadCredentialsException(
                        "La identidad de Google no coincide con la cuenta registrada"
                );
            }

            if (!Boolean.TRUE.equals(usuario.getEstado())) {
                String inactiva = cuentaEstado.mensajeSiDesactivada(usuario.getCorreo());
                throw new org.springframework.security.authentication.DisabledException(
                        inactiva != null ? inactiva : "La cuenta de EVENTRIX está inactiva"
                );
            }

        } else {

            Usuario existente = usuarioRepository.findByCorreoIgnoreCase(correo).orElse(null);

            if (existente != null) {
                // Google ya verificó que este correo es de quien inicia sesión: se vincula a la cuenta existente.
                if (existente.getRol() != null && "ADMINISTRADOR".equalsIgnoreCase(existente.getRol().getNombre())) {
                    throw new BadCredentialsException(
                            "El administrador inicia sesión solo con su correo y contraseña."
                    );
                }

                if (existente.getGoogleSub() != null && !existente.getGoogleSub().isBlank()) {
                    throw new BadCredentialsException(
                            "La identidad de Google no coincide con la cuenta registrada"
                    );
                }

                if (!Boolean.TRUE.equals(existente.getEstado())) {
                    String inactiva = cuentaEstado.mensajeSiDesactivada(existente.getCorreo());
                    if (inactiva != null) {
                        throw new org.springframework.security.authentication.DisabledException(inactiva);
                    }
                    throw new BadCredentialsException(
                            "Tu cuenta aún no está activa. Usa el enlace de activación que enviamos a tu correo."
                    );
                }

                existente.setGoogleSub(googleSub);
                usuarioRepository.save(existente);
                return generarTokenUsuario(existente);
            }

            if (tipoCuenta == null || tipoCuenta.isBlank()) {
                throw new BadCredentialsException(
                        "Debes seleccionar CLIENTE o PROVEEDOR antes de crear tu cuenta con Google"
                );
            }

            if ("PROVEEDOR".equalsIgnoreCase(tipoCuenta.trim())) {
                throw new BadCredentialsException(
                        "Para registrarte como proveedor debes completar una solicitud y obtener la aprobación de EVENTRIX."
                );
            }

            Rol rol = obtenerRolPermitido(tipoCuenta);

            Object nombreGoogle = payload.get("name");

            String nombre = nombreGoogle instanceof String
                    && !((String) nombreGoogle).isBlank()
                    ? ((String) nombreGoogle).trim()
                    : correo.substring(0, correo.indexOf('@'));

            if (nombre.length() > 100) {
                nombre = nombre.substring(0, 100);
            }

            usuario = new Usuario();
            usuario.setNombre(nombre);
            usuario.setCorreo(correo);
            usuario.setGoogleSub(googleSub);
            usuario.setClave(
                    passwordEncoder.encode(UUID.randomUUID().toString())
            );
            usuario.setEstado(true);
            usuario.setRol(rol);

            usuario = usuarioRepository.save(usuario);
            notificarAdministradoresNuevoCliente(usuario);
        }

        return generarTokenUsuario(usuario);
    }

    // RECUPERACIÓN DE CONTRASEÑA
    // Siempre responde igual, exista o no el correo (no revela qué cuentas existen).
    @Transactional
    public void solicitarRecuperacion(String correoEntrada) {
        if (correoEntrada == null || correoEntrada.isBlank()) {
            return;
        }

        String correo = correoEntrada.trim().toLowerCase(Locale.ROOT);
        Usuario usuario = usuarioRepository.findByCorreoIgnoreCase(correo).orElse(null);

        if (usuario == null || !Boolean.TRUE.equals(usuario.getEstado())) {
            return;
        }

        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        usuario.setResetTokenHash(sha256(token));
        usuario.setResetTokenExpira(LocalDateTime.now().plusHours(1));
        usuarioRepository.save(usuario);

        emailService.enviarRecuperacion(usuario.getCorreo(), usuario.getNombre(), token);
    }

    @Transactional
    public void restablecerClave(String token, String clave) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("El enlace no es válido");
        }

        try { Validaciones.clave(clave); }
        catch (org.springframework.web.server.ResponseStatusException e) { throw new IllegalArgumentException(e.getReason()); }

        Usuario usuario = usuarioRepository.findByResetTokenHash(sha256(token))
                .orElseThrow(() -> new IllegalArgumentException(
                        "El enlace no es válido o ya fue utilizado"));

        if (usuario.getResetTokenExpira() == null
                || !usuario.getResetTokenExpira().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException(
                    "El enlace venció. Solicita uno nuevo desde «¿Olvidaste tu contraseña?»");
        }

        usuario.setClave(passwordEncoder.encode(clave));
        usuario.setResetTokenHash(null);
        usuario.setResetTokenExpira(null);
        usuarioRepository.save(usuario);
    }

    private String sha256(String valor) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(valor.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("No fue posible procesar el token");
        }
    }

    private Rol obtenerRolPermitido(String tipoCuenta) {

        if (tipoCuenta == null) {
            throw new IllegalArgumentException(
                    "Debes seleccionar un tipo de cuenta"
            );
        }

        String tipo = tipoCuenta.trim().toUpperCase(Locale.ROOT);

        if (!"CLIENTE".equals(tipo)) {
            throw new IllegalArgumentException(
                    "El registro directo solo permite cuentas CLIENTE. Los proveedores requieren aprobación."
            );
        }

        return rolRepository.findByNombreIgnoreCase(tipo)
                .orElseThrow(() -> new IllegalStateException(
                        "No se encontró el rol " + tipo + " en la base de datos"
                ));
    }


    private void notificarAdministradoresNuevoCliente(Usuario usuario) {

        usuarioRepository.findAllByRol_NombreIgnoreCase("ADMINISTRADOR")
                .forEach(administrador ->
                        notificacionService.crear(
                                administrador.getId(),
                                "Nuevo cliente registrado",
                                "Se ha registrado un nuevo cliente: "
                                        + usuario.getNombre(),
                                "CLIENTE_REGISTRADO",
                                usuario.getId(),
                                "USUARIO"
                        )
                );
    }
    private String generarTokenUsuario(Usuario usuario) {

        UserDetails usuarioDetails = User.withUsername(usuario.getCorreo())
                .password(usuario.getClave())
                .authorities("ROLE_" + usuario.getRol().getNombre())
                .build();

        return jwtService.generarToken(usuarioDetails);
    }
}
