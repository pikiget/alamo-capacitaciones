package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

public // DTO para Matriculados por Mes
@Data
@NoArgsConstructor
@AllArgsConstructor
class MatriculadosPorMesDTO {
    private Integer anio;
    private Integer mes;
    private String periodo;
    private Long totalMatriculados;
}