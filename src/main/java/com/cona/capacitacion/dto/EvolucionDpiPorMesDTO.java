package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EvolucionDpiPorMesDTO {
    private Integer anio;
    private Integer mes;
    private String periodo;
    private Long conDpi;
    private Long sinDpi;
    private Long dpiNull;
    private Long total;
}
