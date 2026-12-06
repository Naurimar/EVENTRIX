package eventrix_api.pasarela;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;

/**
 * Contrato de la pasarela de pagos. Hoy lo implementa Stripe Connect (modo de prueba);
 * si Stripe no esta disponible para Colombia en produccion, basta con escribir otra
 * implementacion (Wompi, PayU, Mercado Pago...) y activarla con la propiedad
 * eventrix.pasarela=<nombre>. El resto de EVENTRIX no depende de Stripe.
 */
public interface PasarelaPago {

    /** Nombre corto en minusculas: "stripe". */
    String nombre();

    /** true cuando existen las credenciales necesarias. */
    boolean configurada();

    /** true si trabaja con claves de prueba (sin dinero real). */
    boolean modoPrueba();

    CuentaConectada crearCuentaProveedor(int idUsuario, String correo);

    /** URL de la pasarela donde el proveedor completa su registro (onboarding). */
    String enlaceVinculacion(String idCuenta);

    CuentaConectada consultarCuenta(String idCuenta);

    SesionPago crearSesionPago(SolicitudPago solicitud);

    SesionPago consultarSesion(String idSesion);

    /** Un solo cobro por varios servicios de un evento (cobro y transferencias separados). */
    default SesionPago crearSesionGrupo(SolicitudGrupo grupo) {
        throw new PasarelaException("Esta pasarela no admite el pago grupal.", 501);
    }

    /** Identificador del cargo asociado a un pago (para ligar las transferencias a los proveedores). */
    default String cargoDePago(String idPagoPasarela) {
        throw new PasarelaException("Esta pasarela no admite el pago grupal.", 501);
    }

    /** Envia a la cuenta del proveedor su parte de un cobro grupal. Devuelve el id de la transferencia. */
    default String transferir(TransferenciaProveedor t) {
        throw new PasarelaException("Esta pasarela no admite el pago grupal.", 501);
    }

    /** Valida la firma del webhook y devuelve el evento. Lanza PasarelaException si no es autentico. */
    EventoPasarela leerEvento(String cuerpo, String firma);

    // ------------------------------------------------------------------ datos
    record CuentaConectada(String id, boolean cobrosHabilitados, boolean pagosHabilitados, boolean datosEnviados) { }

    record SolicitudPago(int idPago, int idSolicitud, String descripcion, String correoCliente,
                         long montoMenorUnidad, String moneda, long comisionMenorUnidad,
                         String cuentaProveedor, int minutosVigencia, String medio) { }

    record LineaGrupo(int idPago, int idSolicitud, String descripcion, long montoMenorUnidad) { }

    record SolicitudGrupo(int idGrupo, String correoCliente, String moneda, java.util.List<LineaGrupo> lineas,
                          int minutosVigencia, String medio) { }

    record TransferenciaProveedor(int idPago, String cuentaProveedor, long montoMenorUnidad, String moneda,
                                  String grupo, String cargo) { }

    record SesionPago(String id, String url, String estadoPago, String estadoSesion,
                      Long montoTotal, String idPagoPasarela, Integer idPagoEventrix) { }

    record EventoPasarela(String id, String tipo, JsonNode objeto) { }

    class PasarelaException extends RuntimeException {
        private final int estado;
        public PasarelaException(String mensaje, int estado) { super(mensaje); this.estado = estado; }
        public PasarelaException(String mensaje) { this(mensaje, 502); }
        public int estado() { return estado; }
    }

    /** Conversion de pesos a la moneda de la pasarela (unidades menores: centavos). */
    static long aMenorUnidad(BigDecimal montoCop, BigDecimal copPorUnidad) {
        return montoCop.divide(copPorUnidad, 2, java.math.RoundingMode.HALF_UP)
                .movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
    }
}
