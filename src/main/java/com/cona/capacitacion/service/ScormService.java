package com.cona.capacitacion.service;
/*
import com.cona.capacitacion.model.CursoScorm;
import com.cona.capacitacion.model.InscripcionScorm;
import com.cona.capacitacion.repository.ICursoScormRepository;
import com.cona.capacitacion.repository.IInscripcionScormRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;


@Service
@RequiredArgsConstructor
public class ScormService {

	private final ICursoScormRepository cursoScormRepo;
	private final IInscripcionScormRepository inscripcionScormRepo;
	private final IUsuarioRepository usuarioRepo;
	private final MoodleClient moodleClient;

	public List<CursoScorm> listarCursos() {
		return cursoScormRepo.findByActivoTrueOrderByIdCursoScorm();
	}

	public List<InscripcionScorm> listarMisInscripciones(Integer idUsuario) {
		return inscripcionScormRepo.findByIdUsuario(idUsuario);
	}

	public Optional<InscripcionScorm> buscarInscripcion(Integer idUsuario, Integer idCursoScorm) {
		return inscripcionScormRepo.findByIdUsuarioAndIdCursoScorm(idUsuario, idCursoScorm);
	}

	@Transactional
	public InscripcionScorm inscribir(Integer idUsuario, Integer idCursoScorm) {
		// Verificar que no esté ya inscrito
		if (inscripcionScormRepo.findByIdUsuarioAndIdCursoScorm(idUsuario, idCursoScorm).isPresent()) {
			throw new IllegalStateException("Ya estás inscrito en este curso.");
		}

		CursoScorm curso = cursoScormRepo.findById(idCursoScorm)
				.orElseThrow(() -> new IllegalArgumentException("Curso no encontrado."));

		if (!Boolean.TRUE.equals(curso.getActivo())) {
			throw new IllegalStateException("El curso no está disponible.");
		}

		// Crear inscripción
		InscripcionScorm ins = new InscripcionScorm();
		ins.setIdUsuario(idUsuario);
		ins.setIdCursoScorm(idCursoScorm);
		ins.setEstado(InscripcionScorm.Estado.ACTIVA);
		inscripcionScormRepo.save(ins);

		// Enrolar en Moodle (fallo silencioso — no rompe la inscripción)
		try {
			var usuario = usuarioRepo.findById(idUsuario).orElse(null);
			if (usuario != null && usuario.getMoodleUserId() != null && curso.getMoodleCourseId() != null) {
				moodleClient.enrolUserToCourse(usuario.getMoodleUserId(), curso.getMoodleCourseId());
			}
		} catch (Exception ex) {
			System.err.println("Advertencia: no se pudo enrolar en Moodle para SCORM: " + ex.getMessage());
		}

		return ins;
	}
}
*/
