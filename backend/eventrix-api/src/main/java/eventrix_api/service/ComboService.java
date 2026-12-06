package eventrix_api.service;

import eventrix_api.model.Usuario;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Combos: un proveedor agrupa varios de sus servicios con un descuento. */
@Service
public class ComboService {

    private final JdbcTemplate jdbc;
    private final ServicioProveedorService servicios;

    public ComboService(JdbcTemplate jdbc, ServicioProveedorService servicios) {
        this.jdbc = jdbc;
        this.servicios = servicios;
    }

    private ResponseStatusException mal(String m) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, m);
    }

    private Usuario proveedor(Authentication auth) {
        Usuario u = servicios.usuario(auth);
        if (!"PROVEEDOR".equals(servicios.rol(u))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo los proveedores administran combos");
        }
        Integer ok = jdbc.queryForObject(
                "SELECT COUNT(*) FROM perfil_proveedor WHERE id_usuario=? AND estado_verificacion='APROBADO'",
                Integer.class, u.getId());
        if (ok == null || ok == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tu cuenta aún no está aprobada");
        }
        return u;
    }

    private List<Map<String, Object>> conServicios(List<Map<String, Object>> combos) {
        List<Map<String, Object>> salida = new ArrayList<>();
        for (Map<String, Object> c : combos) {
            Map<String, Object> m = new LinkedHashMap<>(c);
            List<Map<String, Object>> items = jdbc.queryForList("""
                    SELECT s.id_servicio AS idServicio, s.nombre, s.descripcion, s.precio, s.id_tipo AS idTipo,
                           t.nombre_tipo AS categoria, s.imagen_url AS imagenUrl, s.tipo_cobro AS tipoCobro, s.incluye, s.capacidad, s.ubicacion
                    FROM combo_servicio cs
                    JOIN servicio s ON s.id_servicio = cs.id_servicio
                    JOIN tipo_servicio t ON t.id_tipo = s.id_tipo
                    WHERE cs.id_combo = ? ORDER BY s.id_tipo, s.nombre
                    """, c.get("idCombo"));
            BigDecimal base = BigDecimal.ZERO;
            for (Map<String, Object> it : items) {
                base = base.add(new BigDecimal(String.valueOf(it.get("precio"))));
            }
            BigDecimal pct = new BigDecimal(String.valueOf(c.get("descuentoPct")));
            BigDecimal final_ = base.multiply(BigDecimal.valueOf(100).subtract(pct))
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            m.put("servicios", items);
            m.put("fechas", items.isEmpty() ? List.of() : jdbc.query(
                    "SELECT fecha FROM servicio_disponibilidad WHERE id_servicio = ? AND fecha >= CURDATE() ORDER BY fecha",
                    (rs, i) -> rs.getDate(1).toLocalDate().toString(), items.get(0).get("idServicio")));
            m.put("precioBase", base);
            m.put("precioFinal", final_);
            salida.add(m);
        }
        return salida;
    }

    public List<Map<String, Object>> mios(Authentication auth) {
        Usuario u = proveedor(auth);
        return conServicios(jdbc.queryForList("""
                SELECT id_combo AS idCombo, nombre, descripcion, descuento_pct AS descuentoPct, activo
                FROM combo_proveedor WHERE id_usuario = ? ORDER BY id_combo DESC
                """, u.getId()));
    }

    /** Combos activos de proveedores aprobados, con todos sus servicios disponibles. */
    public List<Map<String, Object>> catalogo() {
        List<Map<String, Object>> lista = jdbc.queryForList("""
                SELECT c.id_combo AS idCombo, c.nombre, c.descripcion, c.descuento_pct AS descuentoPct, 1 AS activo,
                       c.id_usuario AS idProveedor,
                       COALESCE(NULLIF(pp.razon_social,''), pp.nombre_completo, u.nombre) AS proveedor,
                       ci.nombre_ciudad AS ciudad, ci.id_ciudad AS idCiudad
                FROM combo_proveedor c
                JOIN usuario u ON u.id_usuario = c.id_usuario AND u.estado = 1
                JOIN perfil_proveedor pp ON pp.id_usuario = c.id_usuario AND pp.estado_verificacion = 'APROBADO'
                LEFT JOIN ciudad ci ON ci.id_ciudad = u.id_ciudad
                WHERE c.activo = 1
                  AND NOT EXISTS (SELECT 1 FROM combo_servicio cs JOIN servicio s ON s.id_servicio = cs.id_servicio
                                  WHERE cs.id_combo = c.id_combo AND (s.activo = 0 OR s.disponible = 0))
                ORDER BY c.id_combo DESC
                """);
        return conServicios(lista);
    }

    private BigDecimal descuento(Map<String, Object> d) {
        Object v = d.get("descuentoPct");
        try {
            BigDecimal pct = v == null || String.valueOf(v).isBlank() ? BigDecimal.ZERO : new BigDecimal(String.valueOf(v));
            if (pct.compareTo(BigDecimal.ZERO) < 0 || pct.compareTo(BigDecimal.valueOf(50)) > 0) {
                throw mal("El descuento debe estar entre 0 y 50 %");
            }
            return pct;
        } catch (NumberFormatException e) {
            throw mal("El descuento no es válido");
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> itemsDe(Map<String, Object> d) {
        Object o = d.get("servicios");
        if (!(o instanceof List<?> l) || l.size() < 2) throw mal("Un combo necesita al menos 2 servicios");
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object x : l) {
            if (!(x instanceof Map<?, ?> m)) throw mal("Servicio no válido");
            items.add((Map<String, Object>) m);
        }
        return items;
    }

    private String nombre(Map<String, Object> d) {
        String n = d.get("nombre") == null ? "" : String.valueOf(d.get("nombre")).trim();
        if (n.isEmpty()) throw mal("El nombre del combo es obligatorio");
        if (n.length() > 120) throw mal("El nombre no puede superar 120 caracteres");
        return n;
    }

    private String descripcion(Map<String, Object> d) {
        String n = d.get("descripcion") == null ? "" : String.valueOf(d.get("descripcion")).trim();
        if (n.length() > 500) throw mal("La descripción no puede superar 500 caracteres");
        return n.isEmpty() ? null : n;
    }

    @Transactional
    public void crear(Map<String, Object> d, Authentication auth) {
        Usuario u = proveedor(auth);
        List<Map<String, Object>> items = itemsDe(d);
        jdbc.update("INSERT INTO combo_proveedor (id_usuario, nombre, descripcion, descuento_pct, activo) VALUES (?, ?, ?, ?, 1)",
                u.getId(), nombre(d), descripcion(d), descuento(d));
        Integer idCombo = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
        for (Map<String, Object> it : items) {
            int idServicio = servicios.crearServicioDeCombo(u, it, idCombo);
            jdbc.update("INSERT INTO combo_servicio (id_combo, id_servicio) VALUES (?, ?)", idCombo, idServicio);
            servicios.fijarFechas(idServicio, d.get("fechas"));
        }
    }

    private void exigirDueno(Integer idCombo, Usuario u) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM combo_proveedor WHERE id_combo = ? AND id_usuario = ?",
                Integer.class, idCombo, u.getId());
        if (n == null || n == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Combo no encontrado");
    }

    @Transactional
    public void actualizar(Integer idCombo, Map<String, Object> d, Authentication auth) {
        Usuario u = proveedor(auth);
        exigirDueno(idCombo, u);
        List<Map<String, Object>> items = itemsDe(d);
        boolean activo = !Boolean.FALSE.equals(d.get("activo"));
        jdbc.update("UPDATE combo_proveedor SET nombre=?, descripcion=?, descuento_pct=?, activo=? WHERE id_combo=?",
                nombre(d), descripcion(d), descuento(d), activo ? 1 : 0, idCombo);

        List<Integer> actuales = jdbc.queryForList(
                "SELECT id_servicio FROM combo_servicio WHERE id_combo = ?", Integer.class, idCombo);
        List<Integer> conservados = new ArrayList<>();
        for (Map<String, Object> it : items) {
            Object idRaw = it.get("idServicio");
            if (idRaw != null && !String.valueOf(idRaw).isBlank()) {
                int id = Integer.parseInt(String.valueOf(idRaw));
                if (!actuales.contains(id)) throw mal("Un servicio no pertenece a este combo");
                Integer propio = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM servicio WHERE id_servicio = ? AND id_combo = ?", Integer.class, id, idCombo);
                if (propio != null && propio > 0) servicios.actualizarServicioDeCombo(u, id, it);
                conservados.add(id);
                servicios.fijarFechas(id, d.get("fechas"));
            } else {
                int nuevo = servicios.crearServicioDeCombo(u, it, idCombo);
                jdbc.update("INSERT INTO combo_servicio (id_combo, id_servicio) VALUES (?, ?)", idCombo, nuevo);
                conservados.add(nuevo);
                servicios.fijarFechas(nuevo, d.get("fechas"));
            }
        }
        for (Integer id : actuales) {
            if (conservados.contains(id)) continue;
            servicios.exigirSinReservasActivas(id);
            jdbc.update("DELETE FROM combo_servicio WHERE id_combo = ? AND id_servicio = ?", idCombo, id);
            jdbc.update("UPDATE servicio SET activo = 0, disponible = 0 WHERE id_servicio = ? AND id_combo = ?", id, idCombo);
        }
    }

    @Transactional
    public void eliminar(Integer idCombo, Authentication auth) {
        Usuario u = proveedor(auth);
        exigirDueno(idCombo, u);
        for (Integer id : jdbc.queryForList("SELECT id_servicio FROM combo_servicio WHERE id_combo = ?", Integer.class, idCombo)) {
            servicios.exigirSinReservasActivas(id);
        }
        jdbc.update("UPDATE servicio SET activo = 0, disponible = 0 WHERE id_combo = ?", idCombo);
        jdbc.update("DELETE FROM combo_proveedor WHERE id_combo = ?", idCombo);
    }
}
