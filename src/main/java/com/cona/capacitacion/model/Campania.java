package com.cona.capacitacion.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "tb_campania")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString

public class Campania {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_campania")
	@EqualsAndHashCode.Include
	private Integer idCampania;

	@NotBlank
	@Size(max = 50)
	@Column(name = "codigo_campania", nullable = false, length = 50)
	private String codigoCampania;

	@Column(name = "anio", nullable = false)
	private int anio;

	@Column(name = "fecha_inicio")
	private LocalDate fechaInicio;

	@Column(name = "fecha_fin")
	private LocalDate fechaFin;

	public enum Estado {
		PLANIFICADA, ACTIVA, CERRADA
	}

	@Enumerated(EnumType.STRING)
	@Column(name = "estado", nullable = false)
	private Estado estado;

	@Column(name = "date_create", columnDefinition = "DATETIME", nullable = false)
	private LocalDateTime dateCreate;

	@Column(name = "date_update", columnDefinition = "DATETIME", nullable = true)
	private LocalDateTime dateUpdate;

	@Column(name = "user_create", nullable = true)
	private String userCreate;

	@Column(name = "user_update", nullable = true)
	private String userUpdate;

	@PrePersist
	public void prePersistDefaults() {
		if (estado == null)
			estado = Estado.PLANIFICADA;
		if (dateCreate == null)
			dateCreate = LocalDateTime.now();
	}

}
