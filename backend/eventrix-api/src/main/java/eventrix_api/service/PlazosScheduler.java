package eventrix_api.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Revisa cada pocos minutos los plazos de las reservas: avisa al proveedor cuando le queda poco tiempo,
 * cierra las solicitudes que nadie respondió y pasa al administrador las cancelaciones sin respuesta.
 */
@Component
public class PlazosScheduler {

    private final SolicitudServicioService solicitudes;

    public PlazosScheduler(SolicitudServicioService solicitudes) {
        this.solicitudes = solicitudes;
    }

    @Scheduled(initialDelay = 60_000, fixedDelayString = "${eventrix.plazos.revision-ms:300000}")
    public void revisar() {
        try {
            solicitudes.procesarVencimientos();
        } catch (Exception e) {
            System.err.println("No se pudieron revisar los plazos de las reservas: " + e.getMessage());
        }
    }
}
