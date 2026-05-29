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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(
		name = "tb_asistencia",
		uniqueConstraints = @UniqueConstraint(name = "uk_asistencia_sesion", columnNames = {"id_sesion"})
)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"nroSesion"})

public class Asistencia {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_asistencia")
    @EqualsAndHashCode.Include
	private Integer idAsistencia;
	
    
    // Relación correcta con Sesion
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_sesion", nullable = false)  // ← FK real en la BD
    private Sesion sesion;

    
    public enum Estado { A, F, T }

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = true)
    private Estado estado;
    
    
    @Column(name = "date_create", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime dateCreate;
    
    @Column(name = "date_update", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime dateUpdate;
    
    @Column(name = "user_create", nullable = true)
    private String userCreate;
    
    @Column(name = "user_update", nullable = true)
    private String userUpdate;
    
}
