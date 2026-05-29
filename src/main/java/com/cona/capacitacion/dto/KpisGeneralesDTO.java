package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class KpisGeneralesDTO {
    private Long totalMatriculados;
    private Long totalAprobados;
    private Long totalDesaprobados;
    private Long totalCursos;
}

