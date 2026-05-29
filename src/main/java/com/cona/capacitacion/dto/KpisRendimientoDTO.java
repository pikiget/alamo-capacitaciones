package com.cona.capacitacion.dto;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// DTO para KPIs de Rendimiento
@Data
@NoArgsConstructor
@AllArgsConstructor
public class KpisRendimientoDTO {
    private Long totalAlumnos;
    private Long totalLlamadas;
    private Long totalCampanias;
    private Long totalCursos;
}
