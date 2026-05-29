package com.cona.capacitacion.dto.comunicaciones;

public record ComunicacionItemResumenDto(
        String origen,
        Long idOrigen,
        String fecha,
        String canal,
        String tipo,
        String estado,
        Integer intentos,
        String preview,
        Boolean puedeVerDetalle,
        Boolean puedeReintentar
) {}
