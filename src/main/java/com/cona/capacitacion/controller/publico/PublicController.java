package com.cona.capacitacion.controller.publico;

import com.cona.capacitacion.model.Campania;
import com.cona.capacitacion.repository.ICampaniaRepository;
import com.cona.capacitacion.repository.IRegistroRepository;
import com.cona.capacitacion.web.util.WebSessionUtil;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import jakarta.servlet.http.HttpSession;

@Controller
public class PublicController {

	private final ICampaniaRepository campaniaRepo;
	private final IRegistroRepository registroRepo;
	private final WebSessionUtil web;

	public PublicController(ICampaniaRepository campaniaRepo, IRegistroRepository registroRepo, WebSessionUtil web) {
		this.campaniaRepo = campaniaRepo;
		this.registroRepo = registroRepo;
		this.web = web;
	}

	@GetMapping("/cursos")
	public String verCursos(HttpSession session, Model model) {
		Campania campaniaActiva = campaniaRepo.findActivaOrderByAnioDesc().stream().findFirst().orElse(null);
		model.addAttribute("campaniaActiva", campaniaActiva);

		// Verificar si el usuario ya tiene un registro en la campaña activa
		Integer uid = web.getUserId(session);
		boolean yaInscrito = false;
		if (uid != null && campaniaActiva != null) {
			yaInscrito = registroRepo
					.findByUsuario_IdUsuarioAndCampania_IdCampania(uid, campaniaActiva.getIdCampania())
					.isPresent();
		}
		model.addAttribute("yaInscrito", yaInscrito);

		return "cursos";
	}

	@GetMapping("/cargarInicio")
	public String cargarInicio(HttpSession session, Model model) {
	    if (web.isLogged(session)) {
	        String rol = (String) session.getAttribute("usuarioRol");

	        if ("ADMIN".equals(rol)) {
	            return "redirect:/admin";
	        }

	        return "redirect:/panel";
	    }

	    return "index";
	}
}
