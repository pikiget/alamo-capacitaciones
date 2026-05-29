package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResumenDpiDTO {
    private String categoriaDpi;
    private Long totalAlumnos;
    private Double porcentaje;
}
