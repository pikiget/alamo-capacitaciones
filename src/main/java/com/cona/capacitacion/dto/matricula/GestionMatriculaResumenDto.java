package com.cona.capacitacion.dto.matricula;

import lombok.Data;

/** DTO preparado para KPIs futuros — no se muestra aún en UI. */
@Data
public class GestionMatriculaResumenDto {

    private long total;
    private long vigentes;
    private long culminadas;
    private long canceladas;
    private long aprobados;
    private long desaprobados;
    private long indeterminados;
}
