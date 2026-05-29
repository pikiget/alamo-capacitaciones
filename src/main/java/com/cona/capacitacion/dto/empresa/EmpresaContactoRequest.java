package com.cona.capacitacion.dto.empresa;

public record EmpresaContactoRequest(
        String tipoContacto,
        String subtipoContacto,
        String valor,
        String observacion
) {}
