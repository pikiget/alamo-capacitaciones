package com.cona.capacitacion.controller.api.documentoOcr;

import java.util.Map;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.service.BoletaOcrWorkflowService;
import com.cona.capacitacion.web.util.WebSessionUtil;

@RestController
@RequestMapping("/api/documentos")
@RequiredArgsConstructor
public class DocumentoOcrWorkflowController {

	private final WebSessionUtil web;
	private final BoletaOcrWorkflowService workflow;

	// AHORA suben tambien DNI
	
	@PostMapping(value = "/boleta/ocr-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<?> uploadBoletaConOcr(@RequestParam("file") MultipartFile file, HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		Integer adminId = web.getUserId(session);
		if (adminId == null) return ResponseEntity.status(401).body("No autenticado");

		if (file == null || file.isEmpty())
			return ResponseEntity.badRequest().body("Archivo vacío.");

		try {
			return ResponseEntity.ok(workflow.uploadBoletaConOcr(file, adminId));
		} catch (IllegalArgumentException e) {
			// 422: OCR no encontró DNI o no hay persona en BD
			return ResponseEntity.unprocessableEntity().body(Map.of("ok", false, "error", e.getMessage()));
		} catch (Exception e) {
			return ResponseEntity.status(500).body(Map.of("ok", false, "error", e.getMessage()));
		}
	}
	
	
	@PostMapping(value = "/boleta/ocr-batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<?> uploadBoletasConOcrBatch(@RequestParam("files") MultipartFile[] files,
			HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		Integer adminId = web.getUserId(session);
		if (adminId == null) return ResponseEntity.status(401).body("No autenticado");

		if (files == null || files.length == 0) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "No se recibieron archivos."));
		}

		var out = new java.util.LinkedHashMap<String, Object>();
		int ok = 0, fail = 0;

		for (MultipartFile f : files) {
			String key = (f == null ? "null" : (f.getOriginalFilename() == null ? "sin_nombre" : f.getOriginalFilename()));
			try {
				if (f == null || f.isEmpty()) {
					out.put(key, Map.of("ok", false, "error", "Archivo vacío."));
					fail++;
					continue;
				}
				Map<String, Object> res = workflow.uploadBoletaConOcr(f, adminId); // reutiliza el flujo 1 a 1
				out.put(key, res);
				ok++;
			} catch (IllegalArgumentException e) {
				out.put(key, Map.of("ok", false, "error", e.getMessage()));
				fail++;
			} catch (Exception e) {
				out.put(key, Map.of("ok", false, "error", e.getMessage()));
				fail++;
			}
		}

		return ResponseEntity.ok(Map.of("ok", true, "total", files.length, "success", ok, "failed", fail, "results", out));
	}
	
}
