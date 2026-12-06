package eventrix_api.dto;

public record ActivarProveedorRequest(
        String token,
        String clave
) {}