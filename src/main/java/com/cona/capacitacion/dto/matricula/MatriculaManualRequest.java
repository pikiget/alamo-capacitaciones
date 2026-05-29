package com.cona.capacitacion.dto.matricula;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MatriculaManualRequest {

	@NotNull
	private Integer idCampania;

	@NotNull
	private Integer idCursoCampania;

	@NotBlank
	private String dni;

	private String observacion;
}