package eventrix_api.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/** Historial financiero de solo-agregar. Un fallo aqui nunca debe impedir la operacion principal. */
@Service
public class MovimientoService {

    private final JdbcTemplate jdbc;

    public MovimientoService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void registrar(String tipo, Integer idSolicitud, Integer idPago, Long idTransferencia,
                          Integer idProveedor, Integer idCliente, BigDecimal monto, String detalle, Integer idUsuario) {
        try {
            jdbc.update("""
                    INSERT INTO movimiento_financiero
                      (tipo, id_solicitud, id_pago_servicio, id_transferencia, id_proveedor, id_cliente, monto, detalle, id_usuario)
                    VALUES (?,?,?,?,?,?,?,?,?)
                    """, tipo, idSolicitud, idPago, idTransferencia, idProveedor, idCliente, monto,
                    detalle == null ? null : (detalle.length() > 500 ? detalle.substring(0, 500) : detalle), idUsuario);
        } catch (Exception e) {
            System.err.println("No se pudo registrar el movimiento financiero (" + tipo + "): " + e.getMessage());
        }
    }
}
