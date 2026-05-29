package com.cona.capacitacion.dto.grupo;

import java.util.List;

public record GrupoItemDto(Integer idGrupo, Integer idCampania, Integer idCursoCampania, String codigoGrupo,
		String nombreGrupo, String estado, Integer capacidadMaxima, String cursoNombre, String campaniaNombre,
		Long totalHistorico, Long totalPendientes, Long totalAprobados, Long totalRechazados,
		Long totalMatriculas, Integer cuposDisponibles, String estadoCupo,
		List<GrupoResponsableDto> responsables) {
}
