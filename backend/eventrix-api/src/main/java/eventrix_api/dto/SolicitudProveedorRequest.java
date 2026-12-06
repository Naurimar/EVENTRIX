package eventrix_api.dto;

import jakarta.validation.constraints.Pattern;
public class SolicitudProveedorRequest {

    private String correo;
    private String tipoPersona;

    // Persona natural
    @Pattern(regexp = "(?:^$|^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+(?:[ \'\\-][A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)*$)", message = "El nombre solo admite letras y espacios")
    private String nombreCompleto;
    private String tipoDocumentoTitular;
    @Pattern(regexp = "(?:^$|^\\d{5,20}$)", message = "El documento solo admite números")
    private String numeroDocumentoTitular;

    // Persona juridica
    @Pattern(regexp = "(?:^$|^\\d{5,15}$)", message = "El NIT solo admite números")
    private String nit;
    @Pattern(regexp = "(?:^$|^\\d{1,1}$)", message = "El dígito de verificación debe ser un número")
    private String digitoVerificacion;
    private String razonSocial;
    @Pattern(regexp = "(?:^$|^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+(?:[ \'\\-][A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)*$)", message = "El nombre del representante solo admite letras y espacios")
    private String nombreRepresentante;
    private String tipoDocumentoRepresentante;
    @Pattern(regexp = "(?:^$|^\\d{5,20}$)", message = "El documento del representante solo admite números")
    private String numeroDocumentoRepresentante;
    @Pattern(regexp = "(?:^$|^\\d{7,15}$)", message = "El teléfono solo admite números (7 a 15 dígitos)")

    private String telefonoContacto;

    private Integer idCiudad;

    private java.util.List<Integer> categorias;

    public java.util.List<Integer> getCategorias() { return categorias; }

    public void setCategorias(java.util.List<Integer> categorias) { this.categorias = categorias; }

    public SolicitudProveedorRequest() {
    }

    public String getCorreo() {
        return correo;
    }

    public void setCorreo(String correo) {
        this.correo = correo;
    }

    public String getTipoPersona() {
        return tipoPersona;
    }

    public void setTipoPersona(String tipoPersona) {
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

    public Integer getIdCiudad() { return idCiudad; }

    public void setIdCiudad(Integer idCiudad) { this.idCiudad = idCiudad; }
}
