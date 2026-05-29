package com.cona.capacitacion.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "tb_curso", uniqueConstraints = @UniqueConstraint(name = "uk_curso_nombre", columnNames = "nombre_curso"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString
public class Curso {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_curso")
	@EqualsAndHashCode.Include
	private Integer idCurso;

	@NotBlank
	@Size(max = 150)
	@Column(name = "nombre_curso", nullable = false, length = 150)
	private String nombreCurso;

	@Column(name = "activo", nullable = false)
	private Boolean activo;

	// NUEVO - Para guardar ID de moodle
	@Column(name = "moodle_course_id", nullable = true)
	private Integer moodleCourseId;

}
