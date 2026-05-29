package com.cona.capacitacion.controller.api.documento;

import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;
import java.util.List;

import jakarta.servlet.http.HttpSession;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.model.Documento;
import com.cona.capacitacion.repository.IDocumentoRepository;
import com.cona.capacitacion.repository.IPersonaRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.DocumentoService;
import com.cona.capacitacion.web.util.WebSessionUtil;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

@RestController
@RequestMapping("/api/documentos")
public class DocumentoRestController {

	private final IDocumentoRepository documentoRepo;
	private final DocumentoService documentoService;

	private final IPersonaRepository personaRepo;
	private final IUsuarioRepository usuarioRepo;
	private final WebSessionUtil web;

	public DocumentoRestController(IDocumentoRepository documentoRepo, IPersonaRepository personaRepo,
			IUsuarioRepository usuarioRepo, WebSessionUtil web, DocumentoService documentoService) {
		this.documentoRepo = documentoRepo;
		this.personaRepo = personaRepo;
		this.usuarioRepo = usuarioRepo;
		this.web = web;
		this.documentoService = documentoService;
	}

	public record DocumentoRowDTO(Integer idDocumento, Integer idTipoDocumento, String tipoDescripcion,
			String archivoPath, String estadoRevision, String dateCreate) {
	}

	/**
	 * DTO de documento para respuestas REST.
	 * esEliminado: true cuando el documento fue eliminado lógicamente (archivo físico ya no existe).
	 * En ese caso el frontend debe omitir opciones de ver/descargar.
	 */
	public record DocumentoDTO(Integer idDocumento, Integer idTipoDocumento, String tipo, String nombreArchivo,
			String fechaSubida, String estadoRevision, String fechaVencimiento, String observacion,
			boolean esBoleta, boolean esEliminado) {
	}

	private static final String TIPO_BOLETA = "BOLETA DE PAGO";
	DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
	DateTimeFormatter fmtV = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	/**
	 * Endpoint para el USUARIO: lista sus propios documentos incluidos los ELIMINADO
	 * (el usuario debe ver el historial completo de su estado documental).
	 */
	@GetMapping("/mios")
	public ResponseEntity<?> listarMisDocumentos(HttpSession session) {

		Integer uid = web.getUserId(session);
		if (uid == null) {
			return ResponseEntity.status(401).body("No autenticado");
		}

		var usuario = usuarioRepo.findById(uid).orElse(null);
		if (usuario == null) {
			web.invalidate(session);
			return ResponseEntity.status(401).body("No autenticado");
		}

		var persona = usuario.getPersona();
		if (persona == null) {
			return ResponseEntity.badRequest().body("Cliente no encontrado");
		}

		List<Documento> docs = documentoRepo.findByPersona_IdPersona(persona.getIdPersona());

		DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

		var dto = docs.stream().map(d -> toDocumentoDTO(d, fmt)).toList();

		return ResponseEntity.ok(dto);
	}

	/**
	 * Endpoint para el ADMIN: lista documentos de una persona EXCLUYENDO los ELIMINADO.
	 * Los ELIMINADO ya no forman parte del flujo operativo del admin.
	 */
	@GetMapping("/cliente/{idCliente}")
	public ResponseEntity<?> listarPorCliente(@PathVariable Integer idCliente, HttpSession session) {

		if (!web.isAdmin(session)) {
			return ResponseEntity.status(403).body("No autorizado");
		}

		var personaOpt = personaRepo.findById(idCliente);
		if (personaOpt.isEmpty()) {
			return ResponseEntity.notFound().build();
		}

		DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

		// Cambio 2: excluir ELIMINADO del panel operativo del admin
		var dto = documentoRepo.findByPersona_IdPersona(idCliente).stream()
				.filter(d -> !"ELIMINADO".equalsIgnoreCase(d.getEstadoRevision()))
				.map(d -> toDocumentoDTO(d, fmt))
				.toList();

		return ResponseEntity.ok(dto);
	}

	@GetMapping("/persona/{idPersona}")
	public ResponseEntity<?> listar(@PathVariable Integer idPersona, HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		var fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

		// También excluye ELIMINADO en la vista de fila del admin
		var docs = documentoRepo.findByPersona_IdPersona(idPersona).stream()
				.filter(d -> !"ELIMINADO".equalsIgnoreCase(d.getEstadoRevision()))
				.map(d -> new DocumentoRowDTO(d.getIdDocumento(),
						d.getTipoDocumento() != null ? d.getTipoDocumento().getIdTipoDocumento() : null,
						d.getTipoDocumento() != null ? d.getTipoDocumento().getDescripcion() : "—", d.getArchivoPath(),
						d.getEstadoRevision(), d.getDateCreate() != null ? d.getDateCreate().format(fmt) : ""))
				.toList();

		return ResponseEntity.ok(docs);
	}

	@GetMapping("/{idDocumento}/download")
	public ResponseEntity<?> download(@PathVariable Integer idDocumento, HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		var doc = documentoRepo.findById(idDocumento).orElse(null);
		if (doc == null) return ResponseEntity.notFound().build();

		// Cambio 2: bloquear descarga de docs eliminados
		if ("ELIMINADO".equalsIgnoreCase(doc.getEstadoRevision())) {
			return ResponseEntity.status(410).body("El documento fue eliminado");
		}

		Path abs = documentoService.resolveFromRelative(doc.getArchivoPath());
		if (!Files.exists(abs)) return ResponseEntity.status(404).body("Archivo no encontrado");

		Resource res = new FileSystemResource(abs.toFile());

		String filename = abs.getFileName().toString();
		return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"").contentType(MediaType.APPLICATION_OCTET_STREAM).body(res);
	}

	// ─────────────────────────────────────────────────────────────────────────────
	// Utilidad interna
	// ─────────────────────────────────────────────────────────────────────────────

	private DocumentoDTO toDocumentoDTO(Documento d, DateTimeFormatter fmt) {
		String tipo = d.getTipoDocumento() != null ? d.getTipoDocumento().getDescripcion() : "—";
		Integer idTipoDoc = d.getTipoDocumento() != null ? d.getTipoDocumento().getIdTipoDocumento() : null;
		boolean esBoleta = d.getTipoDocumento() != null && TIPO_BOLETA.equalsIgnoreCase(tipo);
		boolean esEliminado = "ELIMINADO".equalsIgnoreCase(d.getEstadoRevision());

		// Extraemos el nombre del archivo de la ruta aunque el archivo ya no exista
		String nombreArchivo = "";
		try {
			nombreArchivo = Paths.get(d.getArchivoPath()).getFileName().toString();
		} catch (Exception ignored) {
			nombreArchivo = d.getArchivoPath() != null ? d.getArchivoPath() : "";
		}

		return new DocumentoDTO(
				d.getIdDocumento(),
				idTipoDoc,
				tipo,
				nombreArchivo,
				d.getDateCreate() != null ? d.getDateCreate().format(fmt) : "",
				d.getEstadoRevision(),
				d.getFechaVencimiento() != null ? d.getFechaVencimiento().format(fmtV) : "",
				d.getObservacion(),
				esBoleta,
				esEliminado
		);
	}

}
