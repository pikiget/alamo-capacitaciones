package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CondicionLlamadaSesionDTO {
    private Integer nroSesion;
    private String condicionLlamada;
    private Long total;
    private Double porcentaje;
}
