package eventrix_api.service;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Calcula, a partir de las estadísticas reales de la plataforma, la proyección de captación
 * de usuarios y las estrategias recomendadas. No usa valores fijos: cuando cambian los
 * registros, los proveedores, las reservas o los eventos de cada mes, el resultado cambia solo.
 */
final class CrecimientoAnalitica {

    private CrecimientoAnalitica() { }

    static final int MESES_PROYECCION = 6;
    private static final int MESES_HISTORIAL = 6;
    private static final int RITMO_INICIAL = 5;   // cuando todavía no hay historial de registros

    record Escenario(String nombre, int nuevosPorMes, long nuevos, long total) { }

    record Estrategia(String titulo, String descripcion, String indicador, int puntaje) { }

    static final class Resultado {
        long usuariosBase;
        int ritmoBase;                       // usuarios nuevos por mes del escenario conservador
        double promedioMensual;              // registros por mes en el historial
        int mesesHistorial;                  // meses con historial que se tuvieron en cuenta
        double variacion;                    // % frente al periodo anterior
        String tendencia = "";
        boolean serieDeUsuarios;             // true: registros reales; false: eventos como referencia
        List<String> etiquetas = new ArrayList<>();
        List<Long> valores = new ArrayList<>();
        List<Escenario> escenarios = new ArrayList<>();
        List<Estrategia> estrategias = new ArrayList<>();
    }

    // ------------------------------------------------------------------ cálculo principal
    static Resultado calcular(Map<String, Object> usuarios,
                              Map<String, Object> eventosPorMes,
                              long totalEventos,
                              Map<String, Object> reservas,
                              Map<String, Object> proveedores,
                              Map<String, Object> perfiles) {

        Resultado r = new Resultado();
        r.usuariosBase = (long) num(usuarios, "totalUsuarios");

        // Serie de los últimos meses: registros de usuarios (o eventos si no hay registros por mes).
        Map<String, Object> porMes = mapa(usuarios == null ? null : usuarios.get("usuariosPorMes"));
        r.serieDeUsuarios = usuarios != null && usuarios.containsKey("usuariosPorMes");
        Map<String, Object> origen = r.serieDeUsuarios ? porMes : mapa(eventosPorMes);

        YearMonth actual = YearMonth.now(PdfKit.ZONA);
        for (int i = MESES_HISTORIAL - 1; i >= 0; i--) {
            YearMonth ym = actual.minusMonths(i);
            r.etiquetas.add(ym.toString());
            r.valores.add((long) num(origen, ym.toString()));
        }

        int primero = -1;
        long suma = 0;
        for (int i = 0; i < r.valores.size(); i++) {
            if (r.valores.get(i) > 0 && primero < 0) primero = i;
            suma += r.valores.get(i);
        }
        r.mesesHistorial = primero < 0 ? 0 : r.valores.size() - primero;
        r.promedioMensual = r.mesesHistorial == 0 ? 0 : (double) suma / r.mesesHistorial;

        // Tendencia: compara la mitad más reciente del historial con la anterior.
        if (r.mesesHistorial >= 2) {
            int mitad = r.mesesHistorial / 2;
            int n = r.valores.size();
            long reciente = 0, anterior = 0;
            for (int i = 0; i < mitad; i++) {
                reciente += r.valores.get(n - 1 - i);
                anterior += r.valores.get(n - 1 - mitad - i);
            }
            r.variacion = anterior == 0 ? (reciente > 0 ? 100 : 0) : (reciente - anterior) * 100.0 / anterior;
            r.tendencia = r.variacion >= 10 ? "En crecimiento" : (r.variacion <= -10 ? "En descenso" : "Estable");
        } else {
            r.tendencia = "Sin historial suficiente";
        }

        // Escenarios: el ritmo base sale del promedio real, ajustado por la tendencia.
        if (!r.serieDeUsuarios || suma <= 0) {
            r.ritmoBase = RITMO_INICIAL;
        } else {
            double factor = switch (r.tendencia) {
                case "En crecimiento" -> 1.2;
                case "En descenso" -> 0.8;
                default -> 1.0;
            };
            r.ritmoBase = (int) Math.max(1, Math.round(r.promedioMensual * factor));
        }
        String[] nombres = {"Conservador", "Moderado", "Optimista"};
        for (int i = 0; i < 3; i++) {
            int porMesEsc = r.ritmoBase * (i + 1);
            long nuevos = (long) porMesEsc * MESES_PROYECCION;
            r.escenarios.add(new Escenario(nombres[i], porMesEsc, nuevos, r.usuariosBase + nuevos));
        }

        r.estrategias = estrategias(r, usuarios, eventosPorMes, totalEventos, reservas, proveedores, perfiles);
        return r;
    }

