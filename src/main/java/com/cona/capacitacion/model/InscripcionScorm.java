package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "tb_inscripcion_scorm")
@Getter
@Setter
@NoArgsConstructor
public class InscripcionScorm {

    public enum Estado {
        ACTIVA, EN_CURSO, COMPLETADA, APROBADA, DESAPROBADA, VENCIDA, ANULADA
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_inscripcion_scorm")
    private Integer idInscripcionScorm;

    @Column(name = "id_usuario", nullable = false)
    private Integer idUsuario;

    @Column(name = "id_curso_scorm", nullable = false)
    private Integer idCursoScorm;

    @Column(name = "id_solicitud_scorm")
    private Integer idSolicitudScorm;

    @Column(name = "moodle_user_id_snapshot")
    private Integer moodleUserIdSnapshot;

    @Column(name = "moodle_course_id_snapshot")
    private Integer moodleCourseIdSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Estado estado = Estado.ACTIVA;

    @Column(name = "fecha_habilitacion_inicio")
    private LocalDateTime fechaHabilitacionInicio;

    @Column(name = "fecha_habilitacion_fin")
    private LocalDateTime fechaHabilitacionFin;

    @Column(name = "fecha_ultimo_acceso")
    private LocalDateTime fechaUltimoAcceso;

    @Column(name = "progreso_porcentaje", precision = 5, scale = 2)
    private BigDecimal progresoPorcentaje;

    @Column(name = "nota_final", precision = 5, scale = 2)
    private BigDecimal notaFinal;

    @Column(name = "aprobado")
    private Boolean aprobado;

    @Column(name = "fecha_finalizacion")
    private LocalDateTime fechaFinalizacion;

    @Column(name = "ultimo_estado_sync", length = 100)
    private String ultimoEstadoSync;

    @Column(name = "date_create", nullable = false)
    private LocalDateTime dateCreate;

    @Column(name = "date_update")
    private LocalDateTime dateUpdate;

    @PrePersist
    void prePersist() {
        if (dateCreate == null) dateCreate = LocalDateTime.now();
        if (estado == null) estado = Estado.ACTIVA;
    }

    @PreUpdate
    void preUpdate() {
        dateUpdate = LocalDateTime.now();
    }
}