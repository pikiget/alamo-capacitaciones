package com.cona.capacitacion.dto.comunicaciones;

public record ComunicacionRegistroRowDto(
        Integer idRegistro,
        String fechaRegistro,
        String dni,
        String nombreCompleto,
        String telefono,
        String correo,
        String curso,
        String campania,
        String grupo,
        String estadoRegistro,
        String etapa,
        String ultimoContacto,
        String ultimoContactoCanal,
        String ultimoContactoTipo,
        Integer totalSms,
        Integer totalCorreos,
        Integer totalAutomatizaciones,
        Integer totalChats,
        Integer totalErrores
) {}
