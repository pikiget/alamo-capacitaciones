package com.cona.capacitacion.controller.curso;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.cona.capacitacion.service.InscripcionService;
import com.cona.capacitacion.service.correo.AutomatizacionInmediataService;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;

@Controller
public class InscripcionController {

	private final InscripcionService inscripcionService;
	private final WebSessionUtil web;
	private final AutomatizacionInmediataService automatizacionInmediataService;
	
	public InscripcionController(
	        InscripcionService inscripcionService,
	        WebSessionUtil web,
	        AutomatizacionInmediataService automatizacionInmediataService
	) {
	    this.inscripcionService = inscripcionService;
	    this.web = web;
	    this.automatizacionInmediataService = automatizacionInmediataService;
	}

	@PostMapping("/curso/{id}/inscripcion/confirmar")
	public String postConfirmar(@PathVariable("id") Integer idCurso,
			@RequestParam(value = "campaniaId", required = false) Integer campaniaId,
			@RequestParam(value = "declaraAportante", required = false) Boolean declaraAportante, HttpSession session,
			RedirectAttributes ra) {

		Integer idUsuario = web.getUserId(session);
		if (idUsuario == null) {
			ra.addFlashAttribute("alertType", "warning");
			ra.addFlashAttribute("alertMessage", "Tu sesión ha expirado. Inicia sesión para continuar.");
			return web.redirectToLogin("/cursos");
		}

		try {
			var result = inscripcionService.confirmar(idUsuario, idCurso, campaniaId, declaraAportante);

			if (result.created()) {
			    try {
			        automatizacionInmediataService.notificarConfirmacionInscripcion(result.registro());
			    } catch (Exception e) {
			        System.err.println("No se pudo enviar notificación de confirmación de inscripción: " + e.getMessage());
			    }
			}
			
			if (result.created()) {
				ra.addFlashAttribute("alertType", "success");
				ra.addFlashAttribute("alertMessage", "Tu inscripción fue registrada correctamente.");
			} else {
				ra.addFlashAttribute("alertType", "info");
				ra.addFlashAttribute("alertMessage", "Ya contabas con una inscripción previa en esta campaña.");
			}

			return "redirect:/cursos";

		} catch (IllegalArgumentException ex) {
			ra.addFlashAttribute("alertType", "warning");
			ra.addFlashAttribute("alertMessage", ex.getMessage());
			return "redirect:/cursos";

		} catch (IllegalStateException ex) {
			ra.addFlashAttribute("alertType", "danger");
			ra.addFlashAttribute("alertMessage", ex.getMessage());
			return "redirect:/cursos";

		} catch (DataIntegrityViolationException ex) {
			ra.addFlashAttribute("alertType", "warning");
			ra.addFlashAttribute("alertMessage",
					"No se registró la inscripción por un conflicto de datos. Intenta nuevamente.");
			return "redirect:/cursos";

		} catch (Exception ex) {
			ra.addFlashAttribute("alertType", "danger");
			ra.addFlashAttribute("alertMessage", "Ocurrió un error inesperado. Intenta más tarde.");
			return "redirect:/cursos";
		}
	}
}
