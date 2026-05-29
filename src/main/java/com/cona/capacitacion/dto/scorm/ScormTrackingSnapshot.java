package com.cona.capacitacion.dto.scorm;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScormTrackingSnapshot {

    private BigDecimal progresoPorcentaje;
    private LocalDateTime fechaFinalizacion;
    private Boolean aprobado;
    private String ultimoEstadoSync;
    private Boolean cursoCompletado;
}