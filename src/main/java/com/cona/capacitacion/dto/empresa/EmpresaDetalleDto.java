package com.cona.capacitacion.dto.empresa;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EmpresaDetalleDto {

    private Integer idEmpresa;
    private String ruc;
    private String empresaNombre;
    private String empresaNombreComercial;
    private String empresaDireccion;
    private String empresaEstado;
    private String empresaCondicion;
    private String empresaDepartamento;
    private String empresaProvincia;
    private String empresaDistrito;
    private String empresaUbigeo;
    private String empresaTelefono;
    private String empresaCorreo;
    private String empresaRepresentanteLegal;
    private String empresaPaginaWeb;
    private String observacion;
    private LocalDateTime dateCreate;
    private LocalDateTime dateUpdate;
    private Integer userCreate;
    private Integer userUpdate;

    /**
     * Percentage of completeness based on 8 key fields:
     * empresaNombre, empresaTelefono, empresaCorreo, empresaRepresentanteLegal,
     * empresaEstado, empresaCondicion, empresaDepartamento, empresaProvincia
     */
    private Integer completitudPct;
}
