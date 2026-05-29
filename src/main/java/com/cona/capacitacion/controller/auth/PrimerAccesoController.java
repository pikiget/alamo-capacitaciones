package com.cona.capacitacion.controller.auth;

import java.time.LocalDateTime;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.dto.ChangePasswordRequest;
import com.cona.capacitacion.dto.KeepPasswordRequest;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.IPersonaRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.MoodleClient;
import com.cona.capacitacion.service.correo.AutomatizacionInmediataService;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/first-access")

public class PrimerAccesoController {

	private final IUsuarioRepository usuarioRepo;
	private final MoodleClient moodleClient;
	private final WebSessionUtil web;
	private final AutomatizacionInmediataService automatizacionInmediataService;
	
	public PrimerAccesoController(IPersonaRepository personaRepo, IUsuarioRepository usuarioRepo,
			MoodleClient moodleClient, WebSessionUtil web, AutomatizacionInmediataService automatizacionInmediataService) {
		this.usuarioRepo = usuarioRepo;
		this.moodleClient = moodleClient;
		this.web = web;
		this.automatizacionInmediataService = automatizacionInmediataService;
	}

	@GetMapping("/status")
	public ResponseEntity<?> status(HttpSession session) {

		Integer usuarioId = web.getUserId(session);
		if (usuarioId == null) {
			return ResponseEntity.status(401).body(Map.of("ok", false));
		}

		Usuario u = usuarioRepo.findById(usuarioId).orElse(null);
		if (u == null) {
			return ResponseEntity.status(401).body(Map.of("ok", false));
		}

		boolean required = Boolean.FALSE.equals(u.getPasswordConfirmada());
		String dniMasked = null;

		if (u.getRol() == Usuario.Rol.CLIENTE) {
			var usuario = usuarioRepo.findById(usuarioId).orElse(null);
			var persona = (usuario != null) ? usuario.getPersona() : null;

			if (persona != null && persona.getDni() != null && persona.getDni().length() >= 8) {
				String dni = persona.getDni();
				dniMasked = dni.charAt(0) + "******" + dni.charAt(7);
			}
		}

		return ResponseEntity
				.ok(Map.of("ok", true, "required", required, "correo", u.getCorreo(), "dniMasked", dniMasked));
	}

	// 1) CAMBIAR CONTRASEÑA
	@PostMapping("/change-password")
	public ResponseEntity<?> changePassword(@RequestBody ChangePasswordRequest req, HttpSession session) {

		Integer usuarioId = web.getUserId(session);
		if (usuarioId == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("ok", false, "message", "Sesión no válida"));
		}

		Usuario u = usuarioRepo.findById(usuarioId).orElse(null);
		if (u == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("ok", false, "message", "Usuario no encontrado"));
		}

		if (Boolean.TRUE.equals(u.getPasswordConfirmada())) {
			return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("ok", false, "message", "Tu contraseña ya fue confirmada anteriormente"));
		}

		String newPass = req.getNewPassword() != null ? req.getNewPassword().trim() : "";
		String confirm = req.getConfirmPassword() != null ? req.getConfirmPassword().trim() : "";

		if (newPass.length() < 8) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "La contraseña debe tener mínimo 8 caracteres"));
		}
		if (!newPass.equals(confirm)) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "Las contraseñas no coinciden"));
		}

		u.setContra(newPass);
		u.setPasswordConfirmada(true);
		u.setPasswordTemporal(false);
		u.setAceptaRiesgoPassword(false);
		u.setFechaConfirmacionPassword(LocalDateTime.now());
		u.setDateUpdate(LocalDateTime.now());
		usuarioRepo.save(u);

		// Sincronizar Moodle si no tiene id
		var perOpt = u.getPersona();
		if (u.getMoodleUserId() == null && perOpt != null) {
			try {
				moodleClient.crearUsuarioEnMoodle(perOpt, u);
			}

			catch (Exception e) {
				System.err.println("No se pudo crear usuario en Moodle: " + e.getMessage());
			}
		}
		
		try {
		    automatizacionInmediataService.notificarConfirmacionPrimerAcceso(u);
		} catch (Exception e) {
		    System.err.println("No se pudo enviar notificación de primer acceso: " + e.getMessage());
		}

		session.setAttribute("firstAccessRequired", false);

		return ResponseEntity.ok(Map.of("ok", true, "message", "Contraseña actualizada", "redirect", "/cargarInicio"));
	}

	// 2) MANTENER CONTRASEÑA (DNI)
	@PostMapping("/keep-password")
	public ResponseEntity<?> keepPassword(@RequestBody KeepPasswordRequest req, HttpSession session) {

		Integer usuarioId = web.getUserId(session);
		if (usuarioId == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("ok", false, "message", "Sesión no válida"));
		}

		Usuario u = usuarioRepo.findById(usuarioId).orElse(null);
		if (u == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("ok", false, "message", "Usuario no encontrado"));
		}

		if (Boolean.TRUE.equals(u.getPasswordConfirmada())) {
			return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("ok", false, "message", "Tu contraseña ya fue confirmada anteriormente"));
		}

		boolean acepta = Boolean.TRUE.equals(req.getAceptaRiesgo());
		if (!acepta) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "Debes aceptar el riesgo para continuar"));
		}

		u.setPasswordConfirmada(true);
		u.setPasswordTemporal(true);
		u.setAceptaRiesgoPassword(true);
		u.setFechaConfirmacionPassword(LocalDateTime.now());
		u.setDateUpdate(LocalDateTime.now());
		usuarioRepo.save(u);

		// Sincronizar Moodle si no tiene id
		var perOpt = u.getPersona();
		if (u.getMoodleUserId() == null && perOpt != null) {
			try {
				moodleClient.crearUsuarioEnMoodle(perOpt, u);
			}

			catch (Exception e) {
				System.err.println("No se pudo crear usuario en Moodle: " + e.getMessage());
			}
		}

		try {
		    automatizacionInmediataService.notificarConfirmacionPrimerAcceso(u);
		} catch (Exception e) {
		    System.err.println("No se pudo enviar notificación de primer acceso: " + e.getMessage());
		}
		
		session.setAttribute("firstAccessRequired", false);

		return ResponseEntity.ok(Map.of("ok", true, "message", "Decisión registrada", "redirect", "/cargarInicio"));
	}

}
