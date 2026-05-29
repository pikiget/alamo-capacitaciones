package com.cona.capacitacion.dto.campania;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class CursoCampaniaOptionDto {
	private Integer idCursoCampania;
	private Integer idCurso;
	private String nombreCurso;
}