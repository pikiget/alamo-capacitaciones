package com.cona.capacitacion.dto.empresa;

public record EmpresaEditRequest(
        String empresaNombre,
        String empresaNombreComercial,
        String empresaDireccion,
        String empresaEstado,
        String empresaCondicion,
        String empresaDepartamento,
        String empresaProvincia,
        String empresaDistrito,
        String empresaUbigeo,
        String empresaTelefono,
        String empresaCorreo,
        String empresaRepresentanteLegal,
        String empresaPaginaWeb,
        String observacion
) {}
