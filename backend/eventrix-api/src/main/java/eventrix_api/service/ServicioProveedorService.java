package eventrix_api.service;

import eventrix_api.model.Usuario;
import eventrix_api.repository.UsuarioRepository;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.TreeSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Categorías, servicios del proveedor, catálogo para clientes y paquetes prediseñados. */
@Service
public class ServicioProveedorService {

    private static final Set<String> COBROS = Set.of("EVENTO", "PERSONA", "HORA");
    private static final String NOMBRE_PROVEEDOR =
            "COALESCE(NULLIF(pp.razon_social,''), pp.nombre_completo, u.nombre)";

    private final JdbcTemplate jdbc;
    private final UsuarioRepository usuarioRepository;

    public ServicioProveedorService(JdbcTemplate jdbc, UsuarioRepository usuarioRepository) {
        this.jdbc = jdbc;
        this.usuarioRepository = usuarioRepository;
    }

    // ---------------- utilidades ----------------

    Usuario usuario(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Debes iniciar sesión");
        }
        return usuarioRepository.findByCorreo(auth.getName()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No se encontró el usuario autenticado"));
    }

    String rol(Usuario u) {
        return u.getRol().getNombre().trim().toUpperCase(Locale.ROOT);
    }

    private ResponseStatusException mal(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }

    private String texto(Map<String, Object> d, String clave, String etiqueta, int max, boolean obligatorio) {
        Object v = d.get(clave);
        String s = v == null ? "" : String.valueOf(v).trim();
        if (obligatorio && s.isEmpty()) throw mal("«" + etiqueta + "» es obligatorio");
        if (s.length() > max) throw mal("«" + etiqueta + "» no puede superar " + max + " caracteres");
        return s.isEmpty() ? null : s;
    }

    private int entero(Object v, String etiqueta) {
        try { return Integer.parseInt(String.valueOf(v)); }
        catch (Exception e) { throw mal("«" + etiqueta + "» no es válido"); }
    }

    private BigDecimal precio(Map<String, Object> d) {
        try {
            BigDecimal p = new BigDecimal(String.valueOf(d.get("precio")));
            if (p.signum() < 0 || p.compareTo(new BigDecimal("999999999")) > 0) throw new NumberFormatException();
            return p;
        } catch (Exception e) {
            throw mal("El precio no es válido");
        }
    }

    private String imagen(Map<String, Object> d) {
        String url = texto(d, "imagenUrl", "Imagen", 500, false);
        if (url != null && !(url.startsWith(ImagenServicioService.RUTA_PUBLICA)
                || url.startsWith("https://") || url.startsWith("http://"))) {
            throw mal("La imagen no es válida. Súbela desde tu computador.");
        }
        return url;
    }

    /** En la categoría «Lugares» la dirección es obligatoria y debe ser una dirección válida. */
    private String ubicacion(Map<String, Object> d, int idTipo) {
        List<String> nombre = jdbc.queryForList("SELECT nombre_tipo FROM tipo_servicio WHERE id_tipo = ?", String.class, idTipo);
        if (!nombre.isEmpty() && nombre.get(0) != null && nombre.get(0).startsWith("Lugares")) {
            Object v = d.get("ubicacion");
            return Validaciones.direccion(v == null ? "" : String.valueOf(v));
        }
        return texto(d, "ubicacion", "Ubicación", 150, false);
    }

    private Integer capacidad(Map<String, Object> d) {
        Object v = d.get("capacidad");
        if (v == null || String.valueOf(v).isBlank()) return null;
        try {
            int c = Integer.parseInt(String.valueOf(v).trim());
            if (c < 1 || c > 1000000) throw new NumberFormatException();
            return c;
        } catch (Exception e) {
            throw mal("La capacidad no es válida");
        }
    }

    private boolean bool(Object v, boolean porDefecto) {
        if (v == null) return porDefecto;
        return Boolean.parseBoolean(String.valueOf(v)) || "1".equals(String.valueOf(v));
    }

