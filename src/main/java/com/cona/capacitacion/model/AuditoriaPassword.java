package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "tb_auditoria_password")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AuditoriaPassword {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @Column(length = 200)
    private String correo;

    /** RESET_SOLICITADO | RESET_COMPLETADO | CAMBIO_MANUAL | TOKEN_EXPIRADO | TOKEN_INVALIDO */
    @Column(nullable = false, length = 50)
    private String accion;

    @Column(length = 45)
    private String ip;

    @Column(name = "user_agent", length = 500)
    private String userAgent;

    @Column(length = 500)
    private String detalle;

    @Column(nullable = false)
    private LocalDateTime fecha;

    @PrePersist
    protected void prePersist() {
        if (fecha == null) fecha = LocalDateTime.now();
    }
}