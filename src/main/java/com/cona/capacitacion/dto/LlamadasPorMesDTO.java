package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LlamadasPorMesDTO {
    private Integer anio;
    private Integer mes;
    private String periodo;
    private Long totalContesto;
    private Long totalNoContesto;
    private Long totalLlamadas;
}
