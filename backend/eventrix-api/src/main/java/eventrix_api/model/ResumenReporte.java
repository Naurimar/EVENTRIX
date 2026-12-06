package eventrix_api.model;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

public class ResumenReporte {

    private long totalEventos;
    private BigDecimal presupuestoTotal;
    private BigDecimal presupuestoPromedio;
    private long totalInvitados;

    private Map<String, Object> eventosPorEstado;
    private Map<String, Object> eventosPorTipo;
    private Map<String, Object> eventosPorMes;

    private Map<String, Object> reservas;
    private Map<String, Object> proveedores;
    private Map<String, Object> invitados;

    private Map<String, Object> usuarios;
    private Map<String, Object> perfilesProveedor;
    private Map<String, Object> proyeccionCrecimiento;
    private Map<String, Object> estrategiasCrecimiento;

    private Object fechaGeneracion;

    // Constructor original: se conserva para compatibilidad.
    public ResumenReporte(
            long totalEventos,
            BigDecimal presupuestoTotal,
            BigDecimal presupuestoPromedio,
            long totalInvitados,
            Map<String, Object> eventosPorEstado,
            Map<String, Object> eventosPorTipo,
            Map<String, Object> eventosPorMes,
            Map<String, Object> reservas,
            Map<String, Object> proveedores,
            Map<String, Object> invitados,
            Object fechaGeneracion) {

        this(
            totalEventos,
            presupuestoTotal,
            presupuestoPromedio,
            totalInvitados,
            eventosPorEstado,
            eventosPorTipo,
            eventosPorMes,
            reservas,
            proveedores,
            invitados,
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            fechaGeneracion
        );
    }

    // Constructor ampliado para el servicio de reportes.
    public ResumenReporte(
            long totalEventos,
            BigDecimal presupuestoTotal,
            BigDecimal presupuestoPromedio,
            long totalInvitados,
            Map<String, Object> eventosPorEstado,
            Map<String, Object> eventosPorTipo,
            Map<String, Object> eventosPorMes,
            Map<String, Object> reservas,
            Map<String, Object> proveedores,
            Map<String, Object> invitados,
            Map<String, Object> usuarios,
            Map<String, Object> perfilesProveedor,
            Map<String, Object> proyeccionCrecimiento,
            Map<String, Object> estrategiasCrecimiento,
            Object fechaGeneracion) {

        this.totalEventos = totalEventos;
        this.presupuestoTotal = presupuestoTotal != null
                ? presupuestoTotal : BigDecimal.ZERO;
        this.presupuestoPromedio = presupuestoPromedio != null
                ? presupuestoPromedio : BigDecimal.ZERO;
        this.totalInvitados = totalInvitados;

        this.eventosPorEstado = mapaSeguro(eventosPorEstado);
        this.eventosPorTipo = mapaSeguro(eventosPorTipo);
        this.eventosPorMes = mapaSeguro(eventosPorMes);

        this.reservas = mapaSeguro(reservas);
        this.proveedores = mapaSeguro(proveedores);
        this.invitados = mapaSeguro(invitados);

        this.usuarios = mapaSeguro(usuarios);
        this.perfilesProveedor = mapaSeguro(perfilesProveedor);
        this.proyeccionCrecimiento = mapaSeguro(proyeccionCrecimiento);
        this.estrategiasCrecimiento = mapaSeguro(estrategiasCrecimiento);

        this.fechaGeneracion = fechaGeneracion;
    }

    private Map<String, Object> mapaSeguro(Map<String, Object> mapa) {
        return mapa != null ? mapa : new LinkedHashMap<>();
    }

    public long getTotalEventos() {
        return totalEventos;
    }

    public String getPresupuestoTotal() {
        return presupuestoTotal.toPlainString();
    }

    public String getPresupuestoPromedio() {
        return presupuestoPromedio.toPlainString();
    }

    public long getTotalInvitados() {
        return totalInvitados;
    }

    public Map<String, Object> getEventosPorEstado() {
        return eventosPorEstado;
    }

    public Map<String, Object> getEventosPorTipo() {
        return eventosPorTipo;
    }

    public Map<String, Object> getEventosPorMes() {
        return eventosPorMes;
    }

    public Map<String, Object> getReservas() {
        return reservas;
    }

    public Map<String, Object> getProveedores() {
        return proveedores;
    }

    public Map<String, Object> getInvitados() {
        return invitados;
    }

    public Map<String, Object> getUsuarios() {
        return usuarios;
    }

    public Map<String, Object> getPerfilesProveedor() {
        return perfilesProveedor;
    }

    public Map<String, Object> getProyeccionCrecimiento() {
        return proyeccionCrecimiento;
    }

    public Map<String, Object> getEstrategiasCrecimiento() {
        return estrategiasCrecimiento;
    }

    public Object getFechaGeneracion() {
        return fechaGeneracion;
    }
}