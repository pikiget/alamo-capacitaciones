package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DatosSesionDTO {
    private Integer nroSesion;
    private Long totalAsistencias;
    private Long totalFaltas;
    private Long totalTardanzas;
    private Long totalRegistros;
}
