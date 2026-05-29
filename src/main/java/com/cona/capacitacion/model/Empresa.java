package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "tb_empresa")
@Getter
@Setter
@NoArgsConstructor
public class Empresa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_empresa")
    private Integer idEmpresa;

    @Column(name = "ruc", columnDefinition = "CHAR(11)", nullable = false, unique = true)
    private String ruc;

    @Column(name = "empresa_nombre", length = 200)
    private String empresaNombre;

    @Column(name = "empresa_nombre_comercial", length = 200)
    private String empresaNombreComercial;

    @Column(name = "empresa_direccion", length = 250)
    private String empresaDireccion;

    @Column(name = "empresa_estado", length = 50)
    private String empresaEstado;

    @Column(name = "empresa_condicion", length = 50)
    private String empresaCondicion;

    @Column(name = "empresa_departamento", length = 100)
    private String empresaDepartamento;

    @Column(name = "empresa_provincia", length = 100)
    private String empresaProvincia;

    @Column(name = "empresa_distrito", length = 100)
    private String empresaDistrito;

    @Column(name = "empresa_ubigeo", columnDefinition = "CHAR(6)")
    private String empresaUbigeo;

    @Column(name = "empresa_telefono", length = 30)
    private String empresaTelefono;

    @Column(name = "empresa_correo", length = 150)
    private String empresaCorreo;

    @Column(name = "empresa_representante_legal", length = 200)
    private String empresaRepresentanteLegal;

    @Column(name = "empresa_pagina_web", length = 255)
    private String empresaPaginaWeb;

    @Column(name = "observacion", length = 255)
    private String observacion;

    @Column(name = "date_create", nullable = false)
    private LocalDateTime dateCreate;

    @Column(name = "date_update")
    private LocalDateTime dateUpdate;

    @Column(name = "user_create")
    private Integer userCreate;

    @Column(name = "user_update")
    private Integer userUpdate;

    @PrePersist
    public void prePersist() {
        if (dateCreate == null) {
            dateCreate = LocalDateTime.now();
        }
    }

    @PreUpdate
    public void preUpdate() {
        dateUpdate = LocalDateTime.now();
    }
}
