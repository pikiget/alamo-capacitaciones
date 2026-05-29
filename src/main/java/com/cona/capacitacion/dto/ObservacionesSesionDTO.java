package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ObservacionesSesionDTO {
    private Integer nroSesion;
    private String observacion;
    private Long totalOcurrencias;
}
