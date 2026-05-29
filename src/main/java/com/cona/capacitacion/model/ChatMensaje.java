package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Mensaje individual dentro de un chat de correo.
 * Tabla: tb_chat_mensaje
 */
@Entity
@Table(name = "tb_chat_mensaje")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class ChatMensaje {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_mensaje")
    private Long idMensaje;

    @Column(name = "id_chat", nullable = false)
    private Integer idChat;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DireccionMensaje direccion;

    @Column(length = 200)
    private String remitente;

    @Lob
    @Column(name = "cuerpo_html", columnDefinition = "MEDIUMTEXT")
    private String cuerpoHtml;

    @Lob
    @Column(name = "cuerpo_texto", columnDefinition = "TEXT")
    private String cuerpoTexto;

    @Column(name = "fecha_mensaje", nullable = false)
    private LocalDateTime fechaMensaje;

    @Column(name = "leido_admin", nullable = false)
    @Builder.Default
    private boolean leidoAdmin = true;

    /** RFC Message-ID del correo enviado/recibido. */
    @Column(name = "message_id", length = 500)
    private String messageId;

    @Column(name = "in_reply_to", length = 500)
    private String inReplyTo;

    @Lob
    @Column(name = "references_header", columnDefinition = "TEXT")
    private String referencesHeader;

    /** FK a tb_seg_correo_envio (solo mensajes SALIENTES). */
    @Column(name = "id_correo_envio")
    private Long idCorreoEnvio;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_envio")
    private EstadoEnvioMensaje estadoEnvio;

    @Column(name = "provider_id", length = 120)
    private String providerId;

    @Column(name = "error_envio", length = 500)
    private String errorEnvio;

    /** UID IMAP para evitar duplicados en sincronización (solo ENTRANTES). */
    @Column(name = "imap_uid")
    private Long imapUid;

    @Column(name = "date_create", nullable = false)
    private LocalDateTime dateCreate;

    @PrePersist
    void prePersist() {
        if (dateCreate == null) dateCreate = LocalDateTime.now();
        if (fechaMensaje == null) fechaMensaje = LocalDateTime.now();
    }

    public enum DireccionMensaje {
        SALIENTE, ENTRANTE
    }

    public enum EstadoEnvioMensaje {
        ENVIADO, ERROR
    }
}
