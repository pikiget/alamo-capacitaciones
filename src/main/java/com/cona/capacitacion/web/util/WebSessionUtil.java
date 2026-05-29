package com.cona.capacitacion.web.util;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpSession;

@Component
public class WebSessionUtil {

	// ========= SESIÓN =========

	public Integer getUserId(HttpSession session) {
		Object userId = session.getAttribute("usuarioId");
		if (!(userId instanceof Number))
			return null;
		return ((Number) userId).intValue();
	}

	public String getRol(HttpSession session) {
		Object rol = session.getAttribute("usuarioRol");
		return rol != null ? rol.toString() : null;
	}

	public boolean isAdmin(HttpSession session) {
		return "ADMIN".equals(getRol(session));
	}

	public void invalidate(HttpSession session) {
		if (session != null)
			session.invalidate();
	}

	// ========= REDIRECT PARAMS =========

	public String safeRedirectParam(String raw) {
		if (raw == null || raw.isBlank())
			return "/panel";

		// si llega "a,b,c" por error, tomar solo el primero
		int comma = raw.indexOf(',');
		if (comma >= 0)
			raw = raw.substring(0, comma);

		raw = raw.trim();

		// solo rutas internas
		if (!raw.startsWith("/") || raw.startsWith("//"))
			return "/panel";

		// evitar CRLF injection
		if (raw.contains("\r") || raw.contains("\n"))
			return "/panel";

		return raw;
	}
	
	
	
	
	public boolean isLogged(HttpSession session) {
		return getUserId(session) != null;
	}

	public String denyToHome() {
		return "redirect:/panel";
	}

	
	
	public String encode(String s) {
		if (s == null)
			return "";
		return URLEncoder.encode(s, StandardCharsets.UTF_8);
	}

	public String decode(String s) {
		if (s == null)
			return null;
		return URLDecoder.decode(s, StandardCharsets.UTF_8);
	}

	// ========= AYUDA: construir redirect a login =========
	public String redirectToLogin(String targetUrl) {
		String safe = safeRedirectParam(targetUrl);
		return "redirect:/login?redirect=" + encode(safe);
	}
}
