package com.cona.capacitacion.dto;


import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

public // DTO para Matriculados por Campaña
@Data
@NoArgsConstructor
@AllArgsConstructor
class MatriculadosPorCampaniaDTO {
    private Long idCampania;
    private String codigoCampania;
    private Integer anio;
    private String estadoCampania;
    private Long totalMatriculados;
}
