package com.cona.capacitacion.dto.comunicaciones;

import java.util.List;

public record ComunicacionRegistroPageDto(
        List<ComunicacionRegistroRowDto> content,
        Integer page,
        Integer size,
        Long totalElements,
        Integer totalPages
) {}
