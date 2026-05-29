package com.cona.capacitacion.controller.usuario;

import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import jakarta.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.cona.capacitacion.model.Documento;
import com.cona.capacitacion.model.Usuario.Rol;
import com.cona.capacitacion.repository.IDocumentoRepository;
import com.cona.capacitacion.repository.ITipoDocumentoRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.DocumentoService;
import com.cona.capacitacion.web.util.WebSessionUtil;

@Controller

public class DocumentoUsuarioController {

	private final IDocumentoRepository documentoRepo;
	private final IUsuarioRepository usuarioRepo;
	private final WebSessionUtil web;
	private final DocumentoService documentoService;
	private final ITipoDocumentoRepository tipoDocumentoRepo;

	public DocumentoUsuarioController(IDocumentoRepository documentoRepo, IUsuarioRepository usuarioRepo,
			WebSessionUtil web, DocumentoService documentoService, ITipoDocumentoRepository tipoDocumentoRepo) {
		this.documentoRepo = documentoRepo;
		this.usuarioRepo = usuarioRepo;
		this.web = web;
		this.documentoService = documentoService;
		this.tipoDocumentoRepo = tipoDocumentoRepo;
	}

	@Value("${app.files.base-dir}")
	private String filesBaseDir;
	
	@GetMapping("/mis-documentos")
	public String misDocumentos(HttpSession session, Model model) {
		Integer uid = web.getUserId(session);
		if (uid == null) {
			web.invalidate(session);
			return web.redirectToLogin("/mis-documentos");
		}
		var usuarioOpt = usuarioRepo.findById(uid);
		if (usuarioOpt.isEmpty()) {
			web.invalidate(session);
			return web.redirectToLogin("/mis-documentos");
		}
		var usuario = usuarioOpt.get();
		var persona = usuario.getPersona();
		if (persona == null) return "redirect:/perfil";

		var documentos = documentoRepo.findByPersona_IdPersona(persona.getIdPersona());

		// Mapa tipoDocId → documento más reciente (para mostrar estado por tarjeta)
		var docPorTipo = documentos.stream()
			.filter(d -> d.getTipoDocumento() != null)
			.sorted((a, b) -> {
				if (a.getDateCreate() == null) return 1;
				if (b.getDateCreate() == null) return -1;
				return b.getDateCreate().compareTo(a.getDateCreate());
			})
			.collect(java.util.stream.Collectors.toMap(
				d -> d.getTipoDocumento().getIdTipoDocumento(),
				d -> d,
				(existing, replacement) -> existing
			));

		var tipos = tipoDocumentoRepo.findAll();

		// Tipos específicos por descripción
		var tipoDni    = tipos.stream().filter(t -> "DNI".equalsIgnoreCase(t.getDescripcion())).findFirst().orElse(null);
		var tipoBoleta = tipos.stream().filter(t -> "BOLETA DE PAGO".equalsIgnoreCase(t.getDescripcion())).findFirst().orElse(null);
		var tipoCarnet = tipos.stream().filter(t -> t.getDescripcion() != null
				&& t.getDescripcion().toUpperCase().contains("CARNET")).findFirst().orElse(null);
		var tipoDniF   = tipos.stream().filter(t -> "DNI FRONTAL".equalsIgnoreCase(t.getDescripcion())).findFirst().orElse(null);
		var tipoDniT   = tipos.stream().filter(t -> "DNI TRASERO".equalsIgnoreCase(t.getDescripcion())).findFirst().orElse(null);

		model.addAttribute("usuario", usuario);
		model.addAttribute("cliente", persona);
		model.addAttribute("documentos", documentos);
		model.addAttribute("docPorTipo", docPorTipo);
		model.addAttribute("tiposDocumento", tipos);
		model.addAttribute("tipoDni",    tipoDni);
		model.addAttribute("tipoBoleta", tipoBoleta);
		model.addAttribute("tipoCarnet", tipoCarnet);
		model.addAttribute("tipoDniF",   tipoDniF);
		model.addAttribute("tipoDniT",   tipoDniT);
		model.addAttribute("docDni",    tipoDni    != null ? docPorTipo.get(tipoDni.getIdTipoDocumento())    : null);
		model.addAttribute("docBoleta", tipoBoleta != null ? docPorTipo.get(tipoBoleta.getIdTipoDocumento()) : null);
		model.addAttribute("docCarnet", tipoCarnet != null ? docPorTipo.get(tipoCarnet.getIdTipoDocumento()) : null);
		model.addAttribute("docDniF",   tipoDniF   != null ? docPorTipo.get(tipoDniF.getIdTipoDocumento())   : null);
		model.addAttribute("docDniT",   tipoDniT   != null ? docPorTipo.get(tipoDniT.getIdTipoDocumento())   : null);
		return "usuario/misDocumentos";
	}

