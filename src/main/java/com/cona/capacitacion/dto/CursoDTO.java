package com.cona.capacitacion.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

public // DTO para Cursos
@Data
@NoArgsConstructor
@AllArgsConstructor
class CursoDTO {
    private Long idCurso;
    private String nombreCurso;
}
