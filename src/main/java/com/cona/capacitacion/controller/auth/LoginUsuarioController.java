package com.cona.capacitacion.controller.auth;

import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.model.RegistroUsuarioForm;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.ICargoRepository;
import com.cona.capacitacion.repository.IDepartamentoRepository;
import com.cona.capacitacion.repository.IDistritoRepository;
import com.cona.capacitacion.repository.IPersonaRepository;
import com.cona.capacitacion.repository.IProvinciaRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.LoginAttemptService;
import com.cona.capacitacion.service.MoodleClient;
import com.cona.capacitacion.service.correo.AutomatizacionInmediataService;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/login")
public class LoginUsuarioController {

	private final IPersonaRepository personaRepo;
	private final IUsuarioRepository usuarioRepo;
	private final ICargoRepository cargoRepo;
	private final IDepartamentoRepository departamentoRepo;
	private final IProvinciaRepository provinciaRepo;
	private final IDistritoRepository distritoRepo;
	private final MoodleClient moodleClient;
	private final WebSessionUtil web;
	private final LoginAttemptService loginAttemptService;
	private final AutomatizacionInmediataService automatizacionInmediataService;
	
	public LoginUsuarioController(IPersonaRepository personaRepo, IUsuarioRepository usuarioRepo,
			ICargoRepository cargoRepo, IDepartamentoRepository departamentoRepo, IProvinciaRepository provinciaRepo,
			IDistritoRepository distritoRepo, MoodleClient moodleClient, WebSessionUtil web,
			LoginAttemptService loginAttemptService, AutomatizacionInmediataService automatizacionInmediataService) {
		this.personaRepo = personaRepo;
		this.usuarioRepo = usuarioRepo;
		this.cargoRepo = cargoRepo;
		this.departamentoRepo = departamentoRepo;
		this.provinciaRepo = provinciaRepo;
		this.distritoRepo = distritoRepo;
		this.moodleClient = moodleClient;
		this.web = web;
		this.loginAttemptService = loginAttemptService;
		this.automatizacionInmediataService = automatizacionInmediataService;
	}

	@PostMapping("/auth")
	public ResponseEntity<?> autenticar(@RequestParam("identifier") String username,
			@RequestParam("password") String password,
			@RequestParam(value = "redirect", required = false) Object redirect, HttpSession session,
			HttpServletRequest request) {

		if (loginAttemptService.estaBloqueado(username)) {
			long segundos = loginAttemptService.segundosRestantes(username);
			long minutos = segundos / 60;
			String tiempoMsg = minutos > 0 ? "Intenta de nuevo en " + minutos + " minuto(s)." : "Intenta de nuevo en " + segundos + " segundo(s).";

			return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("ok", false, "message", "Cuenta bloqueada temporalmente. " + tiempoMsg, "bloqueado", true, "segundosRestantes", segundos));
		}

		var usuarioOpt = usuarioRepo.findByUsername(username);
		if (usuarioOpt.isEmpty()) {
			loginAttemptService.loginFallido(username);
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(buildErrorConIntentos(username, "DNI o contraseña inválidos"));
		}

		Usuario usuario = usuarioOpt.get();

