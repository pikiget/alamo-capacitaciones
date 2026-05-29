package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotasExamenFinalDTO {
    private String categoriaNota;
    private Long totalAlumnos;
    private Double promedioNota;
    private Double porcentaje;
}
