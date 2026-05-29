package com.cona.capacitacion.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "tb_registro")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"usuario", "campania", "cursoCampania"})
public class Registro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_registro")
    @EqualsAndHashCode.Include
    private Integer idRegistro;

    // Relación con Usuario
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    // Relación con Campania
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_campania", nullable = false)
    private Campania campania;

    // Relación con CursoCampania
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_curso_campania", nullable = false)
    private CursoCampania cursoCampania;

    public enum Estado {
        PRE_REGISTRADO,
        APROBADO,
        RECHAZADO
    }

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false)
    private Estado estado;

    @Column(name = "date_create", columnDefinition = "DATETIME", nullable = false)
    private LocalDateTime dateCreate;

    @Column(name = "date_update", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime dateUpdate;

    @Column(name = "user_create", nullable = true)
    private Integer userCreate;

    @Column(name = "user_update", nullable = true)
    private Integer userUpdate;

    @PrePersist
    public void prePersistDefaults() {
        if (estado == null) estado = Estado.PRE_REGISTRADO;
        if (dateCreate == null) dateCreate = LocalDateTime.now();
    }
    
    
	@Column(name = "id_grupo", nullable = true)
	private Integer idGrupo;

	/** Declaración del usuario: si es aportante (true) o no (false). Null si no declaró. */
	@Column(name = "declara_aportante", nullable = true)
	private Boolean declaraAportante;
}
