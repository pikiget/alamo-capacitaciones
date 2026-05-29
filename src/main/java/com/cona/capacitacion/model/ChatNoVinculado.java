package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Correo entrante que no pudo vincularse a ningún chat existente.
 * Se guarda por usuario (si se identifica) para la bandeja general.
 * Tabla: tb_chat_no_vinculado
 */
@Entity
@Table(name = "tb_chat_no_vinculado")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class ChatNoVinculado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_no_vinculado")
    private Long idNoVinculado;

    @Column(name = "correo_origen", nullable = false, length = 150)
    private String correoOrigen;

    /** id_usuario en tb_usuario si se pudo identificar. */
    @Column(name = "id_usuario")
    private Integer idUsuario;

    /** id_registro si se pudo parcialmente asociar. */
    @Column(name = "id_registro")
    private Integer idRegistro;

    @Column(length = 200)
    private String asunto;

    @Lob
    @Column(name = "cuerpo_html", columnDefinition = "MEDIUMTEXT")
    private String cuerpoHtml;

    @Lob
    @Column(name = "cuerpo_texto", columnDefinition = "TEXT")
    private String cuerpoTexto;

    @Column(name = "message_id", length = 500)
    private String messageId;

    @Column(name = "in_reply_to", length = 500)
    private String inReplyTo;

    @Column(name = "fecha_mensaje", nullable = false)
    private LocalDateTime fechaMensaje;

    @Column(name = "imap_uid")
    private Long imapUid;

    @Column(nullable = false)
    @Builder.Default
    private boolean leido = false;

    @Column(name = "date_create", nullable = false)
    private LocalDateTime dateCreate;

    @PrePersist
    void prePersist() {
        if (dateCreate == null) dateCreate = LocalDateTime.now();
    }
}
