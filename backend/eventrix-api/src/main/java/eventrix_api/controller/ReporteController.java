package eventrix_api.controller;

import eventrix_api.model.ResumenReporte;
import eventrix_api.repository.ReporteRepository;
import eventrix_api.service.ReportePdfService;
import eventrix_api.service.ReporteService;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/reportes")
@CrossOrigin(origins = "http://localhost:5173")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class ReporteController {

    private final ReporteRepository reporteRepository;
    private final ReportePdfService reportePdfService;
    private final ReporteService reporteService;

    public ReporteController(
            ReporteRepository reporteRepository,
            ReportePdfService reportePdfService,
            ReporteService reporteService) {

        this.reporteRepository = reporteRepository;
        this.reportePdfService = reportePdfService;
        this.reporteService = reporteService;
    }

    @GetMapping("/estado")
    public Map<String, String> estado() {

        return Map.of(
            "modulo", "Reportes de EVENTRIX",
            "estado", "funcionando"
        );
    }

    // Calcula los indicadores desde MySQL,
    // actualiza el resumen en MongoDB y lo devuelve.
    @GetMapping("/resumen")
    public ResumenReporte obtenerResumen() {

        ResumenReporte resumen =
                reporteService.generarResumen();

        guardarResumenSinBloquear(resumen);

        return resumen;
    }

    // Genera el PDF con información actualizada.
    @GetMapping(
        value = "/pdf",
        produces = MediaType.APPLICATION_PDF_VALUE
    )
    public ResponseEntity<byte[]> descargarReportePdf()
            throws IOException {

        ResumenReporte resumen =
                reporteService.generarResumen();

        guardarResumenSinBloquear(resumen);

        byte[] pdf =
                reportePdfService.generarPdf(resumen);

        HttpHeaders headers = new HttpHeaders();

        headers.setContentType(MediaType.APPLICATION_PDF);

        headers.setContentDisposition(
                ContentDisposition.attachment()
                        .filename("reporte-eventrix.pdf")
                        .build()
        );

        headers.setContentLength(pdf.length);

        return ResponseEntity
                .ok()
                .headers(headers)
                .body(pdf);
    }


    private final java.util.concurrent.ThreadPoolExecutor executorMongo =
        new java.util.concurrent.ThreadPoolExecutor(
            1, 1, 0L,
            java.util.concurrent.TimeUnit.MILLISECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(1),
            new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy()
        );

    private void guardarResumenSinBloquear(ResumenReporte resumen) {
        executorMongo.execute(() -> {
            try {
                reporteRepository.guardarResumen(resumen);
                System.out.println("EVENTRIX: resumen guardado en MongoDB.");
            } catch (RuntimeException e) {
                System.err.println(
                    "EVENTRIX: MongoDB no disponible para reportes: "
                    + e.getClass().getSimpleName()
                );
            }
        });
    }

    @jakarta.annotation.PreDestroy
    public void cerrarExecutorMongo() {
        executorMongo.shutdownNow();
    }

}
