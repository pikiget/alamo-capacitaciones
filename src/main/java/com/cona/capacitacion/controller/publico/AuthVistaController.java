package com.cona.capacitacion.controller.publico;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.cona.capacitacion.model.RegistroUsuarioForm;
import com.cona.capacitacion.repository.ICargoRepository;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;

@Controller

public class AuthVistaController {

	private final ICargoRepository cargoRepo;
	private final WebSessionUtil web;

	public AuthVistaController(ICargoRepository cargoRepo, WebSessionUtil web) {
		this.cargoRepo = cargoRepo;

		this.web = web;
	}

	@GetMapping("/login")
	public String loginCliente(Model model, @RequestParam(value = "redirect", required = false) String redirect) {

	    String decoded = web.decode(redirect);
	    String safe = web.safeRedirectParam(decoded);

	    model.addAttribute("cargos", cargoRepo.listarCargos());
	    model.addAttribute("registro", new RegistroUsuarioForm());
	    model.addAttribute("redirect", safe);

	    return "login";
	}

	@GetMapping("/logout")
	public String logout(HttpSession session) {
		session.invalidate();
		return "redirect:/cargarInicio";
	}

	@GetMapping("/primer-acceso")
	public String primerAcceso() {
		return "primer-acceso"; // nombre del template
	}

}