    // ------------------------------------------------------------------ estrategias
    private static List<Estrategia> estrategias(Resultado r,
                                                Map<String, Object> usuarios,
                                                Map<String, Object> eventosPorMes,
                                                long totalEventos,
                                                Map<String, Object> reservas,
                                                Map<String, Object> proveedores,
                                                Map<String, Object> perfiles) {

        List<Estrategia> lista = new ArrayList<>();

        Map<String, Object> porRol = mapa(usuarios == null ? null : usuarios.get("usuariosPorRol"));
        long clientes = porRolContiene(porRol, "CLIENTE");
        long provActivos = (long) num(proveedores, "proveedoresActivos");
        long provInactivos = (long) num(proveedores, "proveedoresInactivos");
        double calificacion = num(proveedores, "calificacionPromedio");
        long totalReservas = (long) num(reservas, "totalReservas");
        long pendientes = (long) num(perfiles, "pendientes") + (long) num(perfiles, "enRevision");

        // 1) Equilibrio entre clientes y proveedores.
        if (provActivos == 0) {
            lista.add(new Estrategia("Captar proveedores",
                    "Aún no hay proveedores activos: invitar a los primeros a registrar sus servicios.",
                    "Proveedores activos y servicios publicados.", 100));
        } else if (clientes > 0 && clientes >= provActivos * 5) {
            lista.add(new Estrategia("Captar proveedores",
                    "Hay " + clientes + " clientes para " + provActivos + " proveedores activos: sumar más servicios.",
                    "Clientes por proveedor activo.", 90));
        }
        if (!porRol.isEmpty() && clientes == 0) {
            lista.add(new Estrategia("Captar clientes",
                    "Todavía no hay clientes registrados: promocionar EVENTRIX entre quienes organizan eventos.",
                    "Clientes registrados.", 95));
        } else if (!porRol.isEmpty() && provActivos > 0 && clientes < provActivos) {
            lista.add(new Estrategia("Captar clientes",
                    "Hay " + provActivos + " proveedores activos y solo " + clientes + " clientes: atraer más organizadores.",
                    "Clientes por proveedor activo.", 85));
        }

        // 2) Categorías de servicio sin proveedores.
        Map<String, Object> categorias = mapa(proveedores == null ? null : proveedores.get("proveedoresPorCategoria"));
        List<String> vacias = new ArrayList<>();
        for (Map.Entry<String, Object> e : categorias.entrySet()) {
            if (aDouble(e.getValue()) <= 0) vacias.add(e.getKey().replace('_', ' '));
        }
        if (!vacias.isEmpty()) {
            String nombres = String.join(", ", vacias.subList(0, Math.min(3, vacias.size())));
            if (vacias.size() > 3) nombres += " y " + (vacias.size() - 3) + " más";
            lista.add(new Estrategia("Cubrir categorías vacías",
                    "Sin proveedores en: " + nombres + ". Incorporar servicios en esas categorías.",
                    "Categorías con al menos un proveedor.", 80));
        }

        // 3) Verificación de perfiles de proveedor.
        if (pendientes > 0) {
            lista.add(new Estrategia("Agilizar la verificación",
                    pendientes + (pendientes == 1 ? " perfil de proveedor espera" : " perfiles de proveedor esperan")
                            + " aprobación: revisarlos para sumar oferta.",
                    "Perfiles pendientes o en revisión.", 75));
        }

        // 4) Eventos y reservas.
        if (totalEventos == 0) {
            lista.add(new Estrategia("Activar la creación de eventos",
                    "Aún no hay eventos registrados: guiar a los clientes en su primer evento.",
                    "Eventos creados.", 88));
        } else if (totalReservas < totalEventos) {
            lista.add(new Estrategia("Convertir eventos en reservas",
                    "Hay " + totalReservas + (totalReservas == 1 ? " reserva" : " reservas") + " para "
                            + totalEventos + (totalEventos == 1 ? " evento" : " eventos")
                            + ": facilitar la contratación de proveedores.",
                    "Reservas por evento.", 70));
        }

        // 5) Tendencia mensual de eventos.
        long[] ultimos = ultimosDos(eventosPorMes);
        if (ultimos != null) {
            if (ultimos[1] < ultimos[0]) {
                lista.add(new Estrategia("Reactivar la demanda",
                        "Los eventos bajaron de " + ultimos[0] + " a " + ultimos[1] + " frente al mes anterior: lanzar campañas.",
                        "Eventos por mes.", 78));
            } else if (ultimos[1] > ultimos[0]) {
                lista.add(new Estrategia("Sostener el crecimiento",
                        "Los eventos subieron de " + ultimos[0] + " a " + ultimos[1] + " este mes: reforzar la oferta de proveedores.",
                        "Eventos por mes.", 40));
            }
        }

        // 6) Proveedores inactivos y calidad.
        if (provInactivos > 0) {
            lista.add(new Estrategia("Reactivar proveedores",
                    "Hay " + provInactivos + (provInactivos == 1 ? " proveedor inactivo" : " proveedores inactivos")
                            + ": contactarlos para que vuelvan a ofrecer servicios.",
                    "Proveedores activos.", 60));
        }
        if (calificacion > 0 && calificacion < 4) {
            lista.add(new Estrategia("Mejorar la calidad del servicio",
                    "La calificación promedio es " + String.format(Locale.US, "%.2f", calificacion)
                            + " de 5: acompañar a los proveedores con menor puntaje.",
                    "Calificación promedio de proveedores.", 65));
        }

        // 7) Tendencia de registros de usuarios.
        String fuente = r.serieDeUsuarios ? "registros" : "eventos";
        if ("En descenso".equals(r.tendencia)) {
            lista.add(new Estrategia("Reforzar la captación",
                    "Los " + fuente + " bajaron " + Math.round(Math.abs(r.variacion))
                            + " % frente al periodo anterior: intensificar redes sociales y alianzas.",
                    "Nuevos registros por mes.", 82));
        } else if ("En crecimiento".equals(r.tendencia)) {
            lista.add(new Estrategia("Aprovechar el impulso",
                    "Los " + fuente + " crecieron " + Math.round(r.variacion)
                            + " % frente al periodo anterior: activar el programa de referidos.",
                    "Registros por invitación.", 45));
        }

        // Estrategias de base: siempre disponibles para completar la lista.
        lista.add(new Estrategia("Redes sociales", "Promocionar EVENTRIX digitalmente.", "Visitas y nuevos registros.", 30));
        lista.add(new Estrategia("Alianzas", "Contactar organizadores y empresas de eventos.", "Alianzas activas.", 28));
        lista.add(new Estrategia("Referidos", "Incentivar invitaciones de nuevos usuarios.", "Registros por invitación.", 26));
        lista.add(new Estrategia("Fidelización", "Ofrecer una experiencia sencilla y confiable.", "Usuarios que regresan.", 24));
        lista.add(new Estrategia("Proveedores", "Incorporar nuevos servicios profesionales.", "Servicios publicados.", 22));

        lista.sort((a, b) -> Integer.compare(b.puntaje(), a.puntaje()));
        return new ArrayList<>(lista.subList(0, 5));
    }

