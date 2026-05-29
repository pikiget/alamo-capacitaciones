package com.cona.capacitacion.dto.grupo;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;

public record GrupoUpsertRequest(@NotNull Integer idCursoCampania, @NotBlank String codigoGrupo, String nombreGrupo,
		@NotBlank String estado, @NotNull Integer capacidadMaxima) {
}