	@GetMapping("/panel/documentos")
	public String verDocumentos(HttpSession session, Model model) {

		Integer uid = web.getUserId(session);
		if (uid == null) {
			web.invalidate(session);
			return web.redirectToLogin("/panel/documentos");
		}

		var usuarioOpt = usuarioRepo.findById(uid);
		if (usuarioOpt.isEmpty()) {
			web.invalidate(session);
			return web.redirectToLogin("/panel/documentos");
		}
		var usuario = usuarioOpt.get();

		var persona = usuario.getPersona();
		if (persona == null) {
			return "redirect:/perfil";
		}

		var documentos = documentoRepo.findByPersona_IdPersona(persona.getIdPersona());

		model.addAttribute("usuario", usuario);
		model.addAttribute("cliente", persona);
		model.addAttribute("documentos", documentos);

		return "usuario/documentos";
	}

	@GetMapping("/panel/documentos/descargar/{idDocumento}")
	public ResponseEntity<Resource> descargarDocumento(
	        @PathVariable Integer idDocumento, HttpSession session) throws MalformedURLException {
	    return serveDocumento(idDocumento, "attachment", session);
	}

	@GetMapping("/panel/documentos/ver/{idDocumento}")
	public ResponseEntity<Resource> verDocumento(
	        @PathVariable Integer idDocumento, HttpSession session) throws MalformedURLException {
	    return serveDocumento(idDocumento, "inline", session);
	}

	private ResponseEntity<Resource> serveDocumento(Integer idDocumento, String disposition, HttpSession session)
	        throws MalformedURLException {

	    Integer uid = web.getUserId(session);
	    if (uid == null) return ResponseEntity.status(401).build();

	    Documento doc = documentoRepo.findById(idDocumento).orElse(null);
	    if (doc == null) return ResponseEntity.notFound().build();

	    var usuario = usuarioRepo.findById(uid).orElse(null);
	    if (usuario == null || usuario.getPersona() == null) return ResponseEntity.status(403).build();

	    var persona = usuario.getPersona();
	    boolean esAdmin = usuario.getRol() == Rol.ADMIN;
	    if (!esAdmin && !persona.getIdPersona().equals(doc.getPersona().getIdPersona())) {
	        return ResponseEntity.status(403).build();
	    }

	    // Cambio 2: documentos eliminados no se pueden ver ni descargar
	    if ("ELIMINADO".equalsIgnoreCase(doc.getEstadoRevision())) {
	        return ResponseEntity.status(410).build(); // 410 Gone
	    }

	    Path baseDir = Paths.get(filesBaseDir).toAbsolutePath().normalize();
	    String relative = doc.getArchivoPath();
	    if (relative == null || relative.isBlank()) return ResponseEntity.notFound().build();

	    Path filePath = baseDir.resolve(relative).normalize();
	    if (!filePath.startsWith(baseDir)) return ResponseEntity.status(403).build();
	    if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) return ResponseEntity.notFound().build();

	    Resource resource = new UrlResource(filePath.toUri());
	    if (!resource.exists() || !resource.isReadable()) return ResponseEntity.notFound().build();

	    String fileName = filePath.getFileName().toString();
	    MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
	    try {
	        String detected = Files.probeContentType(filePath);
	        if (detected != null && !detected.isBlank()) mediaType = MediaType.parseMediaType(detected);
	    } catch (Exception ignored) {}

	    return ResponseEntity.ok()
	            .contentType(mediaType)
	            .header(HttpHeaders.CONTENT_DISPOSITION, disposition + "; filename=\"" + fileName + "\"")
	            .body(resource);
	}

	@PostMapping("/panel/usuario/subirDocumento")
	public String subirDocumento(@RequestParam("tipoDocumentoId") Integer tipoDocumentoId,
			@RequestParam("archivo") MultipartFile archivo, HttpSession session,
			RedirectAttributes redirectAttributes) {

		Integer uid = web.getUserId(session);
		if (uid == null) {
			web.invalidate(session);
			return web.redirectToLogin("/panel");
		}

		var usuario = usuarioRepo.findById(uid).orElse(null);
		if (usuario == null) {
			web.invalidate(session);
			return web.redirectToLogin("/panel");
		}

		var persona = usuario.getPersona();
		if (persona == null)
			return "redirect:/perfil";

		if (archivo == null || archivo.isEmpty()) {
			redirectAttributes.addFlashAttribute("errorDoc", "Debes seleccionar un archivo.");
			return "redirect:/mis-documentos";
		}

		var tipoDoc = tipoDocumentoRepo.findById(tipoDocumentoId)
				.orElseThrow(() -> new IllegalArgumentException("Tipo de documento no encontrado"));

		try {
			// handleUpload aplica upsert para tipos únicos (DNI=4, CARNET=2)
			// e insert para tipos acumulativos (BOLETA, etc.)
			documentoService.handleUpload(archivo, persona, tipoDoc, uid);
			redirectAttributes.addFlashAttribute("okDoc", "Documento subido: " + tipoDoc.getDescripcion());

		} catch (Exception e) {
			e.printStackTrace();
			redirectAttributes.addFlashAttribute("errorDoc",
					"Ocurrió un error al subir el documento: " + e.getMessage());
		}

		return "redirect:/mis-documentos";
	}

}
