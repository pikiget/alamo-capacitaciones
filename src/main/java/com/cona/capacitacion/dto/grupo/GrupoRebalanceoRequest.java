package com.cona.capacitacion.dto.grupo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record GrupoRebalanceoRequest(
		@NotNull Integer idCursoCampania,
		@NotBlank String tipo // "SEGURO" | "FORZADO"
) {
}
