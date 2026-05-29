package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

public // DTO para Campañas
@Data
@NoArgsConstructor
@AllArgsConstructor
class CampaniaDTO {
    private Long idCampania;
    private String codigoCampania;
    private Integer anio;
    private String estado;
    private String fechaInicio;
    private String fechaFin;
}
