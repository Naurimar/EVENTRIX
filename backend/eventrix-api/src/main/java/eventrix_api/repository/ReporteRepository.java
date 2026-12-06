package eventrix_api.repository;

import eventrix_api.model.ResumenReporte;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

@Repository
public class ReporteRepository {

    private static final String COLECCION = "resumen_reportes";
    private static final String ID_RESUMEN = "resumen_general";

    private final MongoTemplate mongoTemplate;

    public ReporteRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public ResumenReporte obtenerResumen() {

        Document documento = mongoTemplate.findById(
            ID_RESUMEN,
            Document.class,
            COLECCION
        );

        if (documento == null) {
            return crearResumenVacio();
        }

        return new ResumenReporte(
            obtenerLong(documento, "totalEventos"),
            obtenerDecimal(documento, "presupuestoTotal"),
            obtenerDecimal(documento, "presupuestoPromedio"),
            obtenerLong(documento, "totalInvitados"),

            obtenerMapa(documento, "eventosPorEstado"),
            obtenerMapa(documento, "eventosPorTipo"),
            obtenerMapa(documento, "eventosPorMes"),

            obtenerMapa(documento, "reservas"),
            obtenerMapa(documento, "proveedores"),
            obtenerMapa(documento, "invitados"),

            obtenerMapa(documento, "usuarios"),
            obtenerMapa(documento, "perfilesProveedor"),
            obtenerMapa(documento, "proyeccionCrecimiento"),
            obtenerMapa(documento, "estrategiasCrecimiento"),

            documento.get("fechaGeneracion")
        );
    }

    public void guardarResumen(ResumenReporte resumen) {

        if (resumen == null) {
            throw new IllegalArgumentException(
                "No se puede guardar un resumen nulo."
            );
        }

        // Recupera el documento actual para conservar campos adicionales.
        Document documento = mongoTemplate.findById(
            ID_RESUMEN,
            Document.class,
            COLECCION
        );

        if (documento == null) {
            documento = new Document();
            documento.put("_id", ID_RESUMEN);
        }

        // Indicadores generales.
        documento.put("totalEventos", resumen.getTotalEventos());
        documento.put("presupuestoTotal", resumen.getPresupuestoTotal());
        documento.put("presupuestoPromedio", resumen.getPresupuestoPromedio());
        documento.put("totalInvitados", resumen.getTotalInvitados());

        documento.put("eventosPorEstado", resumen.getEventosPorEstado());
        documento.put("eventosPorTipo", resumen.getEventosPorTipo());
        documento.put("eventosPorMes", resumen.getEventosPorMes());

        // Reservas, proveedores e invitados.
        documento.put("reservas", resumen.getReservas());
        documento.put("proveedores", resumen.getProveedores());
        documento.put("invitados", resumen.getInvitados());

        // Nuevos indicadores de usuarios y proveedores registrados.
        documento.put("usuarios", resumen.getUsuarios());
        documento.put("perfilesProveedor", resumen.getPerfilesProveedor());

        // Proyección y estrategias de crecimiento.
        documento.put(
            "proyeccionCrecimiento",
            resumen.getProyeccionCrecimiento()
        );

        documento.put(
            "estrategiasCrecimiento",
            resumen.getEstrategiasCrecimiento()
        );

        documento.put("fechaGeneracion", resumen.getFechaGeneracion());

        mongoTemplate.save(documento, COLECCION);
    }

    private ResumenReporte crearResumenVacio() {
        return new ResumenReporte(
            0L,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            0L,
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            new LinkedHashMap<>(),
            null
        );
    }

    private Map<String, Object> obtenerMapa(
            Document documento,
            String campo) {

        Object valor = documento.get(campo);

        if (valor instanceof Map<?, ?> mapa) {
            Map<String, Object> resultado = new LinkedHashMap<>();

            mapa.forEach((clave, dato) ->
                resultado.put(String.valueOf(clave), dato)
            );

            return resultado;
        }

        return new LinkedHashMap<>();
    }

    private long obtenerLong(Document documento, String campo) {
        Object valor = documento.get(campo);

        if (valor == null) {
            return 0L;
        }

        if (valor instanceof Number numero) {
            return numero.longValue();
        }

        try {
            return Long.parseLong(valor.toString());
        } catch (NumberFormatException e) {
            throw new IllegalStateException(
                "El campo '" + campo
                    + "' no contiene un número entero válido.",
                e
            );
        }
    }

    private BigDecimal obtenerDecimal(Document documento, String campo) {
        Object valor = documento.get(campo);

        if (valor == null) {
            return BigDecimal.ZERO;
        }

        try {
            return new BigDecimal(valor.toString());
        } catch (NumberFormatException e) {
            throw new IllegalStateException(
                "El campo '" + campo
                    + "' no contiene un número decimal válido.",
                e
            );
        }
    }
}