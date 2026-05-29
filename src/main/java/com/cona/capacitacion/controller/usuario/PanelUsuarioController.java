package com.cona.capacitacion.controller.usuario;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.cona.capacitacion.model.Campania;
import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.model.Registro;
import com.cona.capacitacion.model.TbCargaCertificacion.EstadoCarga;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.ICampaniaRepository;
import com.cona.capacitacion.repository.ICargaCertificacionRepository;
import com.cona.capacitacion.repository.IDocumentoRepository;
import com.cona.capacitacion.repository.IPersonaRepository;
import com.cona.capacitacion.repository.IRegistroRepository;
import com.cona.capacitacion.repository.ITipoDocumentoRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.repository.ICargoRepository;
import com.cona.capacitacion.repository.IProvinciaRepository;
import com.cona.capacitacion.repository.IDistritoRepository;
import com.cona.capacitacion.service.FotoPerfilService;
import com.cona.capacitacion.service.MoodleClient;
import com.cona.capacitacion.service.PasswordResetService;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@Controller
public class PanelUsuarioController {

	private final PasswordResetService passwordResetService;
	private final IUsuarioRepository usuarioRepo;
	private final IPersonaRepository personaRepo;
	private final ITipoDocumentoRepository tipoDocumentoRepo;
	private final IDocumentoRepository documentoRepo;
	private final IRegistroRepository registroRepo;
	private final ICampaniaRepository campaniaRepo;
	private final ICargaCertificacionRepository certRepo;
	private final WebSessionUtil web;
	private final ICargoRepository cargoRepo;
	private final IProvinciaRepository provinciaRepo;
	private final IDistritoRepository distritoRepo;
	private final FotoPerfilService fotoPerfilService;
	private final MoodleClient moodleClient;
	
	public PanelUsuarioController(IUsuarioRepository usuarioRepo, IPersonaRepository personaRepo,
			ITipoDocumentoRepository tipoDocumentoRepo, IDocumentoRepository documentoRepo,
			IRegistroRepository registroRepo, WebSessionUtil web, PasswordResetService passwordResetService,
			ICampaniaRepository campaniaRepo, ICargaCertificacionRepository certRepo,
			ICargoRepository cargoRepo, IProvinciaRepository provinciaRepo, IDistritoRepository distritoRepo,
			FotoPerfilService fotoPerfilService, MoodleClient moodleClient) {
		this.usuarioRepo = usuarioRepo;
		this.personaRepo = personaRepo;
		this.tipoDocumentoRepo = tipoDocumentoRepo;
		this.documentoRepo = documentoRepo;
		this.registroRepo = registroRepo;
		this.web = web;
		this.passwordResetService = passwordResetService;
		this.campaniaRepo = campaniaRepo;
		this.certRepo = certRepo;
		this.cargoRepo = cargoRepo;
		this.provinciaRepo = provinciaRepo;
		this.distritoRepo = distritoRepo;
		this.fotoPerfilService = fotoPerfilService;
	    this.moodleClient = moodleClient;
	}

	// ── Hub principal ────────────────────────────────────────────────────────────

