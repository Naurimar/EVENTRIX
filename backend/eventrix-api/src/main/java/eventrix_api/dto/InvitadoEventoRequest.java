package eventrix_api.dto;

public class InvitadoEventoRequest {

    private String nombre;
    private String correo;
    private String telefono;
    private String restriccionDietetica;
    private Integer idMesa;
    private String estadoRsvp;

    public InvitadoEventoRequest() {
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

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public String getRestriccionDietetica() {
        return restriccionDietetica;
    }

    public void setRestriccionDietetica(String restriccionDietetica) {
        this.restriccionDietetica = restriccionDietetica;
    }

    public Integer getIdMesa() {
        return idMesa;
    }

    public void setIdMesa(Integer idMesa) {
        this.idMesa = idMesa;
    }

    public String getEstadoRsvp() {
        return estadoRsvp;
    }

    public void setEstadoRsvp(String estadoRsvp) {
        this.estadoRsvp = estadoRsvp;
    }
}