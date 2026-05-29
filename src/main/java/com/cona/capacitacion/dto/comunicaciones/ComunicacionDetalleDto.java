package com.cona.capacitacion.dto.comunicaciones;

public record ComunicacionDetalleDto(
        String origen,
        Long idOrigen,
        String canal,
        String tipo,
        String estado,

        String destinatario,
        String asunto,
        String cuerpo,
        String cuerpoHtml,

        Integer intentos,
        Integer httpStatus,
        String provider,
        String providerId,
        String respuestaProveedor,
        String error,

        String fechaCreacion,
        String fechaEnvio,
        String fechaConfirmacion,
        String fechaProgramada,
        String fechaUltimoIntento
) {}
