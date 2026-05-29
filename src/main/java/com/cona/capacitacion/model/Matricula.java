package com.cona.capacitacion.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "tb_matricula")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"registro", "usuario", "cursoCampania"})
public class Matricula {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_matricula")
    @EqualsAndHashCode.Include
    private Integer idMatricula;

    // Relación con Registro
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_registro", nullable = false)
    private Registro registro;

    // Relación con Usuario
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    // Relación con CursoCampania
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_curso_campania", nullable = false)
    private CursoCampania cursoCampania;

    // Grupo al que pertenece esta matrícula (FK real, reemplaza codigo_grupo de texto)
    @Column(name = "id_grupo", nullable = true)
    private Integer idGrupo;

    @NotBlank
    @Size(max = 50)
    @Column(name = "codigo_matricula", nullable = false, length = 50)
    private String codigoMatricula;

    public enum Estado { VIGENTE, CANCELADO, CULMINADO }

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false)
    private Estado estado;

    // inicio_clase DATE NULL
    @Column(name = "inicio_clase", nullable = true)
    private LocalDate inicioClase;

    // termino_clase DATE NULL
    @Column(name = "termino_clase", nullable = true)
    private LocalDate terminoClase;

    // fecha_matricula DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
    @Column(name = "fecha_matricula", columnDefinition = "DATETIME", nullable = false)
    private LocalDateTime fechaMatricula;

    // date_create DATETIME NULL
    @Column(name = "date_create", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime dateCreate;

    @Column(name = "date_update", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime dateUpdate;

    @Column(name = "user_create", nullable = true)
    private Integer userCreate;

    @Column(name = "user_update", nullable = true)
    private Integer userUpdate;

    @PrePersist
    public void prePersistDefaults() {
        if (estado == null) estado = Estado.VIGENTE;
        if (fechaMatricula == null) fechaMatricula = LocalDateTime.now();
        if (dateCreate == null) dateCreate = LocalDateTime.now();
    }
}

