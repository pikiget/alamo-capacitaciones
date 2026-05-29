package com.cona.capacitacion.controller.api.seguimiento;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.cona.capacitacion.dto.correo.EmailAttachment;
import com.cona.capacitacion.model.SegCorreoEnvio;
import com.cona.capacitacion.service.SeguimientoCorreoService;
import com.cona.capacitacion.service.correo.chat.ChatCorreoService;
import com.cona.capacitacion.service.correo.chat.ChatCorreoService.EnvioResult;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/seguimiento/correos")
@RequiredArgsConstructor
public class SeguimientoCorreoController {

	private final WebSessionUtil sessionUtil;
	private final SeguimientoCorreoService service;
	private final ChatCorreoService chatCorreoService;

	// ── Individual ──────────────────────────────────────────────────────────────

	/*
	@PostMapping(value = "/enviar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<?> enviar(
			@RequestParam("idRegistro") Integer idRegistro,
			@RequestParam(value = "ref", required = false) String ref,
			@RequestParam(value = "asunto", required = false) String asunto,
			@RequestParam("cuerpo") String cuerpo,
			@RequestParam(value = "nota", required = false) String nota,
			@RequestPart(value = "files", required = false) List<MultipartFile> files,
			HttpSession session) throws IOException {

		Integer idAdmin = sessionUtil.getUserId(session);
		List<EmailAttachment> attachments = buildAttachments(files);

		SegCorreoEnvio r;
		if (attachments.isEmpty()) {
			r = service.crearYEnviar(idRegistro, idAdmin, ref, asunto, cuerpo, nota);
		} else {
			r = service.crearYEnviarConAdjuntos(idRegistro, idAdmin, ref, asunto, cuerpo, nota, attachments);
		}

		return ResponseEntity.ok(Map.of("status", "OK", "idCorreo", r.getIdCorreo(), "estado", r.getEstado().name()));
	}
	*/
	
	// ── Reintentar (sin adjuntos — transient, no se persisten) ─────────────────

	@PostMapping("/{idCorreo}/reintentar")
	public ResponseEntity<?> reintentar(@PathVariable Long idCorreo) {
		String estado = service.enviarAhora(idCorreo);
		return ResponseEntity.ok(Map.of("status", "OK", "estado", estado));
	}

	// ── Historial ───────────────────────────────────────────────────────────────

	@GetMapping("/{idRegistro}")
	public List<SegCorreoEnvio> listar(@PathVariable Integer idRegistro) {
		return service.ultimosPorRegistro(idRegistro);
	}

	// ── Bulk ─────────────────────────────────────────────────────────────────────

	@PostMapping(value = "/bulk/enviar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<?> enviarBulk(
			@RequestParam("ids") List<Integer> ids,
			@RequestParam(value = "tipoProceso", required = false, defaultValue = "SEGUIMIENTO_GENERAL") String tipoProceso,
			@RequestParam(value = "asunto", required = false) String asunto,
			@RequestParam("cuerpo") String cuerpo,
			@RequestPart(value = "files", required = false) List<MultipartFile> files,
			HttpSession session) throws IOException {

		Integer idAdmin = sessionUtil.getUserId(session);

		if (ids == null || ids.isEmpty()) {
			return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Faltan ids"));
		}
		if (cuerpo == null || cuerpo.isBlank()) {
			return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "El cuerpo no puede estar vacío"));
		}
		if (tipoProceso == null || tipoProceso.isBlank()) {
			return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Debes seleccionar un tipo de proceso"));
		}

		int ok = 0;
		int fail = 0;
		List<Map<String, Object>> results = new ArrayList<>();

		for (Integer idRegistro : ids) {
			try {
				// Usa ChatCorreoService para que cada correo quede registrado en la
				// bandeja con trazabilidad completa (tb_chat_correo + tb_chat_mensaje +
				// token [ref:chat-NNN] en el cuerpo para vincular respuestas futuras).
				EnvioResult result = chatCorreoService.enviarYCrearChat(idRegistro, idAdmin, tipoProceso, asunto, cuerpo, files);
				if (result.enviado()) {
					ok++;
					results.add(Map.of("idRegistro", idRegistro, "status", "OK"));
				} else {
					fail++;
					String motivo = result.errorEnvio() != null ? result.errorEnvio() : "Error al enviar";
					results.add(Map.of("idRegistro", idRegistro, "status", "ERROR", "error", motivo));
				}
			} catch (Exception ex) {
				fail++;
				results.add(Map.of("idRegistro", idRegistro, "status", "ERROR",
						"error", ex.getMessage() != null ? ex.getMessage() : "Error desconocido"));
			}
		}

		return ResponseEntity.ok(Map.of("status", "OK", "ok", ok, "fail", fail, "results", results));
	}

	// ── Helper ───────────────────────────────────────────────────────────────────

	private static final int MAX_FILES = 3;
	private static final long MAX_FILE_BYTES = 5L * 1024 * 1024;   // 5 MB por archivo
	private static final long MAX_TOTAL_BYTES = 10L * 1024 * 1024; // 10 MB total

	private List<EmailAttachment> buildAttachments(List<MultipartFile> files) throws IOException {
		List<EmailAttachment> result = new ArrayList<>();
		if (files == null || files.isEmpty()) return result;

		if (files.size() > MAX_FILES)
			throw new IllegalArgumentException("Máximo " + MAX_FILES + " archivos por envío");

		long totalBytes = 0;
		for (MultipartFile f : files) {
			if (f == null || f.isEmpty()) continue;
			if (f.getSize() > MAX_FILE_BYTES)
				throw new IllegalArgumentException("El archivo \"" + f.getOriginalFilename() + "\" supera los 5 MB");
			totalBytes += f.getSize();
			if (totalBytes > MAX_TOTAL_BYTES)
				throw new IllegalArgumentException("El total de adjuntos supera los 10 MB");

			String filename = f.getOriginalFilename() != null ? f.getOriginalFilename() : "adjunto";
			String contentType = f.getContentType() != null ? f.getContentType() : "application/octet-stream";
			result.add(new EmailAttachment(filename, contentType, f.getBytes(), "attachment", null));
		}
		return result;
	}
}
