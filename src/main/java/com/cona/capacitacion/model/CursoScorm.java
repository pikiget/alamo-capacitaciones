package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "tb_curso_scorm")
@Getter
@Setter
@NoArgsConstructor
public class CursoScorm {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_curso_scorm")
	private Integer idCursoScorm;

	@Column(nullable = false, length = 150)
	private String nombre;

	@Lob
	@Column(columnDefinition = "TEXT")
	private String descripcion;

	@Column(length = 255)
	private String imagen;

	@Column(name = "moodle_course_id", nullable = false)
	private Integer moodleCourseId;

	@Column(nullable = false)
	private Boolean activo = true;

	@Column(name = "date_create", nullable = false)
	private LocalDateTime dateCreate;

	@PrePersist
	void prePersist() {
		if (dateCreate == null) dateCreate = LocalDateTime.now();
		if (activo == null) activo = true;
	}
}
