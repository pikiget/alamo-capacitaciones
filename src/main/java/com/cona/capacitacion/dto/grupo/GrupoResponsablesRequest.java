package com.cona.capacitacion.dto.grupo;

import jakarta.validation.constraints.NotNull;
import java.util.List;

public record GrupoResponsablesRequest(@NotNull List<Resp> responsables) {
	public record Resp(@NotNull Integer idUsuario, @NotNull String rol, @NotNull Integer activo) {
	}
}