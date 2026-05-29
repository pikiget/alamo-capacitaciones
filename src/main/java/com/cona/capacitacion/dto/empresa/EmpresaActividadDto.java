package com.cona.capacitacion.dto.empresa;

public record EmpresaActividadDto(
        Integer idActividad,
        String actividad,
        String observacion,
        String dateCreate
) {}
