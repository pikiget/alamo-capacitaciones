package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CantidadFaltasPorMesDTO {
    private Integer anio;
    private Integer mes;
    private String periodo;
    private Long totalFaltas;
    private Long totalAlumnos;
    private Double promedioFaltasPorAlumno;
}
