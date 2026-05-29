package com.cona.capacitacion.dto.matricula;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MatriculaManualCreateResponse {

	private Integer idRegistroNuevo;
	private Integer idMatriculaNueva;
	private String codigoMatricula;
	private String accionEjecutada; // CREADO / REEMPLAZADO
	private String message;
}