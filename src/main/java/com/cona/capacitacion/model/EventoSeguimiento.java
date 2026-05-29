package com.cona.capacitacion.model;

import java.time.LocalDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "tb_evento_seguimiento")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"registro", "admin"})

public class EventoSeguimiento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_evento")
    @EqualsAndHashCode.Include
    private Long idEvento;

    // ====== Relación con Registro (CASO) ======
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_registro", nullable = false)
    private Registro registro;

    // ====== Admin responsable (puede ser null si es evento de sistema) ======
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_admin", nullable = true)
    private Usuario admin;

    // ====== Clasificación del evento ======
    @Column(name = "tipo_evento", nullable = false, length = 60)
    private String tipoEvento;

    public enum Categoria {
        CONTACTO, PROCESO, DOCUMENTO, ZOOM, ASISTENCIA, ACADEMICO, SISTEMA
    }

    @Enumerated(EnumType.STRING)
    @Column(name = "categoria", nullable = false, length = 20)
    private Categoria categoria;

    public enum Canal {
        WSP, SMS, CORREO, LLAMADA, PRESENCIAL, SISTEMA, OTRO
    }

    @Enumerated(EnumType.STRING)
    @Column(name = "canal", nullable = false, length = 15)
    private Canal canal;

    public enum Direccion {
        SALIENTE, ENTRANTE, N_A
    }

    @Enumerated(EnumType.STRING)
    @Column(name = "direccion", nullable = false, length = 10)
    private Direccion direccion;

    public enum Resultado {
        CONTESTO, NO_CONTESTO, NO_APLICA, ENVIADO, RESPONDIO, NO_RESPONDIO, FALLO, CONFIRMADO, N_A
    }

    @Enumerated(EnumType.STRING)
    @Column(name = "resultado", nullable = false, length = 15)
    private Resultado resultado;

    @Column(name = "detalle", nullable = true, length = 500)
    private String detalle;

    @Column(name = "fecha_evento", columnDefinition = "DATETIME", nullable = false)
    private LocalDateTime fechaEvento;

    
    @Column(name = "intento", nullable = true)
    private Integer intento;
    
    @Column(name = "ref", nullable = true, length = 60)
    private String ref;
    
    
    @Column(name = "date_create", columnDefinition = "DATETIME", nullable = false)
    private LocalDateTime dateCreate;

    @Column(name = "date_update", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime dateUpdate;

    @Column(name = "user_create", nullable = true)
    private Integer userCreate;

    @Column(name = "user_update", nullable = true)
    private Integer userUpdate;

    @PrePersist
    public void prePersistDefaults() {
        if (categoria == null) categoria = Categoria.CONTACTO;

        // Si no viene canal, inferimos:
        if (canal == null) canal = (categoria == Categoria.SISTEMA) ? Canal.SISTEMA : Canal.OTRO;

        if (direccion == null) direccion = Direccion.N_A;
        if (resultado == null) resultado = Resultado.N_A;

        if (fechaEvento == null) fechaEvento = LocalDateTime.now();
        if (dateCreate == null) dateCreate = LocalDateTime.now();
    }
}

