package eventrix_api.service;

import eventrix_api.model.Usuario;
import eventrix_api.pasarela.PasarelaPago;
import eventrix_api.pasarela.PasarelaPago.CuentaConectada;
import eventrix_api.pasarela.PasarelaPago.EventoPasarela;
import eventrix_api.pasarela.PasarelaPago.PasarelaException;
import eventrix_api.pasarela.PasarelaPago.SesionPago;
import eventrix_api.pasarela.PasarelaPago.SolicitudPago;
import eventrix_api.pasarela.PasarelaPago.SolicitudGrupo;
import eventrix_api.pasarela.PasarelaPago.LineaGrupo;
import eventrix_api.pasarela.PasarelaPago.TransferenciaProveedor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.*;

/**
 * Pagos electronicos (Stripe Connect en modo de prueba).
 * Flujo: el cliente paga con tarjeta -> Stripe retiene la comision de EVENTRIX (porcentaje configurable, 10 % por defecto) y envia el resto
 * a la cuenta Express del proveedor -> el webhook confirma el pago, actualiza reserva, anticipo,
 * liquidacion, facturas y notificaciones. Todo queda registrado en MySQL.
 */
@Service
public class PagosService {

    static final BigDecimal COMISION = eventrix_api.config.Comision.TASA;

    private final JdbcTemplate jdbc;
    private final ServicioProveedorService usuarios;
    private final FacturaService facturas;
    private final ReservaPrivadaService privada;
    private final NotificacionService notificaciones;
    private final MovimientoService movimientos;
    private final List<PasarelaPago> pasarelas;

    @Value("${eventrix.pasarela:stripe}") private String nombrePasarela;
    @Value("${stripe.currency:usd}") private String moneda;
    @Value("${stripe.cop-por-unidad:4000}") private BigDecimal copPorUnidad;
    @Value("${stripe.minutos-vigencia:31}") private int minutosVigencia;

    public PagosService(JdbcTemplate jdbc, ServicioProveedorService usuarios, FacturaService facturas,
                        ReservaPrivadaService privada, NotificacionService notificaciones,
                        MovimientoService movimientos, List<PasarelaPago> pasarelas) {
        this.jdbc = jdbc; this.usuarios = usuarios; this.facturas = facturas;
        this.privada = privada; this.notificaciones = notificaciones; this.movimientos = movimientos;
        this.pasarelas = pasarelas;
    }

    // ------------------------------------------------------------------ utilidades
    private ResponseStatusException error(HttpStatus s, String m) { return new ResponseStatusException(s, m); }

    private PasarelaPago pasarela() {
        return pasarelas.stream().filter(p -> p.nombre().equalsIgnoreCase(nombrePasarela)).findFirst()
                .orElseThrow(() -> error(HttpStatus.SERVICE_UNAVAILABLE, "La pasarela de pagos '" + nombrePasarela + "' no está disponible."));
    }

    private <T> T conPasarela(java.util.function.Supplier<T> accion) {
        try { return accion.get(); }
        catch (PasarelaException e) { throw error(HttpStatus.valueOf(e.estado()), e.getMessage()); }
    }

    private Usuario actual(Authentication a) {
        if (a == null) throw error(HttpStatus.UNAUTHORIZED, "Inicia sesión.");
        return usuarios.usuario(a);
    }

    private String rol(Usuario u) { return usuarios.rol(u); }

    private void exigirRol(Usuario u, String rol) {
        if (!rol.equalsIgnoreCase(rol(u))) throw error(HttpStatus.FORBIDDEN, "No tienes permiso para esta operación.");
    }

