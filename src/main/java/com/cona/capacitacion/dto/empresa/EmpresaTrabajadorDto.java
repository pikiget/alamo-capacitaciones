package com.cona.capacitacion.dto.empresa;

public record EmpresaTrabajadorDto(
        String dni,
        String nombres,
        String apellidos,
        String telefono,
        long totalMatriculas,
        long totalAprobados,
        long totalDesaprobados,
        long totalSinResultado
) {}
