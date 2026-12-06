package eventrix_api.service;

import eventrix_api.model.ResumenReporte;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class ReporteService {

    private final JdbcTemplate jdbcTemplate;

    public ReporteService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public ResumenReporte generarResumen() {

        // Indicadores generales de eventos.
        long totalEventos = consultarLong(
            "SELECT COUNT(*) FROM evento"
        );

        BigDecimal presupuestoTotal = consultarDecimal(
            "SELECT COALESCE(SUM(presupuesto), 0) FROM evento"
        );

        BigDecimal presupuestoPromedio = consultarDecimal(
            "SELECT COALESCE(AVG(presupuesto), 0) FROM evento"
        );

        long totalInvitados = consultarLong(
            "SELECT COALESCE(SUM(num_invitados), 0) FROM evento"
        );

        Map<String, Object> eventosPorEstado = consultarDistribucion(
            "SELECT estado, COUNT(*) AS cantidad " +
            "FROM evento GROUP BY estado ORDER BY estado"
        );

        Map<String, Object> eventosPorTipo = consultarDistribucion(
            "SELECT tipo, COUNT(*) AS cantidad " +
            "FROM evento GROUP BY tipo ORDER BY tipo"
        );

        Map<String, Object> eventosPorMes = consultarDistribucion(
            "SELECT DATE_FORMAT(fecha, '%Y-%m') AS periodo, " +
            "COUNT(*) AS cantidad FROM evento " +
            "GROUP BY DATE_FORMAT(fecha, '%Y-%m') ORDER BY periodo"
        );

        // Indicadores de reservas: cada reserva es una solicitud de servicio de un cliente.
        // El costo no incluye las solicitudes rechazadas ni canceladas.
        Map<String, Object> reservas = new LinkedHashMap<>();

        reservas.put("totalReservas", consultarLong(
            "SELECT COUNT(*) FROM solicitud_servicio"
        ));

        reservas.put("costoTotalReservas", consultarDecimal(
            "SELECT COALESCE(SUM(cantidad * precio_unitario), 0) FROM solicitud_servicio " +
            "WHERE estado NOT IN ('RECHAZADA', 'CANCELADA')"
        ).toPlainString());

        reservas.put("costoPromedioReserva", consultarDecimal(
            "SELECT COALESCE(AVG(cantidad * precio_unitario), 0) FROM solicitud_servicio " +
            "WHERE estado NOT IN ('RECHAZADA', 'CANCELADA')"
        ).toPlainString());

        reservas.put("reservasPorEstado", consultarDistribucion(
            "SELECT estado, COUNT(*) AS cantidad " +
            "FROM solicitud_servicio GROUP BY estado ORDER BY estado"
        ));

        // Proveedores: cuentas registradas con rol PROVEEDOR.
        Map<String, Object> proveedores = new LinkedHashMap<>();

        proveedores.put("totalProveedores", consultarLong(
            "SELECT COUNT(*) FROM usuario u JOIN rol r ON r.id_rol = u.id_rol " +
            "WHERE r.nombre_rol = 'PROVEEDOR'"
        ));

        proveedores.put("proveedoresActivos", consultarLong(
            "SELECT COUNT(*) FROM usuario u JOIN rol r ON r.id_rol = u.id_rol " +
            "WHERE r.nombre_rol = 'PROVEEDOR' AND u.estado = 1"
        ));

        proveedores.put("proveedoresInactivos", consultarLong(
            "SELECT COUNT(*) FROM usuario u JOIN rol r ON r.id_rol = u.id_rol " +
            "WHERE r.nombre_rol = 'PROVEEDOR' AND u.estado = 0"
        ));

        proveedores.put("calificacionPromedio", consultarDecimal(
            "SELECT COALESCE(AVG(calificacion), 0) FROM solicitud_servicio " +
            "WHERE calificacion IS NOT NULL"
        ).toPlainString());

        proveedores.put("proveedoresPorCategoria", consultarDistribucion(
            "SELECT t.nombre_tipo, COUNT(DISTINCT s.id_usuario) AS cantidad " +
            "FROM tipo_servicio t " +
            "LEFT JOIN servicio s ON s.id_tipo = t.id_tipo AND s.activo = 1 " +
            "GROUP BY t.id_tipo, t.nombre_tipo " +
            "ORDER BY t.nombre_tipo"
        ));

        // Invitados registrados y sus asociaciones con eventos.
        Map<String, Object> invitados = new LinkedHashMap<>();

        invitados.put("totalInvitadosRegistrados", consultarLong(
            "SELECT COUNT(*) FROM invitado"
        ));

        invitados.put("totalInvitadosAsociados", consultarLong(
            "SELECT COUNT(DISTINCT id_invitado) FROM evento_invitado"
        ));

        invitados.put("participaciones", consultarLong(
            "SELECT COUNT(*) FROM evento_invitado"
        ));

        invitados.put("eventosConInvitados", consultarLong(
            "SELECT COUNT(DISTINCT id_evento) FROM evento_invitado"
        ));

        invitados.put("invitadosPorEstado", consultarDistribucion(
            "SELECT COALESCE(estado_rsvp, 'SIN_ESTADO') AS estado, " +
            "COUNT(*) AS cantidad FROM evento_invitado " +
            "GROUP BY estado_rsvp ORDER BY estado"
        ));

        // Cuentas de usuarios de la plataforma.
        Map<String, Object> usuarios = new LinkedHashMap<>();

        usuarios.put("totalUsuarios", consultarLong(
            "SELECT COUNT(*) FROM usuario"
        ));

        usuarios.put("usuariosActivos", consultarLong(
            "SELECT COUNT(*) FROM usuario WHERE estado = 1"
        ));

        usuarios.put("usuariosInactivos", consultarLong(
            "SELECT COUNT(*) FROM usuario WHERE estado = 0"
        ));

        usuarios.put("usuariosPorRol", consultarDistribucion(
            "SELECT r.nombre_rol, COUNT(u.id_usuario) AS cantidad " +
            "FROM rol r LEFT JOIN usuario u ON u.id_rol = r.id_rol " +
            "GROUP BY r.id_rol, r.nombre_rol ORDER BY r.nombre_rol"
        ));

        // Registros de usuarios por mes (base de la proyección de crecimiento).
        usuarios.put("usuariosPorMes", consultarDistribucion(
            "SELECT DATE_FORMAT(fecha_registro, '%Y-%m') AS periodo, " +
            "COUNT(*) AS cantidad FROM usuario " +
            "WHERE fecha_registro IS NOT NULL " +
            "GROUP BY DATE_FORMAT(fecha_registro, '%Y-%m') ORDER BY periodo"
        ));

        // Perfiles de proveedores: información separada del directorio comercial.
        Map<String, Object> perfilesProveedor = new LinkedHashMap<>();

        perfilesProveedor.put("totalPerfiles", consultarLong(
            "SELECT COUNT(*) FROM perfil_proveedor"
        ));

        perfilesProveedor.put("aprobados", consultarLong(
            "SELECT COUNT(*) FROM perfil_proveedor " +
            "WHERE estado_verificacion = 'APROBADO'"
        ));

        perfilesProveedor.put("pendientes", consultarLong(
            "SELECT COUNT(*) FROM perfil_proveedor " +
            "WHERE estado_verificacion = 'PENDIENTE'"
        ));

        perfilesProveedor.put("enRevision", consultarLong(
            "SELECT COUNT(*) FROM perfil_proveedor " +
            "WHERE estado_verificacion = 'EN_REVISION'"
        ));

        perfilesProveedor.put("rechazados", consultarLong(
            "SELECT COUNT(*) FROM perfil_proveedor " +
            "WHERE estado_verificacion = 'RECHAZADO'"
        ));

        // Proyección y estrategias calculadas con las estadísticas actuales:
        // cambian solas cuando varían usuarios, proveedores, reservas o eventos.
        CrecimientoAnalitica.Resultado crecimiento = CrecimientoAnalitica.calcular(
            usuarios, eventosPorMes, totalEventos,
            reservas, proveedores, perfilesProveedor
        );

        Map<String, Object> proyeccionCrecimiento =
            CrecimientoAnalitica.aMapaProyeccion(crecimiento);

        Map<String, Object> estrategiasCrecimiento =
            CrecimientoAnalitica.aMapaEstrategias(crecimiento);

        return new ResumenReporte(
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
            usuarios,
            perfilesProveedor,
            proyeccionCrecimiento,
            estrategiasCrecimiento,
            Instant.now().toString()
        );
    }

    private long consultarLong(String sql) {
        Long resultado = jdbcTemplate.queryForObject(sql, Long.class);
        return resultado != null ? resultado : 0L;
    }

    private BigDecimal consultarDecimal(String sql) {
        BigDecimal resultado =
            jdbcTemplate.queryForObject(sql, BigDecimal.class);

        return resultado != null ? resultado : BigDecimal.ZERO;
    }

    private Map<String, Object> consultarDistribucion(String sql) {

        return jdbcTemplate.query(sql, resultado -> {

            Map<String, Object> distribucion = new LinkedHashMap<>();

            while (resultado.next()) {
                String etiqueta = resultado.getString(1);
                long cantidad = resultado.getLong(2);

                distribucion.put(
                    etiqueta != null ? etiqueta : "SIN_CLASIFICAR",
                    cantidad
                );
            }

            return distribucion;
        });
    }
}