	@GetMapping("/panel")
	public String hub(HttpSession session, Model model) {
		Integer uid = web.getUserId(session);
		if (uid == null) {
			web.invalidate(session);
			return web.redirectToLogin("/panel");
		}

		String rol = (String) session.getAttribute("usuarioRol");
		if ("ADMIN".equals(rol)) {
			return "redirect:/admin";
		}

		var usuarioOpt = usuarioRepo.findById(uid);
		if (usuarioOpt.isEmpty()) {
			web.invalidate(session);
			return web.redirectToLogin("/panel");
		}

		var usuario = usuarioOpt.get();
		Persona persona = usuario.getPersona();
		if (persona == null) return "redirect:/perfil";

		int completitud = calcularCompletitud(persona, usuario);
		long totalInscripciones = registroRepo.findByUsuario_IdUsuarioOrderByDateCreateDesc(uid).size();
		long totalCertificados = certRepo.findByDniAndEstadoOrderByFechaCargaDesc(persona.getDni(), EstadoCarga.OK).size();
		Campania campaniaActiva = campaniaRepo.findActivaOrderByAnioDesc().stream().findFirst().orElse(null);

		var allDocs = documentoRepo.findByPersona_IdPersona(persona.getIdPersona());
		var docsPorTipo = allDocs.stream().filter(d -> d.getTipoDocumento() != null).sorted((a, b) -> {
			if (a.getDateCreate() == null) return 1;
			if (b.getDateCreate() == null) return -1;
			return b.getDateCreate().compareTo(a.getDateCreate());
		}).collect(java.util.stream.Collectors.toMap(d -> d.getTipoDocumento().getIdTipoDocumento(), d -> d, (existing, replacement) -> existing));

		long totalDocumentos = docsPorTipo.size();
		long docsAprobados = docsPorTipo.values().stream().filter(d -> "APROBADO".equals(d.getEstadoRevision())).count();
		long docsEnRevision = docsPorTipo.values().stream().filter(d -> "SUBIDO".equals(d.getEstadoRevision())).count();
		boolean tieneDocRechazado = docsPorTipo.values().stream().anyMatch(d -> "RECHAZADO".equals(d.getEstadoRevision()));

		var tiposDoc = tipoDocumentoRepo.findAll();
		var tipoDni = tiposDoc.stream().filter(t -> "DNI".equalsIgnoreCase(t.getDescripcion())).findFirst().orElse(null);
		var tipoBoleta = tiposDoc.stream().filter(t -> "BOLETA DE PAGO".equalsIgnoreCase(t.getDescripcion())).findFirst().orElse(null);
		var tipoCarnet = tiposDoc.stream().filter(t -> t.getDescripcion() != null && t.getDescripcion().toUpperCase().contains("CARNET")).findFirst().orElse(null);

		boolean dniAprobado = tipoDni != null && docsPorTipo.containsKey(tipoDni.getIdTipoDocumento())
				&& "APROBADO".equals(docsPorTipo.get(tipoDni.getIdTipoDocumento()).getEstadoRevision());
		boolean boletaAprobada = tipoBoleta != null && docsPorTipo.containsKey(tipoBoleta.getIdTipoDocumento())
				&& "APROBADO".equals(docsPorTipo.get(tipoBoleta.getIdTipoDocumento()).getEstadoRevision());
		boolean carnetAprobado = tipoCarnet != null && docsPorTipo.containsKey(tipoCarnet.getIdTipoDocumento())
				&& "APROBADO".equals(docsPorTipo.get(tipoCarnet.getIdTipoDocumento()).getEstadoRevision());
		boolean docSuficiente = dniAprobado && (boletaAprobada || carnetAprobado);

		model.addAttribute("usuario", usuario);
		model.addAttribute("cliente", persona);
		model.addAttribute("completitud", completitud);
		model.addAttribute("totalInscripciones", totalInscripciones);
		model.addAttribute("totalDocumentos", totalDocumentos);
		model.addAttribute("docsAprobados", docsAprobados);
		model.addAttribute("docsEnRevision", docsEnRevision);
		model.addAttribute("tieneDocRechazado", tieneDocRechazado);
		model.addAttribute("docSuficiente", docSuficiente);
		model.addAttribute("totalCertificados", totalCertificados);
		model.addAttribute("campaniaActiva", campaniaActiva);
		model.addAttribute("tieneFoto", persona.getFotoPerfil() != null);
		model.addAttribute("inicialFoto", calcularInicialFoto(persona));

		return "usuario/inicio";
	}

	// ── Mi perfil ────────────────────────────────────────────────────────────────
	
