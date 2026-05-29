package com.cona.capacitacion.dto.scorm;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InscripcionScormUsuarioDto {

    private Integer idInscripcionScorm;
    private String nombreCurso;
    private String estado;
    private LocalDateTime fechaInscripcion;
    private LocalDateTime fechaHabilitacionInicio;
    private LocalDateTime fechaHabilitacionFin;
    private BigDecimal progresoPorcentaje;
    private Boolean aprobado;
    private LocalDateTime fechaFinalizacion;
}