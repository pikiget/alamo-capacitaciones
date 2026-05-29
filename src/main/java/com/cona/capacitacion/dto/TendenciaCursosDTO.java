package com.cona.capacitacion.dto;


import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

public @Data
@NoArgsConstructor
@AllArgsConstructor
class TendenciaCursosDTO {
    private String nombreCurso;
    private Long totalMatriculados;
    private Integer anio;
    private Integer mes;
}