	@GetMapping("/mi-perfil")
	public String miPerfil(HttpSession session, Model model) {
		Integer uid = web.getUserId(session);
		if (uid == null) {
			web.invalidate(session);
			return web.redirectToLogin("/mi-perfil");
		}

		String rol = (String) session.getAttribute("usuarioRol");
		if ("ADMIN".equals(rol)) {
			return "redirect:/admin";
		}

		var usuarioOpt = usuarioRepo.findById(uid);
		if (usuarioOpt.isEmpty()) {
			web.invalidate(session);
			return web.redirectToLogin("/mi-perfil");
		}

		var usuario = usuarioOpt.get();
		Persona persona = usuario.getPersona();
		if (persona == null) return "redirect:/perfil";

		model.addAttribute("usuario", usuario);
		model.addAttribute("cliente", persona);
		model.addAttribute("completitud", calcularCompletitud(persona, usuario));
		model.addAttribute("tiposDocumento", tipoDocumentoRepo.findAll());
		model.addAttribute("cargos", cargoRepo.listarCargos());
		// IDs actuales para pre-selección en selects de ubigeo
		Integer depId = (persona.getProvincia() != null && persona.getProvincia().getDepartamento() != null)
				? persona.getProvincia().getDepartamento().getIdDepartamento() : null;
		Integer provId = (persona.getProvincia() != null) ? persona.getProvincia().getIdProvincia() : null;
		Integer distId = (persona.getDistrito() != null) ? persona.getDistrito().getIdDistrito() : null;
		Integer cargoId = (persona.getCargo() != null) ? persona.getCargo().getIdCargo() : null;
		model.addAttribute("depId", depId);
		model.addAttribute("provId", provId);
		model.addAttribute("distId", distId);
		model.addAttribute("cargoId", cargoId);
		model.addAttribute("tieneFoto", persona.getFotoPerfil() != null);
		model.addAttribute("inicialFoto", calcularInicialFoto(persona));

		return "usuario/miPerfil";
	}

	// ── /perfil (flujo inicial — se mantiene) ────────────────────────────────────

	@GetMapping("/perfil")
	public String editar(HttpSession session, Model model) {
		Integer personaId = (Integer) session.getAttribute("clienteId");
		if (personaId == null) return web.redirectToLogin("/perfil");

		Persona persona = personaRepo.findById(personaId).orElse(null);
		if (persona == null) {
			web.invalidate(session);
			return web.redirectToLogin("/perfil");
		}
		model.addAttribute("cliente", persona);

		String actualizado = (String) session.getAttribute("actualizado");
		if (actualizado != null) {
			model.addAttribute("actualizado", actualizado);
			session.removeAttribute("actualizado");
		}
		return "usuario/editar";
	}

	// ── Actualizar perfil inline ──────────────────────────────────────────────────

