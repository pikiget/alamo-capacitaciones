package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

public // DTO para Estatus Académico por Curso
@Data
@NoArgsConstructor
@AllArgsConstructor
class EstatusAcademicoPorCursoDTO {
    private Long idCurso;
    private String nombreCurso;
    private Long totalMatriculados;
    private Long totalAprobados;
    private Long totalDesaprobados;
    private Double porcentajeAprobados;
    private Double porcentajeDesaprobados;
}