		if (usuario.getEstado() == Usuario.Estado.INACTIVO) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("ok", false, "message", "Usuario inactivo"));
		}

		if (usuario.getContra() == null || !usuario.getContra().equals(password)) {
			loginAttemptService.loginFallido(username);
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(buildErrorConIntentos(username, "DNI o contraseña inválidos"));
		}

		loginAttemptService.loginExitoso(username);

		Persona persona = usuario.getPersona();
		request.changeSessionId();

		session.setAttribute("usuarioId", usuario.getIdUsuario());
		session.setAttribute("usuarioRol", usuario.getRol().name());

		if (usuario.getRol() == Usuario.Rol.CLIENTE && persona != null) {
			session.setAttribute("clienteId", persona.getIdPersona());
		}

		boolean firstAccessRequired = Boolean.FALSE.equals(usuario.getPasswordConfirmada());
		boolean passIsDni = (persona != null && persona.getDni() != null && usuario.getContra() != null && usuario.getContra().equals(persona.getDni()));

		String redirectStr = (redirect != null) ? redirect.toString() : null;
		String safeRedirect = web.safeRedirectParam(web.decode(redirectStr));

		String target;

		if (firstAccessRequired && usuario.getRol() != Usuario.Rol.ADMIN && passIsDni) {
			target = "/primer-acceso";
		} else if (redirectStr != null && !redirectStr.isBlank() && safeRedirect != null && !safeRedirect.isBlank()) {
			target = safeRedirect;
		} else if (usuario.getRol() == Usuario.Rol.ADMIN) {
			target = "/admin";
		} else {
			target = "/panel";
		}

		session.setAttribute("firstAccessRequired", firstAccessRequired);

		return ResponseEntity.ok(Map.of("ok", true, "redirect", target, "firstAccessRequired", firstAccessRequired, "rol", usuario.getRol().name()));
	}
	
	// ── Consultar si existe cuenta para un DNI (público) ─────────────────────────

	@GetMapping("/consultar-cuenta")
	public ResponseEntity<?> consultarCuenta(@RequestParam("dni") String dni) {
		if (dni == null || !dni.matches("\\d{8}")) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "DNI inválido."));
		}

		var personaOpt = personaRepo.findByDni(dni);
		if (personaOpt.isEmpty()) {
			return ResponseEntity.ok(Map.of("tieneRegistro", false, "tieneCuenta", false));
		}

		Persona persona = personaOpt.get();
		String primerNombre = "";
		if (persona.getNombres() != null && !persona.getNombres().isBlank()) {
			String[] partes = persona.getNombres().trim().split("\\s+");
			primerNombre = partes[0];
		}

		var usuarioOpt = usuarioRepo.findByPersona_IdPersona(persona.getIdPersona());
		if (usuarioOpt.isEmpty()) {
			return ResponseEntity.ok(Map.of(
					"tieneRegistro", true,
					"tieneCuenta", false,
					"nombre", primerNombre));
		}

		boolean activo = usuarioOpt.get().getEstado() == Usuario.Estado.ACTIVO;
		return ResponseEntity.ok(Map.of(
				"tieneRegistro", true,
				"tieneCuenta", true,
				"cuentaActiva", activo,
				"nombre", primerNombre));
	}

	private Map<String, Object> buildErrorConIntentos(String username, String mensaje) {
		int fallidos = loginAttemptService.intentosFallidos(username);
		int maxInt = loginAttemptService.getMaxIntentos();
		int restantes = Math.max(0, maxInt - fallidos);
		Map<String, Object> body = new HashMap<>();
		body.put("ok", false);
		body.put("message", mensaje + (restantes > 0 ? " (" + restantes + " intento(s) restante(s))" : ""));
		body.put("bloqueado", false);
		return body;
	}

	@PostMapping("/register")
	public ResponseEntity<?> registrar(@ModelAttribute RegistroUsuarioForm form, HttpSession session,
			HttpServletRequest request, @RequestParam(value = "redirect", required = false) String redirect) {

		if (personaRepo.existsByDni(form.getDni())) {
			return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("ok", false, "field", "dni", "message", "El DNI ya está registrado"));
		}

		/*
		if (usuarioRepo.existsByCorreo(form.getCorreo())) {
			return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("ok", false, "field", "correo", "message", "El correo ya está registrado"));
		}
		*/

		var cargo = cargoRepo.findById(form.getCargoId()).orElseThrow(() -> new IllegalArgumentException("Cargo inválido"));
		var dep = departamentoRepo.findById(form.getDepartamentoId()).orElseThrow(() -> new IllegalArgumentException("Departamento inválido"));
		var prov = provinciaRepo.findById(form.getProvinciaId()).orElseThrow(() -> new IllegalArgumentException("Provincia inválida"));

		if (!prov.getDepartamento().getIdDepartamento().equals(dep.getIdDepartamento())) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "field", "provinciaId", "message", "La provincia no pertenece al departamento seleccionado"));
		}

		var dist = distritoRepo.findById(form.getDistritoId())
				.orElseThrow(() -> new IllegalArgumentException("Distrito inválido"));

		if (!dist.getProvincia().getIdProvincia().equals(prov.getIdProvincia())) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "field", "distritoId", "message",
					"El distrito no pertenece a la provincia seleccionada"));
		}

		var perso = new Persona();
		perso.setNombres(form.getNombres());
		perso.setApellidos(form.getApellidoPaterno() + " " + form.getApellidoMaterno());
		perso.setDni(form.getDni());
		perso.setTelefono(form.getTelefono());
		perso.setSexo(form.getSexo());
		perso.setCargo(cargo);
		perso.setProvincia(prov);
		perso.setDistrito(dist);
		perso.setEsAportante(Boolean.TRUE.equals(form.getEsAportante()));
		perso.setEnvioBoleta(Boolean.FALSE);
		perso = personaRepo.save(perso);

		var user = new Usuario();
		user.setCorreo(form.getCorreo());
		user.setContra(form.getPassword());
		user.setRol(Usuario.Rol.CLIENTE);
		user.setEstado(Usuario.Estado.ACTIVO);
		user.setUsername(perso.getDni());
		user.setPersona(perso);
		user = usuarioRepo.save(user);

		try {
			moodleClient.crearUsuarioEnMoodle(perso, user);
		} catch (Exception e) {
			System.err.println("No se pudo crear usuario en Moodle: " + e.getMessage());
		}

		try {
		    automatizacionInmediataService.notificarConfirmacionRegistro(user);
		} catch (Exception e) {
		    System.err.println("No se pudo enviar notificación de registro: " + e.getMessage());
		}
		
		request.changeSessionId();
		session.setAttribute("usuarioId", user.getIdUsuario());
		session.setAttribute("usuarioRol", user.getRol().name());
		session.setAttribute("clienteId", perso.getIdPersona());

		String target = web.safeRedirectParam(web.decode(redirect));
		return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("ok", true, "redirect", target));
	}
}