    private Map<String, Object> solicitud(int id) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT sl.id_solicitud, sl.estado, sl.cantidad*sl.precio_unitario subtotal,
                       e.id_usuario id_cliente, s.id_usuario id_proveedor, s.nombre servicio, uc.correo correo_cliente
                FROM solicitud_servicio sl JOIN servicio s ON s.id_servicio=sl.id_servicio
                JOIN evento e ON e.id_evento=sl.id_evento JOIN usuario uc ON uc.id_usuario=e.id_usuario
                WHERE sl.id_solicitud=?
                """, id);
        if (rows.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Reserva no encontrada.");
        return rows.get(0);
    }

    private void acceso(Map<String, Object> s, Usuario u, boolean soloCliente) {
        if ("ADMINISTRADOR".equalsIgnoreCase(rol(u))) return;
        boolean cliente = Objects.equals(((Number) s.get("id_cliente")).intValue(), u.getId());
        boolean proveedor = Objects.equals(((Number) s.get("id_proveedor")).intValue(), u.getId());
        if (soloCliente ? !cliente : !(cliente || proveedor))
            throw error(HttpStatus.FORBIDDEN, "No tienes acceso a esta reserva.");
    }

    private static BigDecimal cero(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }

    private BigDecimal pagado(int id) {
        return cero(jdbc.queryForObject("SELECT COALESCE(SUM(monto),0) FROM pago_servicio WHERE id_solicitud=? AND estado='CONFIRMADO'", BigDecimal.class, id));
    }

    private BigDecimal enProceso(int id) {
        return cero(jdbc.queryForObject("SELECT COALESCE(SUM(monto),0) FROM pago_servicio WHERE id_solicitud=? AND estado='PENDIENTE' AND (expira_en IS NULL OR expira_en > NOW())", BigDecimal.class, id));
    }

    private void avisar(Integer idUsuario, String titulo, String mensaje, String tipo, Integer refId) {
        try { notificaciones.crear(idUsuario, titulo, mensaje, tipo, refId, "SERVICIO"); }
        catch (Exception e) { System.err.println("No se pudo crear la notificación: " + e.getMessage()); }
    }

    /** Los pagos que nunca se completaron se cierran solos al vencer su sesion. */
    private void limpiarExpirados() {
        jdbc.update("""
                UPDATE pago_servicio SET estado='RECHAZADO', observacion='Sesión de pago expirada', fecha_confirmacion=NOW()
                WHERE estado='PENDIENTE' AND metodo_pago='STRIPE' AND expira_en IS NOT NULL AND expira_en < DATE_SUB(NOW(), INTERVAL 2 MINUTE)
                """);
    }

    // ------------------------------------------------------------------ estado de la pasarela
    public Map<String, Object> estadoPasarela() {
        PasarelaPago p = pasarela();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("pasarela", p.nombre());
        r.put("configurada", p.configurada());
        r.put("modoPrueba", p.modoPrueba());
        r.put("moneda", moneda.toUpperCase(Locale.ROOT));
        r.put("copPorUnidad", copPorUnidad);
        r.put("transferenciaDisponible", moneda.equalsIgnoreCase("usd"));
        r.put("comisionPorcentaje", new BigDecimal(eventrix_api.config.Comision.TEXTO));
        r.put("anticipoPorcentaje", eventrix_api.config.Anticipo.PORCENTAJE);
        return r;
    }

    // ------------------------------------------------------------------ cuentas Express de proveedores
    private Optional<Map<String, Object>> cuentaDe(int idUsuario) {
        List<Map<String, Object>> r = jdbc.queryForList("SELECT * FROM proveedor_stripe WHERE id_usuario=?", idUsuario);
        return r.isEmpty() ? Optional.empty() : Optional.of(r.get(0));
    }

    private void guardarEstadoCuenta(int idUsuario, CuentaConectada c) {
        jdbc.update("UPDATE proveedor_stripe SET cobros_habilitados=?, pagos_habilitados=?, datos_enviados=? WHERE id_usuario=?",
                c.cobrosHabilitados() ? 1 : 0, c.pagosHabilitados() ? 1 : 0, c.datosEnviados() ? 1 : 0, idUsuario);
    }

    private Map<String, Object> vistaCuenta(Optional<Map<String, Object>> c) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("vinculada", c.isPresent());
        r.put("cobrosHabilitados", c.map(x -> activo(x.get("cobros_habilitados"))).orElse(false));
        r.put("pagosHabilitados", c.map(x -> activo(x.get("pagos_habilitados"))).orElse(false));
        r.put("datosEnviados", c.map(x -> activo(x.get("datos_enviados"))).orElse(false));
        String id = c.map(x -> String.valueOf(x.get("stripe_account_id"))).orElse("");
        r.put("cuenta", id.length() > 8 ? id.substring(0, 5) + "…" + id.substring(id.length() - 4) : id);
        return r;
    }

    /** Estado de la cuenta del proveedor autenticado (se refresca desde la pasarela). */
    @Transactional
    public Map<String, Object> miCuenta(Authentication a) {
        Usuario u = actual(a);
        exigirRol(u, "PROVEEDOR");
        Optional<Map<String, Object>> c = cuentaDe(u.getId());
        if (c.isPresent() && pasarela().configurada()) {
            try { guardarEstadoCuenta(u.getId(), pasarela().consultarCuenta((String) c.get().get("stripe_account_id"))); c = cuentaDe(u.getId()); }
            catch (PasarelaException e) { System.err.println("No se pudo refrescar la cuenta: " + e.getMessage()); }
        }
        return vistaCuenta(c);
    }

    /** Crea (si hace falta) la cuenta Express del proveedor y devuelve el enlace para completar su registro. */
    @Transactional
    public Map<String, Object> iniciarVinculacion(Authentication a) {
        Usuario u = actual(a);
        exigirRol(u, "PROVEEDOR");
        PasarelaPago p = pasarela();
        Optional<Map<String, Object>> c = cuentaDe(u.getId());
        String idCuenta;
        if (c.isPresent()) {
            idCuenta = (String) c.get().get("stripe_account_id");
        } else {
            CuentaConectada nueva = conPasarela(() -> p.crearCuentaProveedor(u.getId(), u.getCorreo()));
            jdbc.update("INSERT INTO proveedor_stripe(id_usuario, stripe_account_id) VALUES(?,?)", u.getId(), nueva.id());
            guardarEstadoCuenta(u.getId(), nueva);
            movimientos.registrar("CUENTA_PROVEEDOR", null, null, null, u.getId(), null, null, "Cuenta Express creada en la pasarela.", u.getId());
            idCuenta = nueva.id();
        }
        String url = conPasarela(() -> p.enlaceVinculacion(idCuenta));
        return Map.of("url", url);
    }

    // ------------------------------------------------------------------ pagos del cliente
    @Transactional
    public Map<String, Object> listar(int idSolicitud, Authentication a) {
        Map<String, Object> s = solicitud(idSolicitud);
        acceso(s, actual(a), false);
        limpiarExpirados();
        List<Map<String, Object>> pagos = jdbc.queryForList("""
                SELECT id_pago_servicio idPago, monto, metodo_pago metodoPago, medio_pago medio, estado, observacion,
                       fecha_creacion fechaCreacion, fecha_confirmacion fechaConfirmacion
                FROM pago_servicio WHERE id_solicitud=? ORDER BY id_pago_servicio DESC
                """, idSolicitud);
        BigDecimal total = (BigDecimal) s.get("subtotal"), ok = pagado(idSolicitud), proceso = enProceso(idSolicitud);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("pagos", pagos);
        r.put("total", total);
        r.put("pagado", ok);
        r.put("enProceso", proceso);
        r.put("saldo", total.subtract(ok).subtract(proceso).max(BigDecimal.ZERO));
        BigDecimal siguiente = proceso.signum() > 0 ? BigDecimal.ZERO : siguientePago(total, ok);
        r.put("siguientePago", siguiente);
        r.put("etapa", ok.signum() > 0 ? "SALDO" : "ANTICIPO");
        r.put("anticipoPorcentaje", eventrix_api.config.Anticipo.PORCENTAJE);
        r.put("estadoReserva", s.get("estado"));
        // Datos para que la pantalla explique por que (aun) no se puede pagar.
        Optional<Map<String, Object>> cta = cuentaDe(((Number) s.get("id_proveedor")).intValue());
        r.put("proveedorVinculado", cta.isPresent());
        r.put("proveedorListo", cta.map(x -> activo(x.get("cobros_habilitados"))).orElse(false));
        r.put("minimoPago", moneda.equalsIgnoreCase("cop") ? BigDecimal.ZERO : copPorUnidad.multiply(new BigDecimal("0.5")));
        return r;
    }

    /** Monto exacto del siguiente pago: anticipo si no hay nada pagado; si no, el saldo restante. */
    /** Las columnas TINYINT(1) de MySQL llegan como Boolean; otras bases las devuelven como número. */
    static boolean activo(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() == 1;
        return "1".equals(String.valueOf(v)) || "true".equalsIgnoreCase(String.valueOf(v));
    }

    /**
     * Descuento acumulado al proveedor sobre lo pagado. En total es siempre el 10 % del valor del servicio (la pasarela
     * va incluida): el anticipo descuenta el 10 % menos el costo estimado de la pasarela en el segundo pago, y el
     * segundo pago descuenta solo ese costo de la pasarela.
     */
    public static BigDecimal comisionAcumulada(BigDecimal valorTotal, BigDecimal pagado) {
        BigDecimal c = valorTotal.multiply(COMISION).setScale(2, RoundingMode.HALF_UP);
        BigDecimal pg = pagado.max(BigDecimal.ZERO);
        if (pg.signum() == 0 || c.signum() == 0) return BigDecimal.ZERO;
        BigDecimal anticipo = valorTotal.multiply(eventrix_api.config.Anticipo.TASA).setScale(2, RoundingMode.HALF_UP);
        BigDecimal restante = valorTotal.subtract(anticipo);
        BigDecimal pasarela2 = restante.signum() <= 0 ? BigDecimal.ZERO
                : restante.multiply(eventrix_api.config.Comision.PASARELA_TASA).add(eventrix_api.config.Comision.PASARELA_FIJO).setScale(2, RoundingMode.HALF_UP).min(c);
        BigDecimal primero = c.subtract(pasarela2);
        if (pg.compareTo(valorTotal) >= 0) return c;
        if (pg.compareTo(anticipo) <= 0) return primero.min(pg);
        return primero.add(pasarela2.multiply(pg.subtract(anticipo)).divide(restante, 2, RoundingMode.HALF_UP));
    }

    /** Descuento de un pago: diferencia entre lo acumulado después y antes de ese pago. */
    public static BigDecimal comisionDelPago(BigDecimal valorTotal, BigDecimal yaPagado, BigDecimal monto) {
        return comisionAcumulada(valorTotal, yaPagado.add(monto)).subtract(comisionAcumulada(valorTotal, yaPagado));
    }

    static BigDecimal siguientePago(BigDecimal subtotal, BigDecimal yaPagado) {
        BigDecimal restante = subtotal.subtract(yaPagado).max(BigDecimal.ZERO);
        if (yaPagado.signum() > 0) return restante;
        BigDecimal anticipo = subtotal.multiply(eventrix_api.config.Anticipo.TASA).setScale(2, RoundingMode.HALF_UP);
        return anticipo.min(restante);
    }

    @Transactional
    public Map<String, Object> crearCheckout(int idSolicitud, Object montoCrudo, Object medioCrudo, Authentication a) {
        Usuario u = actual(a);
        Map<String, Object> s = solicitud(idSolicitud);
        acceso(s, u, true);
        if (!"CLIENTE".equalsIgnoreCase(rol(u))) throw error(HttpStatus.FORBIDDEN, "Solo el cliente de la reserva puede pagarla.");
        if (!Set.of("CONFIRMADA", "EN_EJECUCION", "FINALIZADA").contains(String.valueOf(s.get("estado"))))
            throw error(HttpStatus.CONFLICT, "Puedes pagar cuando el proveedor confirme el servicio.");
        limpiarExpirados();

        // Dos pagos exactos: primero el anticipo (EVENTRIX_ANTICIPO_PCT, 50 % por defecto) y despues lo que resta.
        // El cliente no elige el monto: el backend lo calcula.
        BigDecimal subtotal = (BigDecimal) s.get("subtotal");
        BigDecimal yaPagado = pagado(idSolicitud);
        if (enProceso(idSolicitud).signum() > 0) throw error(HttpStatus.CONFLICT, "Ya tienes un pago en proceso para esta reserva. Termínalo o espera a que expire.");
        BigDecimal monto = siguientePago(subtotal, yaPagado);
        if (monto.signum() <= 0) throw error(HttpStatus.CONFLICT, "Esta reserva ya está pagada por completo.");

        int idProveedor = ((Number) s.get("id_proveedor")).intValue();
        PasarelaPago p = pasarela();
        Map<String, Object> cuenta = cuentaDe(idProveedor).orElseThrow(() ->
                error(HttpStatus.CONFLICT, "El proveedor aún no vinculó su cuenta de pagos. Inténtalo más tarde."));
        if (!activo(cuenta.get("cobros_habilitados"))) {
            CuentaConectada c = conPasarela(() -> p.consultarCuenta((String) cuenta.get("stripe_account_id")));
            guardarEstadoCuenta(idProveedor, c);
            if (!c.cobrosHabilitados()) throw error(HttpStatus.CONFLICT, "El proveedor aún no terminó el registro de su cuenta de pagos.");
        }

        final String medio = "TRANSFERENCIA".equalsIgnoreCase(String.valueOf(medioCrudo)) ? "TRANSFERENCIA" : "TARJETA";
        if ("TRANSFERENCIA".equals(medio) && !moneda.equalsIgnoreCase("usd"))
            throw error(HttpStatus.BAD_REQUEST, "La transferencia bancaria (ACH) solo está disponible cuando la pasarela cobra en dólares (USD).");
        BigDecimal tasa = moneda.equalsIgnoreCase("cop") ? BigDecimal.ONE : copPorUnidad;
        long menor = PasarelaPago.aMenorUnidad(monto, tasa);
        if (menor < 50) throw error(HttpStatus.BAD_REQUEST, "El monto es menor al mínimo que acepta la pasarela (equivale a menos de 0,50 " + moneda.toUpperCase(Locale.ROOT) + ").");
        BigDecimal comisionPago = comisionDelPago(subtotal, yaPagado, monto);
        long comisionMenor = comisionPago.signum() == 0 ? 0L
                : comisionPago.multiply(new BigDecimal(menor)).divide(monto, 0, RoundingMode.HALF_UP).longValueExact();

        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(c -> {
            PreparedStatement ps = c.prepareStatement("""
                    INSERT INTO pago_servicio(id_solicitud,monto,metodo_pago,pasarela,estado,moneda,monto_pasarela,expira_en,medio_pago)
                    VALUES(?,?,'STRIPE',?,'PENDIENTE',?,?,DATE_ADD(NOW(), INTERVAL ? MINUTE),?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, idSolicitud); ps.setBigDecimal(2, monto); ps.setString(3, p.nombre().toUpperCase(Locale.ROOT));
            ps.setString(4, moneda.toLowerCase(Locale.ROOT)); ps.setLong(5, menor); ps.setInt(6, minutosVigencia); ps.setString(7, medio);
            return ps;
        }, kh);
        int idPago = kh.getKey().intValue();

        SesionPago sesion = conPasarela(() -> p.crearSesionPago(new SolicitudPago(idPago, idSolicitud,
                "EVENTRIX · " + s.get("servicio") + " (reserva #" + idSolicitud + ")", (String) s.get("correo_cliente"),
                menor, moneda.toLowerCase(Locale.ROOT), comisionMenor, (String) cuenta.get("stripe_account_id"), minutosVigencia, medio)));
        jdbc.update("UPDATE pago_servicio SET stripe_session_id=?, referencia=? WHERE id_pago_servicio=?", sesion.id(), sesion.id(), idPago);
        movimientos.registrar("PAGO_INICIADO", idSolicitud, idPago, null, idProveedor, u.getId(), monto, ("TRANSFERENCIA".equals(medio) ? "Pago por transferencia bancaria (ACH) iniciado." : "Pago con tarjeta iniciado."), u.getId());

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("idPago", idPago);
        r.put("url", sesion.url());
        return r;
    }

    // ------------------------------------------------------------------ pago grupal
    private record LineaPago(int idSolicitud, String servicio, int idProveedor, String cuenta,
                             BigDecimal monto, long menor, long comisionMenor) { }

    /** Servicios de un evento del cliente con el monto exacto de su siguiente pago, para elegir cuales pagar juntos. */
    public Map<String, Object> pendientesDeEvento(int idEvento, Authentication a) {
        Usuario u = actual(a);
        exigirRol(u, "CLIENTE");
        limpiarExpirados();
        Integer duenio = jdbc.query("SELECT id_usuario FROM evento WHERE id_evento=?", rs -> rs.next() ? rs.getInt(1) : null, idEvento);
        if (duenio == null) throw error(HttpStatus.NOT_FOUND, "Evento no encontrado.");
        if (!Objects.equals(duenio, u.getId())) throw error(HttpStatus.FORBIDDEN, "No tienes acceso a este evento.");
        List<Map<String, Object>> filas = jdbc.queryForList("""
                SELECT sl.id_solicitud, sl.estado, sl.cantidad*sl.precio_unitario subtotal, s.nombre servicio, s.id_usuario id_proveedor, up.nombre proveedor
                FROM solicitud_servicio sl JOIN servicio s ON s.id_servicio=sl.id_servicio JOIN usuario up ON up.id_usuario=s.id_usuario
                WHERE sl.id_evento=? AND sl.estado IN ('CONFIRMADA','EN_EJECUCION','FINALIZADA') ORDER BY sl.id_solicitud
                """, idEvento);
        List<Map<String, Object>> items = new ArrayList<>();
        BigDecimal totalEvento = BigDecimal.ZERO, pagadoEvento = BigDecimal.ZERO;
        for (Map<String, Object> f : filas) {
            int id = ((Number) f.get("id_solicitud")).intValue();
            BigDecimal subtotal = (BigDecimal) f.get("subtotal"), ok = pagado(id);
            int idProv = ((Number) f.get("id_proveedor")).intValue();
            totalEvento = totalEvento.add(subtotal); pagadoEvento = pagadoEvento.add(ok);
            BigDecimal siguiente = siguientePago(subtotal, ok);
            String motivo = null;
            if (siguiente.signum() <= 0) motivo = "Pagado por completo";
            else if (enProceso(id).signum() > 0) motivo = "Pago en proceso";
            else if (!cuentaDe(idProv).map(x -> activo(x.get("cobros_habilitados"))).orElse(false)) motivo = "El proveedor aún no activó su cuenta de pagos";
            Map<String, Object> it = new LinkedHashMap<>();
            it.put("idSolicitud", id); it.put("servicio", f.get("servicio")); it.put("proveedor", f.get("proveedor"));
            it.put("estado", f.get("estado")); it.put("subtotal", subtotal); it.put("pagado", ok);
            it.put("saldo", subtotal.subtract(ok).max(BigDecimal.ZERO));
            it.put("siguientePago", siguiente.max(BigDecimal.ZERO));
            it.put("etapa", ok.signum() > 0 ? "SALDO" : "ANTICIPO");
            it.put("puedePagar", motivo == null); it.put("motivo", motivo);
            items.add(it);
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        r.put("totalEvento", totalEvento); r.put("pagadoEvento", pagadoEvento);
        r.put("anticipoPorcentaje", eventrix_api.config.Anticipo.PORCENTAJE);
        return r;
    }

    /**
     * Un solo cobro por varios servicios del cliente. EVENTRIX recibe el total y, al confirmarse, transfiere a cada
     * proveedor su parte menos la comision (que se cobra una sola vez por servicio, en su primer pago).
     */
    @Transactional
    public Map<String, Object> crearCheckoutGrupo(List<?> idsCrudos, Object medioCrudo, Authentication a) {
        Usuario u = actual(a);
        exigirRol(u, "CLIENTE");
        if (idsCrudos == null || idsCrudos.isEmpty()) throw error(HttpStatus.BAD_REQUEST, "Elige al menos un servicio para pagar.");
        if (idsCrudos.size() > 30) throw error(HttpStatus.BAD_REQUEST, "Puedes pagar hasta 30 servicios a la vez.");
        LinkedHashSet<Integer> ids = new LinkedHashSet<>();
        for (Object o : idsCrudos) {
            String t = String.valueOf(o).trim();
            if (!t.matches("\\d{1,9}")) throw error(HttpStatus.BAD_REQUEST, "La selección de servicios no es válida.");
            ids.add(Integer.valueOf(t));
        }
        limpiarExpirados();
        PasarelaPago p = pasarela();
        final String medio = "TRANSFERENCIA".equalsIgnoreCase(String.valueOf(medioCrudo)) ? "TRANSFERENCIA" : "TARJETA";
        if ("TRANSFERENCIA".equals(medio) && !moneda.equalsIgnoreCase("usd"))
            throw error(HttpStatus.BAD_REQUEST, "La transferencia bancaria (ACH) solo está disponible cuando la pasarela cobra en dólares (USD).");
        BigDecimal tasa = moneda.equalsIgnoreCase("cop") ? BigDecimal.ONE : copPorUnidad;

        List<LineaPago> lineas = new ArrayList<>();
        Map<Integer, Map<String, Object>> cuentas = new HashMap<>();
        String correoCliente = null;
        for (Integer id : ids) {
            Map<String, Object> s = solicitud(id);
            acceso(s, u, true);
            String nombre = String.valueOf(s.get("servicio"));
            if (!Set.of("CONFIRMADA", "EN_EJECUCION", "FINALIZADA").contains(String.valueOf(s.get("estado"))))
                throw error(HttpStatus.CONFLICT, "«" + nombre + "» se puede pagar cuando el proveedor lo confirme.");
            if (enProceso(id).signum() > 0)
                throw error(HttpStatus.CONFLICT, "Ya tienes un pago en proceso para «" + nombre + "». Termínalo o espera a que expire.");
            BigDecimal subtotal = (BigDecimal) s.get("subtotal"), yaPagado = pagado(id);
            BigDecimal monto = siguientePago(subtotal, yaPagado);
            if (monto.signum() <= 0) throw error(HttpStatus.CONFLICT, "«" + nombre + "» ya está pagado por completo.");
            int idProv = ((Number) s.get("id_proveedor")).intValue();
            Map<String, Object> cuenta = cuentas.computeIfAbsent(idProv, k -> cuentaDe(k).orElseThrow(() ->
                    error(HttpStatus.CONFLICT, "El proveedor de «" + nombre + "» aún no vinculó su cuenta de pagos.")));
            if (!activo(cuenta.get("cobros_habilitados"))) {
                CuentaConectada c = conPasarela(() -> p.consultarCuenta((String) cuenta.get("stripe_account_id")));
                guardarEstadoCuenta(idProv, c);
                if (!c.cobrosHabilitados()) throw error(HttpStatus.CONFLICT, "El proveedor de «" + nombre + "» aún no terminó el registro de su cuenta de pagos.");
            }
            long menor = PasarelaPago.aMenorUnidad(monto, tasa);
            if (menor < 50) throw error(HttpStatus.BAD_REQUEST, "El pago de «" + nombre + "» es menor al mínimo que acepta la pasarela (equivale a menos de 0,50 " + moneda.toUpperCase(Locale.ROOT) + ").");
            BigDecimal comision = comisionDelPago(subtotal, yaPagado, monto);
            long comisionMenor = comision.signum() == 0 ? 0L
                    : comision.multiply(new BigDecimal(menor)).divide(monto, 0, RoundingMode.HALF_UP).longValueExact();
            lineas.add(new LineaPago(id, nombre, idProv, (String) cuenta.get("stripe_account_id"), monto, menor, comisionMenor));
            correoCliente = (String) s.get("correo_cliente");
        }

        BigDecimal total = lineas.stream().map(LineaPago::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
        long totalMenor = lineas.stream().mapToLong(LineaPago::menor).sum();
        KeyHolder kg = new GeneratedKeyHolder();
        jdbc.update(c -> {
            PreparedStatement ps = c.prepareStatement("""
                    INSERT INTO pago_grupo(id_cliente,monto_total,moneda,monto_pasarela,medio_pago,expira_en)
                    VALUES(?,?,?,?,?,DATE_ADD(NOW(), INTERVAL ? MINUTE))
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, u.getId()); ps.setBigDecimal(2, total); ps.setString(3, moneda.toLowerCase(Locale.ROOT));
            ps.setLong(4, totalMenor); ps.setString(5, medio); ps.setInt(6, minutosVigencia);
            return ps;
        }, kg);
        int idGrupo = kg.getKey().intValue();

        List<LineaGrupo> paraPasarela = new ArrayList<>();
        for (LineaPago l : lineas) {
            KeyHolder kh = new GeneratedKeyHolder();
            jdbc.update(c -> {
                PreparedStatement ps = c.prepareStatement("""
                        INSERT INTO pago_servicio(id_solicitud,monto,metodo_pago,pasarela,estado,moneda,monto_pasarela,expira_en,medio_pago,id_grupo)
                        VALUES(?,?,'STRIPE',?,'PENDIENTE',?,?,DATE_ADD(NOW(), INTERVAL ? MINUTE),?,?)
                        """, Statement.RETURN_GENERATED_KEYS);
                ps.setInt(1, l.idSolicitud()); ps.setBigDecimal(2, l.monto()); ps.setString(3, p.nombre().toUpperCase(Locale.ROOT));
                ps.setString(4, moneda.toLowerCase(Locale.ROOT)); ps.setLong(5, l.menor()); ps.setInt(6, minutosVigencia);
                ps.setString(7, medio); ps.setInt(8, idGrupo);
                return ps;
            }, kh);
            int idPago = kh.getKey().intValue();
            paraPasarela.add(new LineaGrupo(idPago, l.idSolicitud(), "EVENTRIX · " + l.servicio() + " (reserva #" + l.idSolicitud() + ")", l.menor()));
            movimientos.registrar("PAGO_INICIADO", l.idSolicitud(), idPago, null, l.idProveedor(), u.getId(), l.monto(),
                    "Pago grupal #" + idGrupo + " iniciado (" + ("TRANSFERENCIA".equals(medio) ? "transferencia bancaria" : "tarjeta") + ").", u.getId());
        }
        final String correo = correoCliente;
        SesionPago sesion = conPasarela(() -> p.crearSesionGrupo(new SolicitudGrupo(idGrupo, correo,
                moneda.toLowerCase(Locale.ROOT), paraPasarela, minutosVigencia, medio)));
        jdbc.update("UPDATE pago_grupo SET stripe_session_id=? WHERE id_grupo=?", sesion.id(), idGrupo);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("idGrupo", idGrupo);
        r.put("url", sesion.url());
        r.put("total", total);
        r.put("servicios", lineas.size());
        return r;
    }

    /** @return true si algun pago del grupo quedo CONFIRMADO en esta llamada. */
    private boolean aplicarGrupo(Map<String, Object> grupo, SesionPago s) {
        int idGrupo = ((Number) grupo.get("id_grupo")).intValue();
        String estadoGrupo = String.valueOf(grupo.get("estado"));
        List<Map<String, Object>> pagos = jdbc.queryForList("SELECT * FROM pago_servicio WHERE id_grupo=? ORDER BY id_pago_servicio FOR UPDATE", idGrupo);
        if ("paid".equals(s.estadoPago())) {
            if ("CONFIRMADO".equals(estadoGrupo)) return false;
            Number esperado = (Number) grupo.get("monto_pasarela");
            if (s.montoTotal() != null && esperado != null && esperado.longValue() != s.montoTotal()) {
                jdbc.update("UPDATE pago_grupo SET estado='RECHAZADO' WHERE id_grupo=?", idGrupo);
                for (Map<String, Object> pg : pagos) {
                    int idPago = ((Number) pg.get("id_pago_servicio")).intValue();
                    jdbc.update("UPDATE pago_servicio SET estado='RECHAZADO', observacion=?, fecha_confirmacion=NOW() WHERE id_pago_servicio=? AND estado='PENDIENTE'",
                            "El valor cobrado no coincide con el esperado; requiere revisión manual.", idPago);
                    movimientos.registrar("PAGO_RECHAZADO", ((Number) pg.get("id_solicitud")).intValue(), idPago, null, null, null,
                            (BigDecimal) pg.get("monto"), "Monto cobrado distinto al esperado en el pago grupal #" + idGrupo + ".", null);
                }
                return false;
            }
            String cargo = null;
            if (s.idPagoPasarela() != null) {
                try { cargo = pasarela().cargoDePago(s.idPagoPasarela()); }
                catch (PasarelaException e) { System.err.println("No se pudo obtener el cargo del pago grupal " + idGrupo + ": " + e.getMessage()); }
            }
            jdbc.update("UPDATE pago_grupo SET estado='CONFIRMADO', stripe_payment_intent=?, stripe_charge=?, confirmado_en=NOW(), expira_en=NULL WHERE id_grupo=?",
                    s.idPagoPasarela(), cargo, idGrupo);
            boolean alguno = false;
            for (Map<String, Object> pg : pagos) {
                String est = String.valueOf(pg.get("estado"));
                boolean expirado = "RECHAZADO".equals(est) && String.valueOf(pg.get("observacion")).startsWith("Sesión de pago expirada");
                if (!"PENDIENTE".equals(est) && !expirado) continue;
                alguno |= confirmar(pg, s, true, cargo, idGrupo);
            }
            if (alguno) facturas.enviarComprobanteGrupo(idGrupo);
            return alguno;
        }
        // Transferencia ACH: ya se completo la sesion pero el banco aun no confirma.
        if ("complete".equals(s.estadoSesion()) && "PENDIENTE".equals(estadoGrupo)) {
            jdbc.update("UPDATE pago_servicio SET expira_en=NULL, observacion='Transferencia bancaria en proceso: el banco confirma en 1 a 4 días hábiles.' WHERE id_grupo=? AND estado='PENDIENTE'", idGrupo);
            jdbc.update("UPDATE pago_grupo SET expira_en=NULL WHERE id_grupo=?", idGrupo);
            return false;
        }
        if (("expired".equals(s.estadoSesion()) || "failed".equals(s.estadoSesion())) && "PENDIENTE".equals(estadoGrupo)) {
            String motivo = "expired".equals(s.estadoSesion()) ? "Sesión de pago expirada" : "El pago no fue aprobado por la pasarela.";
            jdbc.update("UPDATE pago_grupo SET estado='RECHAZADO' WHERE id_grupo=?", idGrupo);
            for (Map<String, Object> pg : pagos) if ("PENDIENTE".equals(String.valueOf(pg.get("estado")))) rechazar(pg, motivo);
        }
        return false;
    }

    /** Reintenta las transferencias a proveedores que no se pudieron enviar cuando se confirmo el cobro. */
    private int reintentarTransferencias(Integer idCliente) {
        List<Map<String, Object>> pend = jdbc.queryForList("""
                SELECT p.id_pago_servicio, p.id_solicitud, p.monto, p.comision, p.monto_pasarela, p.id_grupo, g.stripe_charge, g.moneda,
                       s.id_usuario id_proveedor
                FROM pago_servicio p JOIN pago_grupo g ON g.id_grupo=p.id_grupo
                JOIN solicitud_servicio sl ON sl.id_solicitud=p.id_solicitud JOIN servicio s ON s.id_servicio=sl.id_servicio
                WHERE p.estado='CONFIRMADO' AND p.stripe_transfer_id IS NULL AND g.estado='CONFIRMADO'
                  AND (? IS NULL OR g.id_cliente=?) LIMIT 20
                """, idCliente, idCliente);
        int enviadas = 0;
        for (Map<String, Object> f : pend) {
            int idPago = ((Number) f.get("id_pago_servicio")).intValue();
            int idSolicitud = ((Number) f.get("id_solicitud")).intValue();
            if (transferirAProveedor(idPago, idSolicitud, ((Number) f.get("id_proveedor")).intValue(), (BigDecimal) f.get("monto"),
                    (BigDecimal) f.get("comision"), ((Number) f.get("monto_pasarela")).longValue(), String.valueOf(f.get("moneda")),
                    ((Number) f.get("id_grupo")).intValue(), (String) f.get("stripe_charge"))) enviadas++;
        }
        return enviadas;
    }

    /** Transfiere al proveedor su parte (monto menos comision) y deja constancia en la liquidacion. */
    private boolean transferirAProveedor(int idPago, int idSolicitud, int idProveedor, BigDecimal monto, BigDecimal comision,
                                         long menor, String monedaPago, int idGrupo, String cargo) {
        Optional<Map<String, Object>> cuenta = cuentaDe(idProveedor);
        if (cuenta.isEmpty()) { System.err.println("Pago " + idPago + ": el proveedor no tiene cuenta vinculada."); return false; }
        BigDecimal neto = monto.subtract(cero(comision));
        long comisionMenor = cero(comision).signum() == 0 ? 0L
                : cero(comision).multiply(new BigDecimal(menor)).divide(monto, 0, RoundingMode.HALF_UP).longValueExact();
        long netoMenor = menor - comisionMenor;
        if (netoMenor <= 0) return false;
        try {
            String idTransfer = pasarela().transferir(new TransferenciaProveedor(idPago, (String) cuenta.get().get("stripe_account_id"),
                    netoMenor, monedaPago, "EVX-G" + idGrupo, cargo));
            jdbc.update("UPDATE pago_servicio SET stripe_transfer_id=? WHERE id_pago_servicio=?", idTransfer, idPago);
            jdbc.update("""
                    UPDATE liquidacion_proveedor SET valor_transferido=LEAST(valor_proveedor, valor_transferido+?),
                      estado=IF(valor_transferido+?>=valor_proveedor,'PAGADO','PENDIENTE') WHERE id_solicitud=?
                    """, neto, neto, idSolicitud);
            movimientos.registrar("TRANSFERENCIA_PROVEEDOR", idSolicitud, idPago, null, idProveedor, null, neto,
                    "Transferencia " + idTransfer + " enviada al proveedor (pago grupal #" + idGrupo + ").", null);
            return true;
        } catch (PasarelaException e) {
            System.err.println("No se pudo transferir el pago " + idPago + " al proveedor: " + e.getMessage());
            movimientos.registrar("TRANSFERENCIA_FALLIDA", idSolicitud, idPago, null, idProveedor, null, neto,
                    "No se pudo transferir al proveedor: " + e.getMessage(), null);
            return false;
        }
    }

    /** Consulta a la pasarela los pagos pendientes del usuario (por si el webhook aun no llego, p. ej. en desarrollo local). */
    @Transactional
    public Map<String, Object> sincronizar(Authentication a) {
        Usuario u = actual(a);
        limpiarExpirados();
        String filtro = switch (rol(u).toUpperCase(Locale.ROOT)) {
            case "ADMINISTRADOR" -> "1=1";
            case "PROVEEDOR" -> "s.id_usuario=" + u.getId();
            default -> "e.id_usuario=" + u.getId();
        };
        List<Map<String, Object>> pendientes = jdbc.queryForList("""
                SELECT p.id_pago_servicio, p.stripe_session_id
                FROM pago_servicio p JOIN solicitud_servicio sl ON sl.id_solicitud=p.id_solicitud
                JOIN servicio s ON s.id_servicio=sl.id_servicio JOIN evento e ON e.id_evento=sl.id_evento
                WHERE p.estado='PENDIENTE' AND p.metodo_pago='STRIPE' AND p.stripe_session_id IS NOT NULL
                """ + " AND " + filtro + " LIMIT 20");
        int confirmados = 0;
        PasarelaPago p = pasarela();
        if (p.configurada()) {
            for (Map<String, Object> fila : pendientes) {
                try {
                    SesionPago s = p.consultarSesion((String) fila.get("stripe_session_id"));
                    if (aplicarSesion(s, ((Number) fila.get("id_pago_servicio")).intValue())) confirmados++;
                } catch (PasarelaException e) {
                    System.err.println("No se pudo sincronizar el pago " + fila.get("id_pago_servicio") + ": " + e.getMessage());
                }
            }
        }
        // Pagos grupales pendientes (una sesion para varios servicios).
        if (p.configurada() && "CLIENTE".equalsIgnoreCase(rol(u))) {
            List<Map<String, Object>> grupos = jdbc.queryForList(
                    "SELECT id_grupo, stripe_session_id FROM pago_grupo WHERE id_cliente=? AND estado='PENDIENTE' AND stripe_session_id IS NOT NULL LIMIT 20", u.getId());
            for (Map<String, Object> g : grupos) {
                try {
                    SesionPago s = p.consultarSesion((String) g.get("stripe_session_id"));
                    if (aplicarSesion(s, -1)) confirmados++;
                } catch (PasarelaException e) {
                    System.err.println("No se pudo sincronizar el pago grupal " + g.get("id_grupo") + ": " + e.getMessage());
                }
            }
        }
        if (p.configurada()) reintentarTransferencias("CLIENTE".equalsIgnoreCase(rol(u)) ? u.getId() : null);
        return Map.of("revisados", pendientes.size(), "confirmados", confirmados);
    }

    // ------------------------------------------------------------------ webhook
    @Transactional
    public Map<String, Object> procesarEvento(String cuerpo, String firma) {
        EventoPasarela ev;
        try { ev = pasarela().leerEvento(cuerpo, firma); }
        catch (PasarelaException e) { throw error(HttpStatus.valueOf(e.estado()), e.getMessage()); }

        // idempotencia: cada evento se procesa una sola vez
        int nuevo = jdbc.update("INSERT IGNORE INTO stripe_evento(id_evento, tipo) VALUES(?,?)", ev.id(), ev.tipo());
        if (nuevo == 0) return Map.of("recibido", true, "duplicado", true);

        switch (ev.tipo()) {
            case "checkout.session.completed", "checkout.session.async_payment_succeeded",
                 "checkout.session.expired", "checkout.session.async_payment_failed" -> {
                var o = ev.objeto();
                String idPago = o.path("metadata").path("id_pago").asText("");
                Long total = o.has("amount_total") && !o.get("amount_total").isNull() ? o.get("amount_total").asLong() : null;
                String estadoPago = o.path("payment_status").asText("");
                String estadoSesion = ev.tipo().endsWith("expired") ? "expired"
                        : ev.tipo().endsWith("async_payment_failed") ? "failed" : o.path("status").asText("");
                if (ev.tipo().equals("checkout.session.async_payment_succeeded")) estadoPago = "paid";
                SesionPago s = new SesionPago(o.path("id").asText(), null, estadoPago, estadoSesion, total,
                        o.path("payment_intent").isNull() ? null : o.path("payment_intent").asText(null),
                        idPago.matches("\\d+") ? Integer.valueOf(idPago) : null);
                aplicarSesion(s, s.idPagoEventrix() == null ? -1 : s.idPagoEventrix());
            }
            case "account.updated" -> {
                var o = ev.objeto();
                jdbc.update("UPDATE proveedor_stripe SET cobros_habilitados=?, pagos_habilitados=?, datos_enviados=? WHERE stripe_account_id=?",
                        o.path("charges_enabled").asBoolean(false) ? 1 : 0, o.path("payouts_enabled").asBoolean(false) ? 1 : 0,
                        o.path("details_submitted").asBoolean(false) ? 1 : 0, o.path("id").asText());
            }
            default -> { /* otros eventos se registran pero no requieren accion */ }
        }
        return Map.of("recibido", true);
    }

    /** @return true si el pago quedo CONFIRMADO en esta llamada. */
    private boolean aplicarSesion(SesionPago s, int idPagoConocido) {
        List<Map<String, Object>> grupos = jdbc.queryForList("SELECT * FROM pago_grupo WHERE stripe_session_id=? FOR UPDATE", s.id());
        if (!grupos.isEmpty()) return aplicarGrupo(grupos.get(0), s);
        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT * FROM pago_servicio WHERE stripe_session_id=? OR id_pago_servicio=? FOR UPDATE", s.id(), idPagoConocido);
        if (filas.isEmpty()) { System.err.println("Pago desconocido para la sesión " + s.id()); return false; }
        Map<String, Object> pago = filas.get(0);
        String estado = String.valueOf(pago.get("estado"));
        boolean expiradoPorTiempo = "RECHAZADO".equals(estado) && String.valueOf(pago.get("observacion")).startsWith("Sesión de pago expirada");
        if ("paid".equals(s.estadoPago())) {
            if (!"PENDIENTE".equals(estado) && !expiradoPorTiempo) return false; // ya procesado: no se duplica
            return confirmar(pago, s, false, null, 0);
        }
        // Transferencia ACH: la sesion ya se completo pero el banco aun no confirma (puede tardar dias habiles).
        // Se deja de vencer por tiempo y se espera el evento async_payment_succeeded / async_payment_failed.
        if ("complete".equals(s.estadoSesion()) && "PENDIENTE".equals(estado)) {
            jdbc.update("UPDATE pago_servicio SET expira_en=NULL, observacion='Transferencia bancaria en proceso: el banco confirma en 1 a 4 días hábiles.' WHERE id_pago_servicio=?",
                    ((Number) pago.get("id_pago_servicio")).intValue());
            return false;
        }
        if (("expired".equals(s.estadoSesion()) || "failed".equals(s.estadoSesion())) && "PENDIENTE".equals(estado)) {
            rechazar(pago, "expired".equals(s.estadoSesion()) ? "Sesión de pago expirada" : "El pago no fue aprobado por la pasarela.");
        }
        return false;
    }

    private boolean confirmar(Map<String, Object> pago, SesionPago s, boolean deGrupo, String cargo, int idGrupo) {
        int idPago = ((Number) pago.get("id_pago_servicio")).intValue();
        int idSolicitud = ((Number) pago.get("id_solicitud")).intValue();
        BigDecimal monto = (BigDecimal) pago.get("monto");
        Number esperado = (Number) pago.get("monto_pasarela");
        if (!deGrupo && s.montoTotal() != null && esperado != null && esperado.longValue() != s.montoTotal()) {
            jdbc.update("UPDATE pago_servicio SET estado='RECHAZADO', observacion=?, fecha_confirmacion=NOW() WHERE id_pago_servicio=?",
                    "El valor cobrado no coincide con el esperado; requiere revisión manual.", idPago);
            movimientos.registrar("PAGO_RECHAZADO", idSolicitud, idPago, null, null, null, monto, "Monto cobrado distinto al esperado.", null);
            return false;
        }
        // La comision se cobra una sola vez sobre el total de la reserva: el primer pago la descuenta completa y el segundo va sin descuento.
        BigDecimal comision = comisionDelPago((BigDecimal) solicitud(idSolicitud).get("subtotal"), pagado(idSolicitud), monto);
        BigDecimal neto = monto.subtract(comision);
        jdbc.update("""
                UPDATE pago_servicio SET estado='CONFIRMADO', comision=?, neto_proveedor=?, stripe_payment_intent=?,
                  observacion='Pago confirmado por la pasarela.', fecha_confirmacion=NOW()
                WHERE id_pago_servicio=?
                """, comision, neto, s.idPagoPasarela(), idPago);

        Map<String, Object> sol = solicitud(idSolicitud);
        int proveedor = ((Number) sol.get("id_proveedor")).intValue(), cliente = ((Number) sol.get("id_cliente")).intValue();
        if (deGrupo) {
            // Pago grupal: la liquidacion nace pendiente y pasa a PAGADO cuando se transfiere al proveedor.
            jdbc.update("""
                    INSERT INTO liquidacion_proveedor(id_proveedor,id_solicitud,total_recibido,comision_eventrix,valor_proveedor,valor_transferido,estado)
                    VALUES(?,?,?,?,?,0,'PENDIENTE') ON DUPLICATE KEY UPDATE
                      total_recibido=total_recibido+VALUES(total_recibido),
                      comision_eventrix=comision_eventrix+VALUES(comision_eventrix),
                      valor_proveedor=valor_proveedor+VALUES(valor_proveedor),
                      estado=IF(valor_transferido>=valor_proveedor+VALUES(valor_proveedor),'PAGADO','PENDIENTE')
                    """, proveedor, idSolicitud, monto, comision, neto);
            transferirAProveedor(idPago, idSolicitud, proveedor, monto, comision,
                    esperado == null ? 0L : esperado.longValue(), String.valueOf(pago.get("moneda")), idGrupo, cargo);
        } else {
        // Con cargo de destino la pasarela envia el neto al proveedor al cobrar: la liquidacion nace transferida.
        jdbc.update("""
                INSERT INTO liquidacion_proveedor(id_proveedor,id_solicitud,total_recibido,comision_eventrix,valor_proveedor,valor_transferido,estado)
                VALUES(?,?,?,?,?,?,'PAGADO') ON DUPLICATE KEY UPDATE
                  total_recibido=total_recibido+VALUES(total_recibido),
                  comision_eventrix=comision_eventrix+VALUES(comision_eventrix),
                  valor_proveedor=valor_proveedor+VALUES(valor_proveedor),
                  valor_transferido=valor_transferido+VALUES(valor_transferido), estado='PAGADO'
                """, proveedor, idSolicitud, monto, comision, neto, neto);
        }
        privada.recalcularAnticipo(idSolicitud);
        movimientos.registrar("PAGO_APROBADO", idSolicitud, idPago, null, proveedor, cliente, monto,
                "Comisión EVENTRIX " + comision.toPlainString() + " / proveedor " + neto.toPlainString(), null);
        avisar(cliente, "Pago confirmado", "Tu pago de $" + monto.toPlainString() + " fue aprobado.", "PAGO", idSolicitud);
        avisar(proveedor, "Pago recibido", "Un cliente pagó $" + monto.toPlainString() + ". Te corresponden $" + neto.toPlainString() + " tras la comisión de EVENTRIX.", "PAGO", idSolicitud);
        avisar(cliente, "Factura actualizada", "Tu factura FAC-" + String.format("%06d", idSolicitud) + " ya refleja el pago. Consúltala o descárgala en Facturas.", "FACTURA", idSolicitud);
        avisar(proveedor, "Liquidación actualizada", "Tu liquidación LIQ-" + String.format("%06d", idSolicitud) + " se actualizó.", "FACTURA", idSolicitud);
        for (Integer adminId : jdbc.queryForList("SELECT u.id_usuario FROM usuario u JOIN rol r ON r.id_rol=u.id_rol WHERE r.nombre_rol='ADMINISTRADOR' AND u.estado=1", Integer.class))
            avisar(adminId, "Pago recibido", "Pago de $" + monto.toPlainString() + " en la reserva #" + idSolicitud + ". Comisión: $" + comision.toPlainString() + ".", "PAGO", idSolicitud);
        facturas.enviarComprobantesServicio(idPago, !deGrupo);
        return true;
    }

    private void rechazar(Map<String, Object> pago, String motivo) {
        int idPago = ((Number) pago.get("id_pago_servicio")).intValue();
        int idSolicitud = ((Number) pago.get("id_solicitud")).intValue();
        jdbc.update("UPDATE pago_servicio SET estado='RECHAZADO', observacion=?, fecha_confirmacion=NOW() WHERE id_pago_servicio=? AND estado='PENDIENTE'", motivo, idPago);
        Map<String, Object> sol = solicitud(idSolicitud);
        movimientos.registrar("PAGO_RECHAZADO", idSolicitud, idPago, null, ((Number) sol.get("id_proveedor")).intValue(),
                ((Number) sol.get("id_cliente")).intValue(), (BigDecimal) pago.get("monto"), motivo, null);
        avisar(((Number) sol.get("id_cliente")).intValue(), "Pago no completado", motivo + " Puedes intentarlo de nuevo.", "PAGO", idSolicitud);
    }

    // ------------------------------------------------------------------ consultas del proveedor
    public List<Map<String, Object>> misLiquidaciones(Authentication a) {
        Usuario u = actual(a);
        exigirRol(u, "PROVEEDOR");
        return jdbc.queryForList("""
                SELECT l.id_liquidacion idLiquidacion,l.id_solicitud idSolicitud,
                  l.total_recibido totalRecibido,l.comision_eventrix comisionEventrix,
                  l.valor_proveedor valorProveedor,l.valor_transferido valorTransferido,
                  (l.valor_proveedor-l.valor_transferido) pendiente,l.estado,l.creado_en fecha,
                  sv.nombre servicio,ev.nombre evento
                FROM liquidacion_proveedor l
                JOIN solicitud_servicio sl ON sl.id_solicitud=l.id_solicitud
                JOIN servicio sv ON sv.id_servicio=sl.id_servicio
                JOIN evento ev ON ev.id_evento=sl.id_evento
                WHERE l.id_proveedor=? ORDER BY l.creado_en DESC
                """, u.getId());
    }

    public List<Map<String, Object>> misPagos(Authentication a) {
        Usuario u = actual(a);
        exigirRol(u, "PROVEEDOR");
        return jdbc.queryForList("""
                SELECT p.id_pago_servicio id,p.fecha_creacion fecha,p.monto monto,p.estado estado,p.comision comision,
                  p.neto_proveedor neto,sl.id_solicitud idSolicitud,sv.nombre servicio,ev.nombre evento
                FROM pago_servicio p
                JOIN solicitud_servicio sl ON sl.id_solicitud=p.id_solicitud
                JOIN servicio sv ON sv.id_servicio=sl.id_servicio
                JOIN evento ev ON ev.id_evento=sl.id_evento
                WHERE sv.id_usuario=? ORDER BY p.fecha_creacion DESC
                """, u.getId());
    }

    // ------------------------------------------------------------------ consultas del administrador
    private void admin(Authentication a) { exigirRol(actual(a), "ADMINISTRADOR"); }

    public Map<String, Object> resumen(Authentication a) {
        admin(a);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("recibido", jdbc.queryForObject("SELECT COALESCE(SUM(monto),0) FROM pago_servicio WHERE estado='CONFIRMADO'", BigDecimal.class));
        r.put("comisionEventrix", jdbc.queryForObject("SELECT COALESCE(SUM(comision),0) FROM pago_servicio WHERE estado='CONFIRMADO'", BigDecimal.class));
        r.put("proveedores", jdbc.queryForObject("SELECT COALESCE(SUM(neto_proveedor),0) FROM pago_servicio WHERE estado='CONFIRMADO'", BigDecimal.class));
        r.put("enProceso", jdbc.queryForObject("SELECT COALESCE(SUM(monto),0) FROM pago_servicio WHERE estado='PENDIENTE' AND (expira_en IS NULL OR expira_en > NOW())", BigDecimal.class));
        r.put("cantidadPagos", jdbc.queryForObject("SELECT COUNT(*) FROM pago_servicio WHERE estado='CONFIRMADO'", Integer.class));
        r.put("proveedoresVinculados", jdbc.queryForObject("SELECT COUNT(*) FROM proveedor_stripe WHERE cobros_habilitados=1", Integer.class));
        return r;
    }

    public List<Map<String, Object>> pagos(String estado, Integer proveedor, Authentication a) {
        admin(a);
        limpiarExpirados();
        StringBuilder w = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (estado != null && estado.matches("PENDIENTE|CONFIRMADO|RECHAZADO")) { w.append(" AND p.estado=?"); args.add(estado); }
        if (proveedor != null) { w.append(" AND sv.id_usuario=?"); args.add(proveedor); }
        return jdbc.queryForList("""
                SELECT p.id_pago_servicio id, p.fecha_creacion fecha, p.fecha_confirmacion fechaConfirmacion, sl.id_solicitud idSolicitud,
                  uc.nombre cliente, up.nombre proveedor, sv.nombre servicio, p.monto monto, p.comision comision, p.neto_proveedor neto,
                  p.estado estado, p.medio_pago medio, p.observacion observacion, p.stripe_payment_intent referenciaPasarela
                FROM pago_servicio p
                JOIN solicitud_servicio sl ON sl.id_solicitud=p.id_solicitud
                JOIN servicio sv ON sv.id_servicio=sl.id_servicio
                JOIN evento ev ON ev.id_evento=sl.id_evento
                JOIN usuario uc ON uc.id_usuario=ev.id_usuario
                JOIN usuario up ON up.id_usuario=sv.id_usuario
                """ + w + " ORDER BY p.id_pago_servicio DESC LIMIT 1000", args.toArray());
    }

    public List<Map<String, Object>> liquidaciones(Authentication a) {
        admin(a);
        return jdbc.queryForList("""
                SELECT l.id_liquidacion idLiquidacion,l.id_proveedor idProveedor,u.nombre proveedor,
                  l.id_solicitud idSolicitud,l.total_recibido totalRecibido,l.comision_eventrix comisionEventrix,
                  l.valor_proveedor valorProveedor,l.valor_transferido valorTransferido,
                  (l.valor_proveedor-l.valor_transferido) pendiente,l.estado
                FROM liquidacion_proveedor l JOIN usuario u ON u.id_usuario=l.id_proveedor
                ORDER BY l.actualizado_en DESC
                """);
    }

    public List<Map<String, Object>> proveedoresStripe(Authentication a) {
        admin(a);
        return jdbc.queryForList("""
                SELECT u.id_usuario idProveedor, u.nombre proveedor, u.correo,
                  COALESCE(ps.cobros_habilitados,0) cobrosHabilitados, COALESCE(ps.pagos_habilitados,0) pagosHabilitados,
                  COALESCE(ps.datos_enviados,0) datosEnviados, (ps.id_usuario IS NOT NULL) vinculada
                FROM usuario u JOIN rol r ON r.id_rol=u.id_rol AND r.nombre_rol='PROVEEDOR'
                LEFT JOIN proveedor_stripe ps ON ps.id_usuario=u.id_usuario
                WHERE u.estado=1 ORDER BY u.nombre
                """);
    }
}
