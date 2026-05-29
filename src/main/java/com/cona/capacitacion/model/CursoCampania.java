package com.cona.capacitacion.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "tb_curso_campania", uniqueConstraints = @UniqueConstraint(name = "uk_curso_en_campania", columnNames = {
		"id_curso", "id_campania" }))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = { "curso", "campania" })
public class CursoCampania {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_curso_campania")
	@EqualsAndHashCode.Include
	private Integer idCursoCampania;

	// Relación con Curso
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_curso", nullable = false)
	private Curso curso;

	// Relación con Campaña
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_campania", nullable = false)
	private Campania campania;
}
