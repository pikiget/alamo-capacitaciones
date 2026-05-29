package com.cona.capacitacion.dto.comunicaciones;

public record ComunicacionRegistroFiltroRequest(
        Integer page,
        Integer size,
        String q,

        Integer idCampania,
        Integer idCurso,
        String estadoRegistro,

        Integer anio,
        Integer idGrupo,
        Integer idResponsable,
        String etapa,
        String procedencia,

        String fechaRegistroDesde,
        String fechaRegistroHasta,

        String canal,
        String estadoEnvio,

        Boolean tieneSms,
        Boolean tieneCorreos,
        Boolean tieneAutomatizaciones,
        Boolean tieneChat,
        Boolean tieneErrores,
        Boolean sinContacto
) {}
