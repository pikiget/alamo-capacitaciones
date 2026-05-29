package com.cona.capacitacion.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "tb_certificado_scorm")
@Getter
@Setter
@NoArgsConstructor
public class CertificadoScorm {

    public enum Estado {
        EMITIDO, ANULADO, REEMPLAZADO
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_certificado_scorm")
    private Integer idCertificadoScorm;

    @Column(name = "id_inscripcion_scorm", nullable = false)
    private Integer idInscripcionScorm;

    @Column(name = "id_usuario", nullable = false)
    private Integer idUsuario;

    @Column(name = "id_curso_scorm", nullable = false)
    private Integer idCursoScorm;

    @Column(name = "codigo_certificado", nullable = false, length = 80)
    private String codigoCertificado;

    @Column(name = "nombre_archivo", nullable = false, length = 255)
    private String nombreArchivo;

    @Column(name = "ruta_archivo", nullable = false, length = 500)
    private String rutaArchivo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Estado estado = Estado.EMITIDO;

    @Column(name = "fecha_emision", nullable = false)
    private LocalDateTime fechaEmision;

    @Column(name = "date_create", nullable = false)
    private LocalDateTime dateCreate;

    @Column(name = "date_update")
    private LocalDateTime dateUpdate;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (fechaEmision == null) fechaEmision = now;
        if (dateCreate == null) dateCreate = now;
        if (estado == null) estado = Estado.EMITIDO;
    }

    @PreUpdate
    void preUpdate() {
        dateUpdate = LocalDateTime.now();
    }
}