package com.cona.capacitacion.controller.publico;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;

@Controller

public class AdminVistaController {

	private final WebSessionUtil sessionUtil;

	public AdminVistaController(WebSessionUtil sessionUtil) {
		this.sessionUtil = sessionUtil;
	}

	@GetMapping("/admin")
	public String adminPanel(HttpSession session) {

		if (!sessionUtil.isLogged(session) || !sessionUtil.isAdmin(session)) {
			return sessionUtil.denyToHome();
		}

		return "admin/admin";
	}
}
