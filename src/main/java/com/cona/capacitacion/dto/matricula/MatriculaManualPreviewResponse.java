package com.cona.capacitacion.dto.matricula;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MatriculaManualPreviewResponse {

	private String accion; // CREAR / REEMPLAZAR / BLOQUEADO

	private Integer idUsuario;
	private Integer idPersona;
	private String dni;
	private String usuarioNombreCompleto;

	private Integer idCampania;
	private String campaniaNombre;

	private Integer idCursoCampania;
	private String cursoNombre;

	private boolean existeRegistroPrevio;
	private boolean existeSeguimientoPrevio;
	private boolean existeMatriculaPrevia;

	private Integer idRegistroPrevio;
	private Integer idMatriculaPrevia;

	private String message;
}