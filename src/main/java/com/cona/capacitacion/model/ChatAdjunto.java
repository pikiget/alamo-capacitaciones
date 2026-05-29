package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Adjunto de un mensaje de chat de correo.
 * El archivo físico se almacena en el filesystem (archivo_path).
 * Tabla: tb_chat_adjunto
 */
@Entity
@Table(name = "tb_chat_adjunto")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class ChatAdjunto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_adjunto")
    private Integer idAdjunto;

    @Column(name = "id_mensaje", nullable = false)
    private Long idMensaje;

    @Column(nullable = false, length = 255)
    private String filename;

    @Column(name = "content_type", length = 100)
    private String contentType;

    /** Tamaño en bytes. */
    private Long tamanio;

    /** Ruta relativa o absoluta al archivo en el filesystem. */
    @Column(name = "archivo_path", nullable = false, length = 300)
    private String archivoPath;

    @Column(name = "date_create", nullable = false)
    private LocalDateTime dateCreate;

    @PrePersist
    void prePersist() {
        if (dateCreate == null) dateCreate = LocalDateTime.now();
    }
}