    // ------------------------------------------------------------------ mapas para el JSON del resumen
    /** Proyección en el formato que guarda el resumen (mismas claves de siempre, valores calculados). */
    static Map<String, Object> aMapaProyeccion(Resultado r) {
        Map<String, Object> p = new LinkedHashMap<>();
        List<Map<String, Object>> escenarios = new ArrayList<>();
        for (Escenario e : r.escenarios) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("nombre", e.nombre());
            m.put("nuevosPorMes", e.nuevosPorMes());
            m.put("nuevosEstimados", e.nuevos());
            m.put("usuariosBase", r.usuariosBase);
            m.put("totalProyectado", e.total());
            m.put("meses", MESES_PROYECCION);
            escenarios.add(m);
        }
        p.put("mesesProyeccion", MESES_PROYECCION);
        p.put("usuariosBase", r.usuariosBase);
        p.put("ritmoMensualBase", r.ritmoBase);
        p.put("promedioMensualReal", Math.round(r.promedioMensual * 10) / 10.0);
        p.put("tendencia", r.tendencia);
        p.put("variacionPorcentual", Math.round(r.variacion * 10) / 10.0);
        p.put("escenarios", escenarios);
        p.put("nota", "Estimaciones hipotéticas calculadas con las estadísticas actuales; "
                + "no representan usuarios ya registrados.");
        return p;
    }

    static Map<String, Object> aMapaEstrategias(Resultado r) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < r.estrategias.size(); i++) {
            Estrategia e = r.estrategias.get(i);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("titulo", e.titulo());
            m.put("descripcion", e.descripcion());
            m.put("indicador", e.indicador());
            out.put("estrategia" + (i + 1), m);
        }
        return out;
    }

    // ------------------------------------------------------------------ utilidades
    private static long[] ultimosDos(Map<String, Object> eventosPorMes) {
        if (eventosPorMes == null || eventosPorMes.size() < 2) return null;
        List<Map.Entry<String, Object>> filas = new ArrayList<>(eventosPorMes.entrySet());
        filas.sort(Map.Entry.comparingByKey());
        long anterior = (long) aDouble(filas.get(filas.size() - 2).getValue());
        long ultimo = (long) aDouble(filas.get(filas.size() - 1).getValue());
        return new long[]{anterior, ultimo};
    }

    private static long porRolContiene(Map<String, Object> porRol, String texto) {
        long total = 0;
        for (Map.Entry<String, Object> e : porRol.entrySet()) {
            if (e.getKey() != null && e.getKey().toUpperCase(Locale.ROOT).contains(texto)) {
                total += (long) aDouble(e.getValue());
            }
        }
        return total;
    }

    private static Map<String, Object> mapa(Object o) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (o instanceof Map<?, ?> m) {
            m.forEach((k, v) -> out.put(String.valueOf(k), v));
        }
        return out;
    }

    private static double num(Map<String, Object> m, String clave) {
        return m == null ? 0 : aDouble(m.get(clave));
    }

    private static double aDouble(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        if (o == null) return 0;
        try { return Double.parseDouble(o.toString()); } catch (NumberFormatException e) { return 0; }
    }
}
