package com.cona.capacitacion.service.usuarioportal;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.cona.capacitacion.dto.scorm.InscripcionScormUsuarioDto;
import com.cona.capacitacion.model.CursoScorm;
import com.cona.capacitacion.model.InscripcionScorm;
import com.cona.capacitacion.model.Matricula;
import com.cona.capacitacion.model.Registro;
import com.cona.capacitacion.repository.ICursoScormRepository;
import com.cona.capacitacion.repository.IInscripcionScormRepository;
import com.cona.capacitacion.repository.IMatriculaRepository;
import com.cona.capacitacion.repository.IRegistroRepository;

import lombok.RequiredArgsConstructor;
import java.util.LinkedHashMap;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class MisInscripcionesService {

	private final IRegistroRepository registroRepo;
	private final IMatriculaRepository matriculaRepo;
	private final IInscripcionScormRepository inscripcionScormRepo;
	private final ICursoScormRepository cursoScormRepo;

	public List<Registro> listarRegistrosCapeco(Integer idUsuario) {
		return registroRepo.findByUsuario_IdUsuarioOrderByDateCreateDesc(idUsuario);
	}

	public Map<Integer, Optional<Matricula>> obtenerMatriculasPorRegistro(List<Registro> registros) {
		Map<Integer, Optional<Matricula>> out = new LinkedHashMap<>();

		for (Registro r : registros) {
			out.put(r.getIdRegistro(), matriculaRepo.findByRegistro_IdRegistro(r.getIdRegistro()));
		}

		return out;
	}

	public List<InscripcionScormUsuarioDto> listarInscripcionesScorm(Integer idUsuario) {
		return inscripcionScormRepo.findByIdUsuarioOrderByDateCreateDesc(idUsuario).stream().map(this::toScormDto).toList();
	}

	public long contarCapecoAprobados(List<Registro> registros) {
		return registros.stream().filter(r -> r.getEstado() == Registro.Estado.APROBADO).count();
	}

	public long contarScormCompletados(List<InscripcionScormUsuarioDto> scorm) {
		return scorm.stream().filter(i -> "COMPLETADA".equals(i.getEstado()) || Boolean.TRUE.equals(i.getAprobado())).count();
	}

	private InscripcionScormUsuarioDto toScormDto(InscripcionScorm ins) {
		CursoScorm curso = cursoScormRepo.findById(ins.getIdCursoScorm()).orElse(null);

		return InscripcionScormUsuarioDto.builder().idInscripcionScorm(ins.getIdInscripcionScorm())
				.nombreCurso(curso != null ? curso.getNombre() : "Curso SCORM")
				.estado(ins.getEstado() != null ? ins.getEstado().name() : null).fechaInscripcion(ins.getDateCreate())
				.fechaHabilitacionInicio(ins.getFechaHabilitacionInicio())
				.fechaHabilitacionFin(ins.getFechaHabilitacionFin()).progresoPorcentaje(ins.getProgresoPorcentaje())
				.aprobado(ins.getAprobado()).fechaFinalizacion(ins.getFechaFinalizacion()).build();
	}
}