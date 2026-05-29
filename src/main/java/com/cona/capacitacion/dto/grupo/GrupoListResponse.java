package com.cona.capacitacion.dto.grupo;

import java.util.List;

public record GrupoListResponse(List<GrupoItemDto> items, int page, int totalPages, long totalItems) {
}