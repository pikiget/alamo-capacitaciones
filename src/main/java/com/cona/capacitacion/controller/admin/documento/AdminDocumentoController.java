package com.cona.capacitacion.controller.admin.documento;

import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;

import com.cona.capacitacion.controller.admin.sse.AdminSseBus;
import com.cona.capacitacion.controller.admin.sse.AdminSseEvent;
import com.cona.capacitacion.dto.RechazoBoletaRequest;
import com.cona.capacitacion.model.Documento;
import com.cona.capacitacion.repository.IDocumentoRepository;
import com.cona.capacitacion.repository.IPersonaRepository;
import com.cona.capacitacion.repository.ITipoDocumentoRepository;
import com.cona.capacitacion.service.DocumentoService;
import com.cona.capacitacion.service.correo.AutomatizacionInmediataService;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/admin/documentos")

public class AdminDocumentoController {

	private final IDocumentoRepository documentoRepo;
	private final ITipoDocumentoRepository tipoDocumentoRepo;
	private final WebSessionUtil web;
	private final IPersonaRepository personaRepo;
	private final DocumentoService documentoService;
	private final AutomatizacionInmediataService automatizacionInmediataService;
    private final AdminSseBus sse;

	public AdminDocumentoController(IDocumentoRepository documentoRepo, ITipoDocumentoRepository tipoDocumentoRepo,
			WebSessionUtil web, IPersonaRepository personaRepo, DocumentoService documentoService, AdminSseBus sse,
			AutomatizacionInmediataService automatizacionInmediataService) {
		this.documentoRepo = documentoRepo;
		this.tipoDocumentoRepo = tipoDocumentoRepo;
		this.web = web;
		this.personaRepo = personaRepo;
		this.documentoService = documentoService;
	    this.sse = sse;
	    this.automatizacionInmediataService = automatizacionInmediataService;
	}

	/** IDs de tipos de documento que el admin puede aprobar/rechazar: BOLETA=1, CARNET=2, DNI=4, DNI_FRONTAL=6, DNI_TRASERO=7 */
	private static final Set<Integer> TIPOS_REVISABLES = Set.of(1, 2, 4, 6, 7);

	@Value("${app.files.base-dir}")
	private String filesBaseDir;



	@PostMapping("/subir")
	@ResponseBody
	public ResponseEntity<?> subirDocumentoComoAdmin(@RequestParam("idPersona") Integer idPersona,
			@RequestParam("tipoDocumentoId") Integer tipoDocumentoId, @RequestParam("archivo") MultipartFile archivo,
			HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		Integer adminId = web.getUserId(session);
		if (adminId == null) return ResponseEntity.status(401).body("No autenticado");

		if (archivo == null || archivo.isEmpty()) {
			return ResponseEntity.badRequest().body("Debes seleccionar un archivo.");
		}

		var persona = personaRepo.findById(idPersona).orElse(null);
		if (persona == null) return ResponseEntity.notFound().build();

		var tipoDoc = tipoDocumentoRepo.findById(tipoDocumentoId).orElse(null);
		if (tipoDoc == null) return ResponseEntity.badRequest().body("Tipo de documento no encontrado");

		try {
			Documento doc = documentoService.handleUpload(archivo, persona, tipoDoc, adminId);

			sse.publish(new AdminSseEvent(
					"documento.changed",
					"DOCUMENTO",
					"UPLOADED",
					OffsetDateTime.now(),
					adminId,
					Map.of("idPersona", idPersona, "idDocumento", doc.getIdDocumento())
			));

			return ResponseEntity.ok(Map.of(
					"ok", true,
					"idDocumento", doc.getIdDocumento(),
					"relativePath", doc.getArchivoPath()
			));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.status(500).body("Error al subir: " + e.getMessage());
		}
	}

	// ─────────────────────────────────────────────────────────────────────────────
	// Cambio 1: Cambiar tipo de documento
	// ─────────────────────────────────────────────────────────────────────────────

