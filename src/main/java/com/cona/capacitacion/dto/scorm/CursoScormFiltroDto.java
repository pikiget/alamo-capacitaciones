package com.cona.capacitacion.dto.scorm;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CursoScormFiltroDto {
    private Integer idCursoScorm;
    private String nombre;
}
