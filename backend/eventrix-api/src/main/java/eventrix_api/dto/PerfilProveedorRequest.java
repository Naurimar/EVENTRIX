package eventrix_api.dto;

import jakarta.validation.constraints.Pattern;
import eventrix_api.model.PerfilProveedor;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class PerfilProveedorRequest {

    @NotNull(message = "Debe indicar si es persona natural o jurídica")
    private PerfilProveedor.TipoPersona tipoPersona;

    @Size(max = 150)
    @Pattern(regexp = "(?:^$|^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+(?:[ \'\\-][A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)*$)", message = "El nombre solo admite letras y espacios")
    private String nombreCompleto;

    @Size(max = 20)
    private String tipoDocumentoTitular;

    @Size(max = 30)
    @Pattern(regexp = "(?:^$|^\\d{5,20}$)", message = "El documento solo admite números")
    private String numeroDocumentoTitular;

    @Size(max = 20)
    @Pattern(regexp = "(?:^$|^\\d{5,15}$)", message = "El NIT solo admite números")
    private String nit;

    @Size(max = 1)
    @Pattern(regexp = "(?:^$|^\\d{1,1}$)", message = "El dígito de verificación debe ser un número")
    private String digitoVerificacion;

    @Size(max = 150)
    private String razonSocial;

    @Size(max = 150)
    @Pattern(regexp = "(?:^$|^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+(?:[ \'\\-][A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)*$)", message = "El nombre del representante solo admite letras y espacios")
    private String nombreRepresentante;

    @Size(max = 20)
    private String tipoDocumentoRepresentante;

    @Size(max = 30)
    @Pattern(regexp = "(?:^$|^\\d{5,20}$)", message = "El documento del representante solo admite números")
    private String numeroDocumentoRepresentante;

    @Size(max = 30)
    @Pattern(regexp = "(?:^$|^\\d{7,15}$)", message = "El teléfono solo admite números (7 a 15 dígitos)")
    private String telefonoContacto;

    public PerfilProveedor.TipoPersona getTipoPersona() {
        return tipoPersona;
    }

    public void setTipoPersona(PerfilProveedor.TipoPersona tipoPersona) {
        this.tipoPersona = tipoPersona;
    }

    public String getNombreCompleto() {
        return nombreCompleto;
    }

    public void setNombreCompleto(String nombreCompleto) {
        this.nombreCompleto = nombreCompleto;
    }

    public String getTipoDocumentoTitular() {
        return tipoDocumentoTitular;
    }

    public void setTipoDocumentoTitular(String tipoDocumentoTitular) {
        this.tipoDocumentoTitular = tipoDocumentoTitular;
    }

    public String getNumeroDocumentoTitular() {
        return numeroDocumentoTitular;
    }

    public void setNumeroDocumentoTitular(String numeroDocumentoTitular) {
        this.numeroDocumentoTitular = numeroDocumentoTitular;
    }

    public String getNit() {
        return nit;
    }

    public void setNit(String nit) {
        this.nit = nit;
    }

    public String getDigitoVerificacion() {
        return digitoVerificacion;
    }

    public void setDigitoVerificacion(String digitoVerificacion) {
        this.digitoVerificacion = digitoVerificacion;
    }

    public String getRazonSocial() {
        return razonSocial;
    }

    public void setRazonSocial(String razonSocial) {
        this.razonSocial = razonSocial;
    }

    public String getNombreRepresentante() {
        return nombreRepresentante;
    }

    public void setNombreRepresentante(String nombreRepresentante) {
        this.nombreRepresentante = nombreRepresentante;
    }

    public String getTipoDocumentoRepresentante() {
        return tipoDocumentoRepresentante;
    }

    public void setTipoDocumentoRepresentante(String tipoDocumentoRepresentante) {
        this.tipoDocumentoRepresentante = tipoDocumentoRepresentante;
    }

    public String getNumeroDocumentoRepresentante() {
        return numeroDocumentoRepresentante;
    }

    public void setNumeroDocumentoRepresentante(String numeroDocumentoRepresentante) {
        this.numeroDocumentoRepresentante = numeroDocumentoRepresentante;
    }

    public String getTelefonoContacto() {
        return telefonoContacto;
    }

    public void setTelefonoContacto(String telefonoContacto) {
        this.telefonoContacto = telefonoContacto;
    }
}