	@PostMapping("/{idDocumento}/cambiar-tipo")
	@ResponseBody
	public ResponseEntity<?> cambiarTipoDocumento(@PathVariable Integer idDocumento,
			@RequestBody Map<String, Object> body, HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		Integer adminId = web.getUserId(session);
		if (adminId == null) return ResponseEntity.status(401).body("No autenticado");

		Object nuevoTipoIdObj = body.get("nuevoTipoId");
		if (nuevoTipoIdObj == null) return ResponseEntity.badRequest().body("Se requiere nuevoTipoId");

		Integer nuevoTipoId;
		try {
			nuevoTipoId = Integer.parseInt(nuevoTipoIdObj.toString());
		} catch (NumberFormatException e) {
			return ResponseEntity.badRequest().body("nuevoTipoId inválido");
		}

		try {
			Documento doc = documentoService.cambiarTipoDocumento(idDocumento, nuevoTipoId, adminId);

			String nuevoTipoDesc = doc.getTipoDocumento() != null ? doc.getTipoDocumento().getDescripcion() : "";

			sse.publish(new AdminSseEvent(
					"documento.changed", "DOCUMENTO", "TIPO_CAMBIADO",
					OffsetDateTime.now(), adminId,
					Map.of("idDocumento", idDocumento,
					       "idPersona", doc.getPersona().getIdPersona(),
					       "nuevoTipo", nuevoTipoDesc)
			));

			return ResponseEntity.ok(Map.of(
					"ok", true,
					"nuevoTipo", nuevoTipoDesc,
					"idTipoDocumento", nuevoTipoId
			));
		} catch (IllegalStateException e) {
			return ResponseEntity.badRequest().body(e.getMessage());
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(e.getMessage());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.status(500).body("Error al cambiar tipo: " + e.getMessage());
		}
	}

	// ─────────────────────────────────────────────────────────────────────────────
	// Cambio 2: Eliminar documento (físico + lógico)
	// ─────────────────────────────────────────────────────────────────────────────

	@PostMapping("/{idDocumento}/eliminar")
	@ResponseBody
	public ResponseEntity<?> eliminarDocumento(@PathVariable Integer idDocumento,
			@RequestBody(required = false) Map<String, String> body, HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		Integer adminId = web.getUserId(session);
		if (adminId == null) return ResponseEntity.status(401).body("No autenticado");

		String observacion = (body != null) ? body.get("observacion") : null;

		try {
			Documento doc = documentoService.eliminarDocumento(idDocumento, observacion, adminId);

			sse.publish(new AdminSseEvent(
					"documento.changed", "DOCUMENTO", "ELIMINADO",
					OffsetDateTime.now(), adminId,
					Map.of("idDocumento", idDocumento,
					       "idPersona", doc.getPersona().getIdPersona())
			));
			
			try {
			    automatizacionInmediataService.notificarDocumentoObservado(doc);
			} catch (Exception e) {
			    System.err.println("No se pudo enviar notificación de documento observado: " + e.getMessage());
			}
			
			return ResponseEntity.ok(Map.of("ok", true, "estado", "ELIMINADO"));
		} catch (IllegalStateException e) {
			return ResponseEntity.badRequest().body(e.getMessage());
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(e.getMessage());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.status(500).body("Error al eliminar: " + e.getMessage());
		}
	}

	// ─────────────────────────────────────────────────────────────────────────────
	// Ver / Descargar (bloquean documentos ELIMINADO)
	// ─────────────────────────────────────────────────────────────────────────────

	@GetMapping("/descargar/{idDocumento}")
	public ResponseEntity<Resource> descargarDocumentoAdmin(@PathVariable Integer idDocumento, HttpSession session) throws MalformedURLException {

		if (!web.isAdmin(session)) {
			return ResponseEntity.status(403).build();
		}

		Documento doc = documentoRepo.findById(idDocumento).orElse(null);
		if (doc == null) {
			return ResponseEntity.notFound().build();
		}

		// Cambio 2: documentos eliminados no se pueden descargar
		if ("ELIMINADO".equalsIgnoreCase(doc.getEstadoRevision())) {
			return ResponseEntity.status(410).build(); // 410 Gone
		}

		Path baseDir = Paths.get(filesBaseDir).toAbsolutePath().normalize();
		String p = doc.getArchivoPath();

		if (p == null || p.isBlank()) {
			return ResponseEntity.notFound().build();
		}

		Path candidate = Paths.get(p);
		Path filePath = candidate.isAbsolute() ? candidate.normalize() : baseDir.resolve(p).normalize();

		if (!candidate.isAbsolute() && !filePath.startsWith(baseDir)) {
			return ResponseEntity.status(403).build();
		}

		if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
			return ResponseEntity.notFound().build();
		}

		Resource resource = new UrlResource(filePath.toUri());
		if (!resource.exists() || !resource.isReadable()) {
			return ResponseEntity.notFound().build();
		}

		String fileName = filePath.getFileName().toString();

		MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
		try {
			String detected = Files.probeContentType(filePath);
			if (detected != null && !detected.isBlank()) {
				mediaType = MediaType.parseMediaType(detected);
			}
		} catch (Exception ignored) {
		}

