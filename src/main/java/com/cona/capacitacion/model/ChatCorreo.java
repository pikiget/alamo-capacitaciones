package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Conversación/chat de correo vinculada a un registro.
 * Tabla: tb_chat_correo
 */
@Entity
@Table(name = "tb_chat_correo")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class ChatCorreo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_chat")
    private Integer idChat;

    @Column(name = "id_registro", nullable = false)
    private Integer idRegistro;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_proceso", nullable = false, length = 60)
    private TipoProceso tipoProceso;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoChat estado;

    @Column(name = "asunto_hilo", nullable = false, length = 200)
    private String asuntoHilo;

    /** Correo del usuario al momento de crear el chat (puede cambiar después). */
    @Column(name = "correo_usuario", nullable = false, length = 150)
    private String correoUsuario;

    @Column(name = "fecha_ultimo_mensaje")
    private LocalDateTime fechaUltimoMensaje;

    @Column(name = "ultimo_mensaje_preview", length = 250)
    private String ultimoMensajePreview;

    @Column(name = "no_leidos_admin", nullable = false)
    @Builder.Default
    private int noLeidosAdmin = 0;

    @Column(name = "total_adjuntos", nullable = false)
    @Builder.Default
    private int totalAdjuntos = 0;

    @Column(name = "date_create", nullable = false)
    private LocalDateTime dateCreate;

    @Column(name = "date_update")
    private LocalDateTime dateUpdate;

    @Column(name = "user_create")
    private Integer userCreate;

    @Column(name = "user_update")
    private Integer userUpdate;

    @PrePersist
    void prePersist() {
        if (dateCreate == null) dateCreate = LocalDateTime.now();
        if (estado == null)     estado     = EstadoChat.PENDIENTE_USUARIO;
    }
}
