package com.cona.capacitacion.dto.empresa;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EmpresaListadoDto {

    private Integer idEmpresa;
    private String ruc;
    private String empresaNombre;
    private String empresaNombreComercial;
    private String empresaEstado;
    private String empresaCondicion;
    private String empresaDepartamento;
    private String empresaProvincia;
    private String empresaDistrito;
    private String empresaTelefono;
    private String empresaCorreo;
    private String empresaRepresentanteLegal;
    private Long trabajadoresCount;
    private String dateCreate;
}