	@PostMapping("/perfil/actualizar-inline")
	public String actualizarPerfilInline(HttpSession session, RedirectAttributes ra,
			@RequestParam(required = false) String correo,
			@RequestParam(required = false) String nombres,
			@RequestParam(required = false) String apellidos,
			@RequestParam(required = false) String dni,
			@RequestParam(required = false) String telefono,
			@RequestParam(required = false) String sexo,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaNacimiento,
			@RequestParam(required = false) String estadoCivil,
			@RequestParam(required = false) String direccion,
			@RequestParam(required = false) String nivelEducativo,
			@RequestParam(required = false) Integer cargoId,
			@RequestParam(required = false) Integer provinciaId,
			@RequestParam(required = false) Integer distritoId) {

		Integer uid = web.getUserId(session);
		if (uid == null) {
			web.invalidate(session);
			return web.redirectToLogin("/mi-perfil");
		}
		
		var usuarioOpt = usuarioRepo.findById(uid);
		if (usuarioOpt.isEmpty()) {
			web.invalidate(session);
			return web.redirectToLogin("/mi-perfil");
		}

		Usuario usuario = usuarioOpt.get();
		Persona persona = usuario.getPersona();
		if (persona == null) return "redirect:/panel";

		
		String dniClean = (dni == null) ? "" : dni.trim();
		if (!dniClean.matches("\\d{8}")) {
			ra.addFlashAttribute("errorPerfil", "El DNI debe tener 8 dígitos.");
			return "redirect:/mi-perfil";
		}
		String sexoClean = (sexo == null) ? null : sexo.trim().toUpperCase();
		if (sexoClean != null && !sexoClean.isBlank() && !("M".equals(sexoClean) || "F".equals(sexoClean))) {
			ra.addFlashAttribute("errorPerfil", "Sexo inválido (usa M o F).");
			return "redirect:/mi-perfil";
		}
		Persona otra = personaRepo.findByDni(dniClean).orElse(null);
		if (otra != null && !otra.getIdPersona().equals(persona.getIdPersona())) {
			ra.addFlashAttribute("errorPerfil", "Este DNI ya está registrado por otro usuario.");
			return "redirect:/mi-perfil";
		}

	    String correoClean = correo != null ? correo.trim() : null;
	    if (correoClean == null || correoClean.isBlank()) {
	        ra.addFlashAttribute("errorPerfil", "El correo es obligatorio.");
	        return "redirect:/mi-perfil";
	    }
		
		persona.setDni(dniClean);
		persona.setNombres(nombres != null ? nombres.trim() : null);
		persona.setApellidos(apellidos != null ? apellidos.trim() : null);
		persona.setTelefono(telefono != null ? telefono.trim() : null);
		persona.setSexo((sexoClean != null && sexoClean.isBlank()) ? null : sexoClean);
		persona.setFechaNacimiento(fechaNacimiento);
		persona.setEstadoCivil(estadoCivil != null ? estadoCivil.trim() : null);
		persona.setDireccion(direccion != null ? direccion.trim() : null);
		persona.setNivelEducativo(nivelEducativo != null ? nivelEducativo.trim() : null);
		
		if (cargoId != null) {
			cargoRepo.findById(cargoId).ifPresent(persona::setCargo);
		}
		if (provinciaId != null) {
			provinciaRepo.findById(provinciaId).ifPresent(persona::setProvincia);
		}
		if (distritoId != null) {
			distritoRepo.findById(distritoId).ifPresent(persona::setDistrito);
		}

	    usuario.setCorreo(correoClean);

	    try {
	        // Sincronizar primero con Moodle
	        moodleClient.syncProfileFromPlataforma(usuario);

	        // Si Moodle respondió OK, persistir local
	        usuarioRepo.save(usuario);
	        personaRepo.save(persona);

	        ra.addFlashAttribute("okPerfil", "Tus datos se guardaron correctamente.");
	    } catch (IllegalArgumentException e) {
	        ra.addFlashAttribute("errorPerfil", e.getMessage());
	    } catch (RuntimeException e) {
	        ra.addFlashAttribute("errorPerfil", "No se pudieron sincronizar tus datos con Moodle.");
	    }

		
		return "redirect:/mi-perfil";
	}

	// ── Cambiar contraseña ────────────────────────────────────────────────────────

