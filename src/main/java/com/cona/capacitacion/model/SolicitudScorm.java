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
@Table(name = "tb_solicitud_scorm")
@Getter
@Setter
@NoArgsConstructor
public class SolicitudScorm {

    public enum Estado {
        PENDIENTE, OBSERVADA, APROBADA, RECHAZADA, ERROR_TECNICO
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_solicitud_scorm")
    private Integer idSolicitudScorm;

    @Column(name = "id_usuario", nullable = false)
    private Integer idUsuario;

    @Column(name = "id_curso_scorm", nullable = false)
    private Integer idCursoScorm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Estado estado = Estado.PENDIENTE;

    @Column(name = "estado_documental_visual", length = 40)
    private String estadoDocumentalVisual;

    @Column(name = "observacion_usuario", length = 500)
    private String observacionUsuario;

    @Column(name = "observacion_admin", length = 500)
    private String observacionAdmin;

    @Column(name = "resultado_tecnico", length = 100)
    private String resultadoTecnico;

    @Column(name = "detalle_error_tecnico", length = 1000)
    private String detalleErrorTecnico;

    @Column(name = "fecha_solicitud", nullable = false)
    private LocalDateTime fechaSolicitud;

    @Column(name = "fecha_revision")
    private LocalDateTime fechaRevision;

    @Column(name = "fecha_resolucion")
    private LocalDateTime fechaResolucion;

    @Column(name = "id_admin_revisor")
    private Integer idAdminRevisor;

    @Column(name = "date_create", nullable = false)
    private LocalDateTime dateCreate;

    @Column(name = "date_update")
    private LocalDateTime dateUpdate;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (fechaSolicitud == null) fechaSolicitud = now;
        if (dateCreate == null) dateCreate = now;
        if (estado == null) estado = Estado.PENDIENTE;
    }

    @PreUpdate
    void preUpdate() {
        dateUpdate = LocalDateTime.now();
    }
}