    private void exigirProveedorAprobado(Usuario u) {
        if (!"PROVEEDOR".equals(rol(u))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo los proveedores administran servicios");
        }
        Integer ok = jdbc.queryForObject(
                "SELECT COUNT(*) FROM perfil_proveedor WHERE id_usuario=? AND estado_verificacion='APROBADO'",
                Integer.class, u.getId());
        if (ok == null || ok == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Tu perfil de proveedor todavía no está aprobado");
        }
    }

    // ---------------- categorías ----------------

    public List<Map<String, Object>> categorias() {
        return jdbc.queryForList(
                "SELECT id_tipo AS idTipo, nombre_tipo AS nombre, descripcion FROM tipo_servicio ORDER BY id_tipo");
    }

    public List<Integer> misCategorias(Authentication auth) {
        Usuario u = usuario(auth);
        return jdbc.queryForList("SELECT id_tipo FROM proveedor_categoria WHERE id_usuario=? ORDER BY id_tipo",
                Integer.class, u.getId());
    }

    @Transactional
    public void guardarMisCategorias(List<?> ids, Authentication auth) {
        Usuario u = usuario(auth);
        exigirProveedorAprobado(u);
        if (ids == null || ids.isEmpty()) throw mal("Selecciona al menos una categoría");

        List<Integer> validos = new ArrayList<>();
        for (Object o : ids) {
            int id = entero(o, "categoría");
            Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM tipo_servicio WHERE id_tipo=?", Integer.class, id);
            if (n == null || n == 0) throw mal("Una de las categorías no existe");
            validos.add(id);
        }
        jdbc.update("DELETE FROM proveedor_categoria WHERE id_usuario=?", u.getId());
        for (Integer id : validos) {
            jdbc.update("INSERT IGNORE INTO proveedor_categoria (id_usuario, id_tipo) VALUES (?, ?)", u.getId(), id);
        }
    }

    // ---------------- servicios del proveedor ----------------

    public List<Map<String, Object>> listarMios(Authentication auth) {
        Usuario u = usuario(auth);
        String base = """
                SELECT s.id_servicio AS idServicio, s.id_tipo AS idTipo, t.nombre_tipo AS categoria,
                       s.nombre, s.descripcion, s.precio, s.tipo_cobro AS tipoCobro, s.imagen_url AS imagenUrl, s.capacidad, s.ubicacion, s.anticipo_tipo AS anticipoTipo, s.anticipo_valor AS anticipoValor, s.incluye AS incluye,
                       (SELECT MIN(dd.fecha) FROM servicio_disponibilidad dd WHERE dd.id_servicio = s.id_servicio AND dd.fecha >= CURDATE()) AS proximaFecha,
                       (SELECT COUNT(*) FROM servicio_disponibilidad dd WHERE dd.id_servicio = s.id_servicio AND dd.fecha >= CURDATE()) AS fechasDisponibles,
                       s.disponible, s.activo, u.nombre AS proveedor,
                       (SELECT COUNT(*) FROM solicitud_servicio ss WHERE ss.id_servicio = s.id_servicio) AS solicitudes,
                       (SELECT COUNT(*) FROM combo_servicio cs WHERE cs.id_servicio = s.id_servicio) AS enPaquetes
                FROM servicio s
                JOIN tipo_servicio t ON t.id_tipo = s.id_tipo
                JOIN usuario u ON u.id_usuario = s.id_usuario
                """;
        if ("ADMINISTRADOR".equals(rol(u))) {
            return jdbc.queryForList(base + " WHERE s.id_combo IS NULL ORDER BY s.id_servicio DESC");
        }
        exigirRolProveedor(u);
        return jdbc.queryForList(base + " WHERE s.id_usuario = ? AND s.id_combo IS NULL ORDER BY s.id_servicio DESC", u.getId());
    }

    private void exigirRolProveedor(Usuario u) {
        if (!"PROVEEDOR".equals(rol(u))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo los proveedores tienen servicios");
        }
    }

