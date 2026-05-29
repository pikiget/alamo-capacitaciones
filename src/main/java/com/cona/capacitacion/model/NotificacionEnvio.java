package com.cona.capacitacion.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "tb_notificacion_envio")
public class NotificacionEnvio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_notificacion_envio")
    private Integer idNotificacionEnvio;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_notificacion", nullable = false, length = 80)
    private TipoNotificacion tipoNotificacion;

    @Enumerated(EnumType.STRING)
    @Column(name = "canal", nullable = false, length = 30)
    private CanalNotificacion canal = CanalNotificacion.EMAIL;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 30)
    private EstadoNotificacion estado = EstadoNotificacion.PENDIENTE;

    @Column(name = "destinatario", nullable = false, length = 180)
    private String destinatario;

    @Column(name = "asunto", nullable = false, length = 250)
    private String asunto;

    @Column(name = "cuerpo", columnDefinition = "MEDIUMTEXT")
    private String cuerpo;

    @Column(name = "es_html", nullable = false)
    private Boolean esHtml = false;

    @Column(name = "sender_key", length = 80)
    private String senderKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "id_usuario",
        foreignKey = @ForeignKey(name = "fk_notificacion_usuario")
    )
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "id_registro",
        foreignKey = @ForeignKey(name = "fk_notificacion_registro")
    )
    private Registro registro;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "id_matricula",
        foreignKey = @ForeignKey(name = "fk_notificacion_matricula")
    )
    private Matricula matricula;

    @Column(name = "referencia_tipo", length = 80)
    private String referenciaTipo;

    @Column(name = "referencia_id")
    private Integer referenciaId;

    @Column(name = "dedupe_key", nullable = false, unique = true, length = 180)
    private String dedupeKey;

    @Column(name = "provider", length = 50)
    private String provider = "SENDGRID";

    @Column(name = "provider_id", length = 180)
    private String providerId;

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(name = "intentos", nullable = false)
    private Integer intentos = 0;

    @Column(name = "ultimo_error", columnDefinition = "TEXT")
    private String ultimoError;

    @Column(name = "fecha_programada")
    private LocalDateTime fechaProgramada;

    @Column(name = "fecha_envio")
    private LocalDateTime fechaEnvio;

    @Column(name = "date_create", nullable = false, updatable = false)
    private LocalDateTime dateCreate;

    @Column(name = "date_update")
    private LocalDateTime dateUpdate;

    public enum TipoNotificacion {

        CONFIRMACION_REGISTRO,
        CONFIRMACION_PRIMER_ACCESO,
        CONFIRMACION_MATRICULA,
        
        SOLICITUD_DOCUMENTOS,
        DOCUMENTO_APROBADO,
        DOCUMENTO_OBSERVADO,

        RECORDATORIO_REGISTRO_1_DIA,
        RECORDATORIO_DOCUMENTOS_2_DIAS,

        ENVIO_ENLACE_ZOOM,
        RECORDATORIO_INGRESO_ZOOM,

        NOTIFICACION_ASISTENCIA,
        NOTIFICACION_INASISTENCIA
    }

    public enum CanalNotificacion {
        EMAIL,
        SMS,
        WHATSAPP,
        SISTEMA
    }
    
    public enum EstadoNotificacion {
        PENDIENTE,
        ENVIADO,
        ERROR,
        OMITIDO,
        CANCELADO
    }
    
    @PrePersist
    public void prePersist() {
        if (dateCreate == null) {
            dateCreate = LocalDateTime.now();
        }

        if (canal == null) {
            canal = CanalNotificacion.EMAIL;
        }

        if (estado == null) {
            estado = EstadoNotificacion.PENDIENTE;
        }

        if (esHtml == null) {
            esHtml = false;
        }

        if (provider == null || provider.isBlank()) {
            provider = "SENDGRID";
        }

        if (intentos == null) {
            intentos = 0;
        }
    }

    @PreUpdate
    public void preUpdate() {
        dateUpdate = LocalDateTime.now();
    }
}