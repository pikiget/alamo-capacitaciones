package com.cona.capacitacion.dto.empresa;

public record EmpresaContactoDto(
        Integer idContacto,
        String tipoContacto,
        String subtipoContacto,
        String valor,
        String observacion,
        String dateCreate
) {}
