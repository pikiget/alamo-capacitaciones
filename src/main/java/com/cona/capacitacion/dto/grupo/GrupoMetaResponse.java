package com.cona.capacitacion.dto.grupo;

import java.util.List;

public record GrupoMetaResponse(List<CampaniaDto> campanias, List<CursoCampaniaDto> cursos, List<AdminDto> admins) {
	public record CampaniaDto(Integer idCampania, String nombre) {
	}

	public record CursoCampaniaDto(Integer idCursoCampania, Integer idCampania, String cursoNombre) {
	}

	public record AdminDto(Integer idUsuario, String nombres, String apellidos) {
	}
}