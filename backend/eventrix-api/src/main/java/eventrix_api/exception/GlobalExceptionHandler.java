package eventrix_api.exception;

import jakarta.validation.ConstraintViolationException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> manejarIntegridad(
            org.springframework.dao.DataIntegrityViolationException excepcion) {

        return construirRespuesta(
                HttpStatus.CONFLICT,
                "No se pudo completar la acción porque hay información relacionada que depende de este registro."
        );
    }

    // Spring convierte las IllegalStateException lanzadas desde los repositorios
    // en InvalidDataAccessApiUsageException. Las reglas de negocio (mesa llena,
    // mesa de otro evento, etc.) deben responder 409 con su mensaje, no 500.
    @ExceptionHandler(org.springframework.dao.InvalidDataAccessApiUsageException.class)
    public ResponseEntity<Map<String, Object>> manejarReglaDeNegocio(
            org.springframework.dao.InvalidDataAccessApiUsageException excepcion) {

        Throwable causa = excepcion.getCause();
        if (causa instanceof IllegalStateException || causa instanceof IllegalArgumentException) {
            return construirRespuesta(
                    causa instanceof IllegalStateException ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST,
                    causa.getMessage()
            );
        }
        return manejarErrorGeneral(excepcion);
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> manejarNoEncontrado(
            NoSuchElementException excepcion) {

        return construirRespuesta(
                HttpStatus.NOT_FOUND,
                excepcion.getMessage()
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> manejarArgumentoInvalido(
            IllegalArgumentException excepcion) {

        return construirRespuesta(
                HttpStatus.BAD_REQUEST,
                excepcion.getMessage()
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> manejarValidaciones(
            MethodArgumentNotValidException excepcion) {

        Map<String, String> errores = new LinkedHashMap<>();

        for (FieldError error : excepcion.getBindingResult().getFieldErrors()) {
            errores.putIfAbsent(
                    error.getField(),
                    error.getDefaultMessage()
            );
        }

        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("estado", HttpStatus.BAD_REQUEST.value());
        respuesta.put("error", "Error de validación");
        respuesta.put("detalles", errores);

        return ResponseEntity.badRequest().body(respuesta);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> manejarRestricciones(
            ConstraintViolationException excepcion) {

        return construirRespuesta(
                HttpStatus.BAD_REQUEST,
                excepcion.getMessage()
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> manejarSolicitudIncorrecta(
            HttpMessageNotReadableException excepcion) {

        return construirRespuesta(
                HttpStatus.BAD_REQUEST,
                "El cuerpo de la solicitud está vacío o tiene un formato incorrecto"
        );
    }


    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> manejarEstadoHttp(
            ResponseStatusException excepcion) {

        HttpStatus estado = HttpStatus.resolve(
                excepcion.getStatusCode().value()
        );

        if (estado == null) {
            estado = HttpStatus.INTERNAL_SERVER_ERROR;
        }

        String mensaje = excepcion.getReason() != null
                ? excepcion.getReason()
                : "Error en la solicitud";

        return construirRespuesta(estado, mensaje);
    }
    // Un rol sin permiso (por ejemplo, un cliente que llama una ruta de administrador) recibe 403, no 500.
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> manejarAccesoDenegado(
            AccessDeniedException excepcion) {
        return construirRespuesta(HttpStatus.FORBIDDEN,
                "No tienes permiso para realizar esta acción.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> manejarErrorGeneral(
            Exception excepcion) {
        System.err.println("========== ERROR INTERNO EVENTRIX ==========");
        excepcion.printStackTrace(System.err);
        System.err.println("============================================");

        return construirRespuesta(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Ocurrió un error interno en el servidor"
        );
    }

    private ResponseEntity<Map<String, Object>> construirRespuesta(
            HttpStatus estado,
            String mensaje) {

        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("estado", estado.value());
        respuesta.put("error", estado.getReasonPhrase());
        respuesta.put("mensaje", mensaje);

        return ResponseEntity.status(estado).body(respuesta);
    }
}