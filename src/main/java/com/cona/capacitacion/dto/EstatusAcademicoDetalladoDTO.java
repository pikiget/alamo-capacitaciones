package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EstatusAcademicoDetalladoDTO {
    private Long totalAprobados;
    private Long totalDesaprobados;
    private Long totalDesaprobadosDpi;
    private Double porcentajeAprobados;
    private Double porcentajeDpi;
}
