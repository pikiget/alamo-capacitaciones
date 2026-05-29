package com.cona.capacitacion.controller.usuario;

import com.cona.capacitacion.dto.scorm.InscripcionScormUsuarioDto;
import com.cona.capacitacion.model.Matricula;
import com.cona.capacitacion.model.Registro;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.usuarioportal.MisInscripcionesService;
import com.cona.capacitacion.web.util.WebSessionUtil;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Controller
@RequiredArgsConstructor
public class MisInscripcionesController {

	private final IUsuarioRepository usuarioRepo;
	private final WebSessionUtil web;
	private final MisInscripcionesService misInscripcionesService;

	@GetMapping("/mis-inscripciones")
	public String misInscripciones(HttpSession session, Model model) {
		Integer uid = web.getUserId(session);

		if (uid == null) {
			web.invalidate(session);
			return web.redirectToLogin("/mis-inscripciones");
		}

		var usuarioOpt = usuarioRepo.findById(uid);
		if (usuarioOpt.isEmpty()) {
			web.invalidate(session);
			return web.redirectToLogin("/mis-inscripciones");
		}

		List<Registro> registrosCapeco = misInscripcionesService.listarRegistrosCapeco(uid);
		Map<Integer, Optional<Matricula>> matriculaPorRegistro = misInscripcionesService
				.obtenerMatriculasPorRegistro(registrosCapeco);

		List<InscripcionScormUsuarioDto> inscripcionesScorm = misInscripcionesService.listarInscripcionesScorm(uid);

		long totalCapeco = registrosCapeco.size();
		long totalCapecoAprobados = misInscripcionesService.contarCapecoAprobados(registrosCapeco);

		long totalScorm = inscripcionesScorm.size();
		long totalScormCompletados = misInscripcionesService.contarScormCompletados(inscripcionesScorm);

		model.addAttribute("registrosCapeco", registrosCapeco);
		model.addAttribute("matriculaPorRegistro", matriculaPorRegistro);

		model.addAttribute("inscripcionesScorm", inscripcionesScorm);
		model.addAttribute("mostrarTabScorm", !inscripcionesScorm.isEmpty());

		model.addAttribute("totalInscripciones", totalCapeco + totalScorm);
		model.addAttribute("totalAprobados", totalCapecoAprobados + totalScormCompletados);

		return "usuario/misInscripciones";
	}
}