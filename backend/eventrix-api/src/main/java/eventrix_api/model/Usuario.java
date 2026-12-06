
package eventrix_api.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "usuario")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario")
    private Integer id;

    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    @Column(name = "correo", nullable = false, unique = true, length = 150)
    private String correo;

    @Column(name = "google_sub", unique = true, length = 255)
    private String googleSub;

    @Column(name = "clave", nullable = false, length = 255)
    private String clave;

    @Column(name = "estado", nullable = false)
    private Boolean estado;

    @Column(name = "fecha_registro")
    private LocalDateTime fechaRegistro;

    @Column(name = "reset_token_hash", length = 64)
    private String resetTokenHash;

    @Column(name = "reset_token_expira")
    private LocalDateTime resetTokenExpira;

    @Column(name = "id_ciudad")
    private Integer idCiudad;

    @Column(name = "bienvenida_completada", nullable = false)
    private Boolean bienvenidaCompletada = false;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "id_rol", nullable = false)
    private Rol rol;

    public Usuario() {
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getCorreo() {
        return correo;
    }

    public void setCorreo(String correo) {
        this.correo = correo;
    }

    public String getClave() {
        return clave;
    }

    public void setClave(String clave) {
        this.clave = clave;
    }

    public String getGoogleSub() {
        return googleSub;
    }

    public void setGoogleSub(String googleSub) {
        this.googleSub = googleSub;
    }

    public Boolean getEstado() {
        return estado;
    }

    public void setEstado(Boolean estado) {
        this.estado = estado;
    }

    public LocalDateTime getFechaRegistro() {
        return fechaRegistro;
    }

    public void setFechaRegistro(LocalDateTime fechaRegistro) {
        this.fechaRegistro = fechaRegistro;
    }

    public Boolean getBienvenidaCompletada() {
        return bienvenidaCompletada;
    }

    public void setBienvenidaCompletada(Boolean bienvenidaCompletada) {
        this.bienvenidaCompletada = bienvenidaCompletada;
    }
    public String getResetTokenHash() { return resetTokenHash; }
    public void setResetTokenHash(String v) { this.resetTokenHash = v; }
    public LocalDateTime getResetTokenExpira() { return resetTokenExpira; }
    public void setResetTokenExpira(LocalDateTime v) { this.resetTokenExpira = v; }

    public Rol getRol() {
        return rol;
    }

    public void setRol(Rol rol) {
        this.rol = rol;
    }

    public Integer getIdCiudad() { return idCiudad; }

    public void setIdCiudad(Integer idCiudad) { this.idCiudad = idCiudad; }
}