	@PostMapping("/api/perfil/cambiar-password")
	public ResponseEntity<?> cambiarPassword(
			@RequestParam("passwordActual") String passwordActual,
			@RequestParam("passwordNueva") String passwordNueva,
			@RequestParam("confirmar") String confirmar,
			HttpSession session, HttpServletRequest request) {

		Integer idUsuario = (Integer) session.getAttribute("usuarioId");
		if (idUsuario == null) {
			return ResponseEntity.status(401).body(Map.of("ok", false, "message", "No autenticado"));
		}
		if (!passwordNueva.equals(confirmar)) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "Las contraseñas no coinciden"));
		}
		if (passwordNueva.length() < 8) {
			return ResponseEntity.badRequest()
					.body(Map.of("ok", false, "message", "La contraseña debe tener mínimo 8 caracteres"));
		}
		try {
			passwordResetService.cambiarPasswordLogueado(idUsuario, passwordActual, passwordNueva, request);
			return ResponseEntity.ok(Map.of("ok", true, "message", "Contraseña actualizada"));
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", e.getMessage()));
		} catch (RuntimeException e) {
		    return ResponseEntity.status(500).body(Map.of("ok", false, "message", "No se pudo sincronizar la contraseña con Moodle"));
		}
	}

	// ── Foto de perfil ────────────────────────────────────────────────────────────

	@PostMapping("/api/perfil/foto")
	public ResponseEntity<?> subirFoto(@RequestParam("foto") MultipartFile foto, HttpSession session) {
		Integer uid = web.getUserId(session);
		if (uid == null) return ResponseEntity.status(401).body(Map.of("ok", false));

		var usuarioOpt = usuarioRepo.findById(uid);
		if (usuarioOpt.isEmpty()) return ResponseEntity.status(401).body(Map.of("ok", false));

		Persona persona = usuarioOpt.get().getPersona();
		if (persona == null) return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "Persona no encontrada"));

		try {
			String relativePath = fotoPerfilService.storeFoto(foto, persona.getDni());
			persona.setFotoPerfil(relativePath);
			personaRepo.save(persona);
			String url = "/api/perfil/foto/ver?t=" + System.currentTimeMillis();
			return ResponseEntity.ok(Map.of("ok", true, "url", url));
		} catch (IOException e) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", e.getMessage()));
		}
	}

	@GetMapping("/api/perfil/foto/ver")
	public ResponseEntity<Resource> verFoto(HttpSession session) {
		Integer uid = web.getUserId(session);
		if (uid == null) return ResponseEntity.status(401).build();

		var usuarioOpt = usuarioRepo.findById(uid);
		if (usuarioOpt.isEmpty()) return ResponseEntity.status(401).build();

		Persona persona = usuarioOpt.get().getPersona();
		if (persona == null || persona.getFotoPerfil() == null) return ResponseEntity.notFound().build();

		try {
			Path path = fotoPerfilService.resolve(persona.getFotoPerfil());
			if (!Files.exists(path)) return ResponseEntity.notFound().build();
			Resource resource = new FileSystemResource(path);
			String ext = path.getFileName().toString().toLowerCase();
			MediaType mediaType = ext.endsWith(".png") ? MediaType.IMAGE_PNG
					: ext.endsWith(".webp") ? MediaType.parseMediaType("image/webp")
					: MediaType.IMAGE_JPEG;
			return ResponseEntity.ok().contentType(mediaType).body(resource);
		} catch (Exception e) {
			return ResponseEntity.notFound().build();
		}
	}

	// ── Completitud del perfil ────────────────────────────────────────────────────

	private int calcularCompletitud(Persona p, Usuario u) {
		int total = 0;
		if (notBlank(p.getNombres()))        total += 10;
		if (notBlank(p.getApellidos()))      total += 10;
		if (notBlank(p.getTelefono()))       total += 10;
		if (notBlank(p.getSexo()))           total += 10;
		if (p.getFechaNacimiento() != null)  total += 10;
		if (notBlank(p.getEstadoCivil()))    total += 10;
		if (notBlank(p.getDireccion()))      total += 10;
		if (notBlank(p.getNivelEducativo())) total += 10;
		if (notBlank(u.getCorreo()))         total += 10;
		if (p.getCargo() != null)          total += 10;
		return total;
	}

	private boolean notBlank(String s) {
		return s != null && !s.isBlank();
	}

	private String calcularInicialFoto(Persona p) {
		if (p.getNombres() != null && !p.getNombres().isBlank())
			return String.valueOf(p.getNombres().trim().charAt(0)).toUpperCase();
		if (p.getDni() != null && !p.getDni().isBlank())
			return String.valueOf(p.getDni().charAt(0));
		return "?";
	}
}