    private void exigirCategoriaDelProveedor(Integer idUsuario, int idTipo) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM proveedor_categoria WHERE id_usuario=? AND id_tipo=?",
                Integer.class, idUsuario, idTipo);
        if (n == null || n == 0) {
            throw mal("Primero activa esa categoría en «Mis categorías»");
        }
    }

    /** Anticipo exigido por el proveedor: porcentaje o valor fijo. */
    private String anticipoTipo(Map<String, Object> d) {
        String t = String.valueOf(d.getOrDefault("anticipoTipo", "PORCENTAJE")).trim().toUpperCase(Locale.ROOT);
        return "PORCENTAJE";
    }

    /** El anticipo es fijo en toda la plataforma (50 %). */
    private BigDecimal anticipoValor(Map<String, Object> d) {
        return new BigDecimal("50.00");
    }
    private String cobro(Map<String, Object> d) {
        String t = String.valueOf(d.getOrDefault("tipoCobro", "EVENTO")).toUpperCase(Locale.ROOT);
        return COBROS.contains(t) ? t : "EVENTO";
    }

    @Transactional
    public void crear(Map<String, Object> d, Authentication auth) {
        Usuario u = usuario(auth);
        exigirProveedorAprobado(u);
        int idTipo = entero(d.get("idTipo"), "categoría");
        exigirCategoriaDelProveedor(u.getId(), idTipo);

        jdbc.update("""
                INSERT INTO servicio (id_usuario, id_tipo, nombre, descripcion, precio, tipo_cobro, imagen_url, capacidad, ubicacion, anticipo_tipo, anticipo_valor, incluye, disponible, activo)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                """,
                u.getId(), idTipo, texto(d, "nombre", "Nombre", 120, true),
                texto(d, "descripcion", "Descripción", 1000, false), precio(d), cobro(d), imagen(d),
                capacidad(d), ubicacion(d, idTipo),
                anticipoTipo(d), anticipoValor(d), texto(d, "incluye", "Qué incluye", 1000, false),
                bool(d.get("disponible"), true) ? 1 : 0);
        Integer nuevo = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
        if (nuevo != null) fijarFechas(nuevo, d.get("fechas"));
    }

    /** Servicio que existe solo dentro de un combo (no sale en el catálogo individual). */
    @Transactional
    public int crearServicioDeCombo(Usuario u, Map<String, Object> d, Integer idCombo) {
        int idTipo = entero(d.get("idTipo"), "categoría");
        exigirCategoriaDelProveedor(u.getId(), idTipo);
        jdbc.update("""
                INSERT INTO servicio (id_usuario, id_tipo, nombre, descripcion, precio, tipo_cobro, imagen_url, capacidad, ubicacion, anticipo_tipo, anticipo_valor, incluye, disponible, activo, id_combo)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, 1, ?)
                """,
                u.getId(), idTipo, texto(d, "nombre", "Nombre del servicio", 120, true),
                texto(d, "descripcion", "Descripción", 1000, false), precio(d), cobro(d), imagen(d),
                capacidad(d), ubicacion(d, idTipo),
                anticipoTipo(d), anticipoValor(d), texto(d, "incluye", "Qué incluye", 1000, false), idCombo);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
    }

    @Transactional
    public void actualizarServicioDeCombo(Usuario u, Integer idServicio, Map<String, Object> d) {
        int idTipo = entero(d.get("idTipo"), "categoría");
        exigirCategoriaDelProveedor(u.getId(), idTipo);
        if (tieneReservasActivas(idServicio)) {
            Map<String, Object> actual = jdbc.queryForMap("SELECT precio, tipo_cobro FROM servicio WHERE id_servicio=?", idServicio);
            if (precio(d).compareTo(new BigDecimal(String.valueOf(actual.get("precio")))) != 0
                    || !String.valueOf(actual.get("tipo_cobro")).equals(cobro(d))) exigirSinReservasActivas(idServicio);
        }
        jdbc.update("""
                UPDATE servicio SET id_tipo=?, nombre=?, descripcion=?, precio=?, tipo_cobro=?, imagen_url=?, capacidad=?, ubicacion=?, incluye=?
                WHERE id_servicio=? AND id_usuario=?
                """,
                idTipo, texto(d, "nombre", "Nombre del servicio", 120, true),
                texto(d, "descripcion", "Descripción", 1000, false), precio(d), cobro(d), imagen(d),
                capacidad(d), ubicacion(d, idTipo),
                texto(d, "incluye", "Qué incluye", 1000, false), idServicio, u.getId());
    }

    private void exigirDueno(Integer idServicio, Usuario u) {
        List<Integer> d = jdbc.queryForList("SELECT id_usuario FROM servicio WHERE id_servicio=?", Integer.class, idServicio);
        if (d.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Servicio no encontrado");
        if (!"ADMINISTRADOR".equals(rol(u)) && !d.get(0).equals(u.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Este servicio no es tuyo");
        }
    }

    @Transactional
    public void actualizar(Integer id, Map<String, Object> d, Authentication auth) {
        Usuario u = usuario(auth);
        exigirDueno(id, u);
        int idTipo = entero(d.get("idTipo"), "categoría");
        List<Integer> dueno = jdbc.queryForList("SELECT id_usuario FROM servicio WHERE id_servicio=?", Integer.class, id);
        exigirCategoriaDelProveedor(dueno.get(0), idTipo);

        if (tieneReservasActivas(id)) {
            Map<String, Object> actual = jdbc.queryForMap("SELECT precio, tipo_cobro FROM servicio WHERE id_servicio=?", id);
            boolean cambiaPrecio = precio(d).compareTo(new BigDecimal(String.valueOf(actual.get("precio")))) != 0
                    || !String.valueOf(actual.get("tipo_cobro")).equals(cobro(d));
            if (cambiaPrecio || !bool(d.get("activo"), true) || !bool(d.get("disponible"), true)) exigirSinReservasActivas(id);
        }

        jdbc.update("""
                UPDATE servicio SET id_tipo=?, nombre=?, descripcion=?, precio=?, tipo_cobro=?, imagen_url=?, capacidad=?, ubicacion=?, anticipo_tipo=?, anticipo_valor=?, incluye=?, disponible=?, activo=?
                WHERE id_servicio=?
                """,
                idTipo, texto(d, "nombre", "Nombre", 120, true), texto(d, "descripcion", "Descripción", 1000, false),
                precio(d), cobro(d), imagen(d), capacidad(d), ubicacion(d, idTipo),
                anticipoTipo(d), anticipoValor(d), texto(d, "incluye", "Qué incluye", 1000, false), bool(d.get("disponible"), true) ? 1 : 0, bool(d.get("activo"), true) ? 1 : 0, id);
        fijarFechas(id, d.get("fechas"));
    }

    // ---------------- disponibilidad por fechas ----------------

    /** Los lugares y espacios necesitan un día antes (montaje) y un día después (desmontaje); los demás servicios, no. */
    public boolean esEspacio(int idServicio) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM servicio s JOIN tipo_servicio t ON t.id_tipo = s.id_tipo
                WHERE s.id_servicio = ? AND (t.nombre_tipo LIKE 'Lugares%' OR t.nombre_tipo LIKE 'Espacios%')
                """, Integer.class, idServicio);
        return n != null && n > 0;
    }

    /**
     * Fechas que el proveedor no puede activar: las de cada reserva aceptada. En lugares y espacios también
     * el día anterior y el posterior; en el resto de servicios, solo ese día.
     */
    public Set<LocalDate> bloqueadas(int idServicio) {
        List<LocalDate> reservadas = jdbc.query("""
                SELECT DISTINCT fecha_servicio FROM solicitud_servicio
                WHERE id_servicio = ? AND estado IN ('CONFIRMADA','EN_EJECUCION')
                """, (rs, i) -> rs.getDate(1).toLocalDate(), idServicio);
        Set<LocalDate> r = new TreeSet<>(reservadas);
        if (esEspacio(idServicio)) {
            for (LocalDate f : reservadas) { r.add(f.minusDays(1)); r.add(f.plusDays(1)); }
        }
        return r;
    }

    /** Reemplaza las fechas futuras activas del servicio. Sin la clave «fechas» no toca nada. */
    @Transactional
    public void fijarFechas(int idServicio, Object fechasRaw) {
        if (!(fechasRaw instanceof List<?> lista)) return;
        Set<LocalDate> bloq = bloqueadas(idServicio);
        LocalDate hoy = LocalDate.now();
        Set<LocalDate> nuevas = new TreeSet<>();
        for (Object o : lista) {
            LocalDate f;
            try { f = LocalDate.parse(String.valueOf(o)); }
            catch (Exception e) { throw mal("Hay una fecha de disponibilidad no válida"); }
            if (f.isBefore(hoy)) continue;
            if (bloq.contains(f)) {
                throw mal("No puedes activar el " + f + ": ya aceptaste una solicitud para ese día. Solo se libera si se aprueba una cancelación.");
            }
            nuevas.add(f);
        }
        if (nuevas.size() > 800) throw mal("Activa un máximo de 800 fechas.");
        jdbc.update("DELETE FROM servicio_disponibilidad WHERE id_servicio = ? AND fecha >= CURDATE()", idServicio);
        for (LocalDate f : nuevas) {
            jdbc.update("INSERT INTO servicio_disponibilidad (id_servicio, fecha) VALUES (?, ?)", idServicio, java.sql.Date.valueOf(f));
        }
    }

    /** Fechas activas (futuras) y bloqueadas de un servicio. */
    public Map<String, Object> disponibilidad(int idServicio) {
        List<String> habilitadas = jdbc.query(
                "SELECT fecha FROM servicio_disponibilidad WHERE id_servicio = ? AND fecha >= CURDATE() ORDER BY fecha",
                (rs, i) -> rs.getDate(1).toLocalDate().toString(), idServicio);
        LocalDate hoy = LocalDate.now();
        List<String> bloqueadas = new ArrayList<>();
        for (LocalDate f : bloqueadas(idServicio)) if (!f.isBefore(hoy)) bloqueadas.add(f.toString());
        Map<String, Object> r = new java.util.LinkedHashMap<>();
        r.put("habilitadas", habilitadas);
        r.put("bloqueadas", bloqueadas);
        return r;
    }

    /** Lanza un error claro si el servicio no se puede contratar en esa fecha. */
    public void exigirDisponible(int idServicio, String nombre, LocalDate fecha) {
        if (bloqueadas(idServicio).contains(fecha)) {
            throw mal("«" + nombre + "» no está libre el " + fecha + ": ya tiene una reserva confirmada que lo ocupa (los espacios también reservan el día anterior y el posterior para montaje y desmontaje). Elige otra fecha u otro proveedor.");
        }
        Integer activa = jdbc.queryForObject(
                "SELECT COUNT(*) FROM servicio_disponibilidad WHERE id_servicio = ? AND fecha = ?",
                Integer.class, idServicio, java.sql.Date.valueOf(fecha));
        if (activa == null || activa == 0) {
            throw mal("«" + nombre + "» no está disponible el " + fecha + ". El proveedor no ha habilitado esa fecha.");
        }
    }

    /** Al aceptar una solicitud el servicio deja de estar activo ese día (y, si es un espacio, el anterior y el posterior). */
    public void bloquearAlConfirmar(int idServicio, LocalDate fecha) {
        int holgura = esEspacio(idServicio) ? 1 : 0;
        jdbc.update("DELETE FROM servicio_disponibilidad WHERE id_servicio = ? AND fecha BETWEEN ? AND ?",
                idServicio, java.sql.Date.valueOf(fecha.minusDays(holgura)), java.sql.Date.valueOf(fecha.plusDays(holgura)));
    }

    /** Un servicio con reservas aceptadas o en ejecución no se puede desactivar ni cambiar de precio. */
    public boolean tieneReservasActivas(int idServicio) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM solicitud_servicio WHERE id_servicio = ? AND estado IN ('CONFIRMADA','EN_EJECUCION')",
                Integer.class, idServicio);
        return n != null && n > 0;
    }

    public void exigirSinReservasActivas(int idServicio) {
        if (tieneReservasActivas(idServicio)) {
            throw mal("Este servicio tiene reservas aceptadas. No puedes desactivarlo ni cambiar su precio hasta que se resuelvan o se apruebe una cancelación.");
        }
    }

    /**
     * Eliminar de verdad: solo si el servicio no tiene nada vinculado (ninguna solicitud, aceptada o no,
     * y no forma parte de un paquete). Si ya tiene historial, solo se puede desactivar.
     */
    @Transactional
    public void eliminar(Integer id, Authentication auth) {
        Usuario u = usuario(auth);
        exigirDueno(id, u);
        Integer sol = jdbc.queryForObject("SELECT COUNT(*) FROM solicitud_servicio WHERE id_servicio = ?", Integer.class, id);
        if (sol != null && sol > 0) {
            throw mal("Este servicio ya tiene solicitudes asociadas, por eso no se puede eliminar. Puedes desactivarlo.");
        }
        Integer paq = jdbc.queryForObject("SELECT COUNT(*) FROM combo_servicio WHERE id_servicio = ?", Integer.class, id);
        if (paq != null && paq > 0) {
            throw mal("Este servicio forma parte de un paquete. Quítalo del paquete antes de eliminarlo.");
        }
        jdbc.update("DELETE FROM servicio WHERE id_servicio = ? AND id_combo IS NULL", id);
    }

    /** Desactivar (con historial no se borra, para conservar las solicitudes). */
    @Transactional
    public void desactivar(Integer id, Authentication auth) {
        Usuario u = usuario(auth);
        exigirDueno(id, u);
        exigirSinReservasActivas(id);
        jdbc.update("UPDATE servicio SET activo=0 WHERE id_servicio=?", id);
    }

    // ---------------- catálogo para el cliente ----------------

    public List<Map<String, Object>> catalogo(Integer idTipo, String q, String orden, Integer idCiudad, Integer idDepartamento) {
        StringBuilder sql = new StringBuilder("""
                SELECT s.id_servicio AS idServicio, s.id_tipo AS idTipo, t.nombre_tipo AS categoria,
                       s.nombre, s.descripcion, s.precio, s.tipo_cobro AS tipoCobro, s.imagen_url AS imagenUrl, s.capacidad, s.ubicacion, s.anticipo_tipo AS anticipoTipo, s.anticipo_valor AS anticipoValor, s.incluye AS incluye,
                       (SELECT MIN(dd.fecha) FROM servicio_disponibilidad dd WHERE dd.id_servicio = s.id_servicio AND dd.fecha >= CURDATE()) AS proximaFecha,
                       (SELECT COUNT(*) FROM servicio_disponibilidad dd WHERE dd.id_servicio = s.id_servicio AND dd.fecha >= CURDATE()) AS fechasDisponibles,
                       s.id_usuario AS idProveedor, %s AS proveedor,
                       ci.id_ciudad AS idCiudad, ci.nombre_ciudad AS ciudad, de.nombre_departamento AS departamento,
                       (SELECT ROUND(AVG(x.calificacion),1) FROM solicitud_servicio x
                          JOIN servicio sx ON sx.id_servicio = x.id_servicio
                         WHERE sx.id_usuario = s.id_usuario AND x.calificacion IS NOT NULL) AS calificacion,
                       (SELECT COUNT(x.calificacion) FROM solicitud_servicio x
                          JOIN servicio sx ON sx.id_servicio = x.id_servicio
                         WHERE sx.id_usuario = s.id_usuario AND x.calificacion IS NOT NULL) AS resenas
                FROM servicio s
                JOIN tipo_servicio t ON t.id_tipo = s.id_tipo
                JOIN usuario u ON u.id_usuario = s.id_usuario
                LEFT JOIN ciudad ci ON ci.id_ciudad = u.id_ciudad
                LEFT JOIN departamento de ON de.id_departamento = ci.id_departamento
                JOIN perfil_proveedor pp ON pp.id_usuario = s.id_usuario
                WHERE s.activo = 1 AND s.disponible = 1 AND u.estado = 1
                  AND s.id_combo IS NULL
                  AND pp.estado_verificacion = 'APROBADO'
                """.formatted(NOMBRE_PROVEEDOR));
        List<Object> args = new ArrayList<>();

        if (idTipo != null) {
            sql.append(" AND s.id_tipo = ?");
            args.add(idTipo);
        }
        if (idCiudad != null) {
            sql.append(" AND u.id_ciudad = ?");
            args.add(idCiudad);
        } else if (idDepartamento != null) {
            sql.append(" AND ci.id_departamento = ?");
            args.add(idDepartamento);
        }
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim().replace("%", "").replace("_", "") + "%";
            sql.append(" AND (s.nombre LIKE ? OR s.descripcion LIKE ? OR ").append(NOMBRE_PROVEEDOR).append(" LIKE ?)");
            args.add(like); args.add(like); args.add(like);
        }
        sql.append("calificacion".equals(orden) ? " ORDER BY calificacion IS NULL, calificacion DESC, s.precio"
                : "precio_desc".equals(orden) ? " ORDER BY s.precio DESC"
                : " ORDER BY s.precio ASC");

        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    // ---------------- paquetes prediseñados ----------------

    public List<Map<String, Object>> plantillas(boolean soloActivas) {
        List<Map<String, Object>> lista = jdbc.queryForList(
                "SELECT id_plantilla AS idPlantilla, nombre, tipo_evento AS tipoEvento, descripcion, activo FROM paquete_plantilla"
                        + (soloActivas ? " WHERE activo = 1" : "") + " ORDER BY nombre");
        List<Map<String, Object>> salida = new ArrayList<>();
        for (Map<String, Object> p : lista) {
            Map<String, Object> copia = new java.util.LinkedHashMap<>(p);
            copia.put("items", jdbc.queryForList("""
                    SELECT i.id_tipo AS idTipo, t.nombre_tipo AS categoria, i.obligatorio
                    FROM paquete_plantilla_item i JOIN tipo_servicio t ON t.id_tipo = i.id_tipo
                    WHERE i.id_plantilla = ? ORDER BY i.obligatorio DESC, t.id_tipo
                    """, p.get("idPlantilla")));
            salida.add(copia);
        }
        return salida;
    }

    private void exigirAdmin(Usuario u) {
        if (!"ADMINISTRADOR".equals(rol(u))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo el administrador gestiona los paquetes");
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> items(Map<String, Object> d) {
        Object o = d.get("items");
        if (!(o instanceof List<?> l) || l.isEmpty()) throw mal("El paquete debe tener al menos un servicio");
        return (List<Map<String, Object>>) l;
    }

    private void guardarItems(int idPlantilla, List<Map<String, Object>> items) {
        jdbc.update("DELETE FROM paquete_plantilla_item WHERE id_plantilla=?", idPlantilla);
        for (Map<String, Object> it : items) {
            int idTipo = entero(it.get("idTipo"), "categoría");
            Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM tipo_servicio WHERE id_tipo=?", Integer.class, idTipo);
            if (n == null || n == 0) throw mal("Una categoría del paquete no existe");
            jdbc.update("INSERT IGNORE INTO paquete_plantilla_item (id_plantilla, id_tipo, obligatorio) VALUES (?, ?, ?)",
                    idPlantilla, idTipo, bool(it.get("obligatorio"), false) ? 1 : 0);
        }
    }

    @Transactional
    public void crearPlantilla(Map<String, Object> d, Authentication auth) {
        exigirAdmin(usuario(auth));
        List<Map<String, Object>> items = items(d);
        jdbc.update("INSERT INTO paquete_plantilla (nombre, tipo_evento, descripcion, activo) VALUES (?, ?, ?, 1)",
                texto(d, "nombre", "Nombre", 120, true), texto(d, "tipoEvento", "Tipo de evento", 60, false),
                texto(d, "descripcion", "Descripción", 500, false));
        Integer id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
        guardarItems(id, items);
    }

    @Transactional
    public void actualizarPlantilla(Integer id, Map<String, Object> d, Authentication auth) {
        exigirAdmin(usuario(auth));
        List<Map<String, Object>> items = items(d);
        jdbc.update("UPDATE paquete_plantilla SET nombre=?, tipo_evento=?, descripcion=?, activo=? WHERE id_plantilla=?",
                texto(d, "nombre", "Nombre", 120, true), texto(d, "tipoEvento", "Tipo de evento", 60, false),
                texto(d, "descripcion", "Descripción", 500, false), bool(d.get("activo"), true) ? 1 : 0, id);
        guardarItems(id, items);
    }

    @Transactional
    public void eliminarPlantilla(Integer id, Authentication auth) {
        exigirAdmin(usuario(auth));
        jdbc.update("DELETE FROM paquete_plantilla WHERE id_plantilla=?", id);
    }
}
