package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "tb_password_reset_token")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PasswordResetToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @Column(nullable = false, unique = true, length = 64)
    private String token;

    @Column(name = "expira_en", nullable = false)
    private LocalDateTime expiraEn;

    @Column(nullable = false)
    private boolean usado = false; 

    @Column(name = "ip_solicitante", length = 45)
    private String ipSolicitante;

    @Column(name = "date_create", nullable = false)
    private LocalDateTime dateCreate;

    @PrePersist
    protected void prePersist() {
        if (dateCreate == null) dateCreate = LocalDateTime.now();
    }

    public boolean estaVigente() {
        return !usado && LocalDateTime.now().isBefore(expiraEn);
    }
}