		return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"").contentType(mediaType).body(resource);
	}

	@PostMapping("/boleta/{idDocumento}/aprobar")
	@ResponseBody
	public ResponseEntity<?> aprobarBoleta(@PathVariable Integer idDocumento, HttpSession session) {

		if (!web.isAdmin(session))return ResponseEntity.status(403).build();

		Documento doc = documentoRepo.findById(idDocumento).orElse(null);
		if (doc == null) return ResponseEntity.notFound().build();

		if ("ELIMINADO".equalsIgnoreCase(doc.getEstadoRevision())) {
			return ResponseEntity.badRequest().body("No se puede aprobar un documento eliminado");
		}

		var tipoBoleta = tipoDocumentoRepo.findByDescripcion("BOLETA DE PAGO").orElse(null);
		if (tipoBoleta == null || doc.getTipoDocumento() == null || !tipoBoleta.getIdTipoDocumento().equals(doc.getTipoDocumento().getIdTipoDocumento())) {
			return ResponseEntity.badRequest().body("El documento no es BOLETA DE PAGO");
		}

		doc.setEstadoRevision("APROBADO");
		doc.setObservacion(null);
		doc.setFechaVencimiento(java.time.LocalDateTime.now().plusMonths(6));
		documentoRepo.save(doc);

		boolean es = documentoService.recomputeEsAportante(doc.getPersona().getIdPersona());

		Integer adminId = web.getUserId(session);
		sse.publish(new AdminSseEvent(
		  "documento.changed",
		  "DOCUMENTO",
		  "BOLETA_APROBADA",
		  OffsetDateTime.now(),
		  adminId,
		  Map.of("idDocumento", idDocumento, "idPersona", doc.getPersona().getIdPersona(), "esAportante", es)
		));

		return ResponseEntity.ok(Map.of("ok", true, "estado", "APROBADO", "fechaVencimiento", doc.getFechaVencimiento().toString(), "esAportante", es));
	}

	@PostMapping("/boleta/{idDocumento}/rechazar")
	@ResponseBody
	public ResponseEntity<?> rechazarBoleta(@PathVariable Integer idDocumento, @RequestBody RechazoBoletaRequest req, HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).build();
		if (req == null || req.getObservacion() == null || req.getObservacion().trim().isEmpty()) {
			return ResponseEntity.badRequest().body("Observación requerida");
		}

		Documento doc = documentoRepo.findById(idDocumento).orElse(null);
		if (doc == null) return ResponseEntity.notFound().build();

		if ("ELIMINADO".equalsIgnoreCase(doc.getEstadoRevision())) {
			return ResponseEntity.badRequest().body("No se puede rechazar un documento eliminado");
		}

		var tipoBoleta = tipoDocumentoRepo.findByDescripcion("BOLETA DE PAGO").orElse(null);
		if (tipoBoleta == null || doc.getTipoDocumento() == null || !tipoBoleta.getIdTipoDocumento().equals(doc.getTipoDocumento().getIdTipoDocumento())) {
			return ResponseEntity.badRequest().body("El documento no es BOLETA DE PAGO");
		}

		doc.setEstadoRevision("RECHAZADO");
		doc.setObservacion(req.getObservacion().trim());
		doc.setFechaVencimiento(null);
		documentoRepo.save(doc);

		boolean es = documentoService.recomputeEsAportante(doc.getPersona().getIdPersona());

		Integer adminId = web.getUserId(session);
		sse.publish(new AdminSseEvent(
		  "documento.changed",
		  "DOCUMENTO",
		  "BOLETA_RECHAZADA",
		  OffsetDateTime.now(),
		  adminId,
		  Map.of("idDocumento", idDocumento, "idPersona", doc.getPersona().getIdPersona(), "esAportante", es)
		));

		try {
		    automatizacionInmediataService.notificarDocumentoObservado(doc);
		} catch (Exception e) {
		    System.err.println("No se pudo enviar notificación de documento observado: " + e.getMessage());
		}
		
		return ResponseEntity.ok(Map.of("ok", true, "estado", "RECHAZADO", "esAportante", es));
	}

	@PostMapping("/{idDocumento}/aprobar")
	@ResponseBody
	public ResponseEntity<?> aprobarDocumento(@PathVariable Integer idDocumento, HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).build();

		Documento doc = documentoRepo.findById(idDocumento).orElse(null);
		if (doc == null) return ResponseEntity.notFound().build();

		if ("ELIMINADO".equalsIgnoreCase(doc.getEstadoRevision())) {
			return ResponseEntity.badRequest().body("No se puede aprobar un documento eliminado");
		}

		if (doc.getTipoDocumento() == null || !TIPOS_REVISABLES.contains(doc.getTipoDocumento().getIdTipoDocumento())) {
			return ResponseEntity.badRequest().body("Tipo de documento no revisable");
		}

		doc.setEstadoRevision("APROBADO");
		doc.setObservacion(null);
		if (Integer.valueOf(1).equals(doc.getTipoDocumento().getIdTipoDocumento())) {
			doc.setFechaVencimiento(java.time.LocalDateTime.now().plusMonths(6));
		} else {
			doc.setFechaVencimiento(null);
		}
		documentoRepo.save(doc);

		boolean es = documentoService.recomputeEsAportante(doc.getPersona().getIdPersona());

		Integer adminId = web.getUserId(session);
		sse.publish(new AdminSseEvent(
			"documento.changed", "DOCUMENTO", "DOCUMENTO_APROBADO",
			OffsetDateTime.now(), adminId,
			Map.of("idDocumento", idDocumento, "idPersona", doc.getPersona().getIdPersona(), "esAportante", es)
		));

		Map<String, Object> body = new LinkedHashMap<>();
		body.put("ok", true);
		body.put("estado", "APROBADO");
		body.put("esAportante", es);
		if (doc.getFechaVencimiento() != null) {
			body.put("fechaVencimiento", doc.getFechaVencimiento().toString());
		}
		return ResponseEntity.ok(body);
	}

	@PostMapping("/{idDocumento}/rechazar")
	@ResponseBody
	public ResponseEntity<?> rechazarDocumento(@PathVariable Integer idDocumento,
			@RequestBody RechazoBoletaRequest req, HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).build();
		if (req == null || req.getObservacion() == null || req.getObservacion().trim().isEmpty()) {
			return ResponseEntity.badRequest().body("Observación requerida");
		}

		Documento doc = documentoRepo.findById(idDocumento).orElse(null);
		if (doc == null) return ResponseEntity.notFound().build();

		if ("ELIMINADO".equalsIgnoreCase(doc.getEstadoRevision())) {
			return ResponseEntity.badRequest().body("No se puede rechazar un documento eliminado");
		}

		if (doc.getTipoDocumento() == null || !TIPOS_REVISABLES.contains(doc.getTipoDocumento().getIdTipoDocumento())) {
			return ResponseEntity.badRequest().body("Tipo de documento no revisable");
		}

		doc.setEstadoRevision("RECHAZADO");
		doc.setObservacion(req.getObservacion().trim());
		doc.setFechaVencimiento(null);
		documentoRepo.save(doc);

		boolean es = documentoService.recomputeEsAportante(doc.getPersona().getIdPersona());

		Integer adminId = web.getUserId(session);
		sse.publish(new AdminSseEvent(
			"documento.changed", "DOCUMENTO", "DOCUMENTO_RECHAZADO",
			OffsetDateTime.now(), adminId,
			Map.of("idDocumento", idDocumento, "idPersona", doc.getPersona().getIdPersona(), "esAportante", es)
		));

		try {
		    automatizacionInmediataService.notificarDocumentoObservado(doc);
		} catch (Exception e) {
		    System.err.println("No se pudo enviar notificación de documento observado: " + e.getMessage());
		}
		
		return ResponseEntity.ok(Map.of("ok", true, "estado", "RECHAZADO", "esAportante", es));
	}

	@GetMapping("/ver/{idDocumento}")
	public ResponseEntity<Resource> verDocumentoAdmin(@PathVariable Integer idDocumento, HttpSession session) throws MalformedURLException {

		if (!web.isAdmin(session)) {
			return ResponseEntity.status(403).build();
		}

		Documento doc = documentoRepo.findById(idDocumento).orElse(null);
		if (doc == null) return ResponseEntity.notFound().build();

		// Cambio 2: documentos eliminados no se pueden visualizar
		if ("ELIMINADO".equalsIgnoreCase(doc.getEstadoRevision())) {
			return ResponseEntity.status(410).build(); // 410 Gone
		}

		Path baseDir = Paths.get(filesBaseDir).toAbsolutePath().normalize();
		String p = doc.getArchivoPath();
		if (p == null || p.isBlank()) return ResponseEntity.notFound().build();

		Path candidate = Paths.get(p);
		Path filePath = candidate.isAbsolute() ? candidate.normalize() : baseDir.resolve(p).normalize();

		if (!candidate.isAbsolute() && !filePath.startsWith(baseDir)) {
			return ResponseEntity.status(403).build();
		}

		if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
			return ResponseEntity.notFound().build();
		}

		Resource resource = new UrlResource(filePath.toUri());
		if (!resource.exists() || !resource.isReadable()) {
			return ResponseEntity.notFound().build();
		}

		String fileName = filePath.getFileName().toString();

		MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
		try {
			String detected = Files.probeContentType(filePath);
			if (detected != null && !detected.isBlank()) {
				mediaType = MediaType.parseMediaType(detected);
			}
		} catch (Exception ignored) {
		}

		return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + fileName + "\"").contentType(mediaType).body(resource);
	}

}
