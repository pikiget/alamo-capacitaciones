package com.cona.capacitacion.model;

import lombok.Data;

@Data
public class RegistroUsuarioForm {
    private String nombres;
    private String apellidoPaterno;
    private String apellidoMaterno;
    private String dni;
    private String correo;
    private String telefono;
    private String sexo;

    private Integer cargoId;
    private Integer departamentoId;
    private Integer provinciaId;
    private Integer distritoId;
    
    private Boolean esAportante;

    private String password;
}