package com.cona.capacitacion.dto.comunicaciones;

import java.util.List;

public record ComunicacionesFiltrosDto(
        Integer campaniaActivaId,
        List<CampaniaOptionDto> campanias,
        List<CursoOptionDto> cursos,
        List<Integer> anios,
        List<String> estadosRegistro,
        List<String> etapas,
        List<String> procedencias,
        List<String> canales,
        List<String> estadosEnvio,
        List<ResponsableOptionDto> responsables
) {
    public record CampaniaOptionDto(Integer id, String codigo, Integer anio, String estado) {}
    public record CursoOptionDto(Integer id, String nombre) {}
    public record GrupoOptionDto(Integer id, String codigo, String nombre) {}
    public record ResponsableOptionDto(Integer id, String nombre) {}
}
