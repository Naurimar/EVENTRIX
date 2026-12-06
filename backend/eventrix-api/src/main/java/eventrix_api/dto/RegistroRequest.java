package eventrix_api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class RegistroRequest {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 100, message = "El nombre no puede superar 100 caracteres")
    @Pattern(regexp = "(?:^$|^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+(?:[ \'\\-][A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)*$)", message = "El nombre solo admite letras y espacios")
    private String nombre;

    @NotBlank(message = "El correo es obligatorio")
    @Email(message = "El correo no tiene un formato válido")
    @Size(max = 150, message = "El correo no puede superar 150 caracteres")
    private String correo;

    @NotBlank(message = "La contraseña es obligatoria")
    @Size(min = 8, max = 100, message = "La contraseña debe tener entre 8 y 100 caracteres")
    private String clave;

    @NotBlank(message = "Debe seleccionar un tipo de cuenta")
    @Pattern(
            regexp = "(?i)CLIENTE|PROVEEDOR",
            message = "El tipo de cuenta debe ser CLIENTE o PROVEEDOR"
    )
    private String tipoCuenta;

    private Integer idCiudad;

    public RegistroRequest() {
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

    public String getTipoCuenta() {
        return tipoCuenta;
    }

    public void setTipoCuenta(String tipoCuenta) {
        this.tipoCuenta = tipoCuenta;
    }

    public Integer getIdCiudad() { return idCiudad; }

    public void setIdCiudad(Integer idCiudad) { this.idCiudad = idCiudad; }
}
