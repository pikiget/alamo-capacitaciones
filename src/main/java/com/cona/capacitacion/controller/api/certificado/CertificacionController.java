package com.cona.capacitacion.controller.api.certificado;

import com.cona.capacitacion.service.CertificacionService;
import com.cona.capacitacion.service.CertificacionService.ResultadoCarga;
import com.cona.capacitacion.service.CertificacionService.ResultadoIndividual;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/certificacion")
public class CertificacionController {

    private final CertificacionService certificacionService;

    public CertificacionController(CertificacionService certificacionService) {
        this.certificacionService = certificacionService;
    }

	@PostMapping("/cargar-zip")
	public ResponseEntity<?> cargarZip(@RequestParam("archivo") MultipartFile archivo,
			@RequestParam("idCampania") Integer idCampania, @AuthenticationPrincipal UserDetails userDetails) {

		if (archivo == null || archivo.isEmpty()) {
			return ResponseEntity.badRequest().body(Map.of("error", "No se recibió ningún archivo."));
		}

		String fname = archivo.getOriginalFilename() != null ? archivo.getOriginalFilename().toLowerCase() : "";
		if (!fname.endsWith(".zip") && !fname.endsWith(".rar")) {
			return ResponseEntity.badRequest().body(Map.of("error", "Solo se permiten archivos .zip o .rar"));
		}

		if (idCampania == null) {
			return ResponseEntity.badRequest().body(Map.of("error", "Debe seleccionar una campaña."));
		}

		try {
			String usuario = userDetails != null ? userDetails.getUsername() : "SISTEMA";
			ResultadoCarga resultado = certificacionService.procesarArchivo(archivo, idCampania, usuario);

			List<Map<String, String>> errores = resultado.detalleErrores().stream().map(e -> {
				Map<String, String> m = new LinkedHashMap<>();
				m.put("bloque", e.getBloque());
				m.put("dni", e.getDni());
				m.put("archivo", e.getArchivo());
				m.put("estado", e.getEstado().name());
				m.put("motivo", e.getMotivo());
				return m;
			}).toList();

			Map<String, Object> resp = new LinkedHashMap<>();
			resp.put("idLote", resultado.idLote());
			resp.put("totalArchivos", resultado.totalArchivos());
			resp.put("guardados", resultado.guardados());
			resp.put("errores", resultado.errores());
			resp.put("detalleErrores", errores);

			return ResponseEntity.ok(resp);

		} catch (IllegalArgumentException ex) {
			return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
		} catch (Exception ex) {
			return ResponseEntity.internalServerError().body(Map.of("error", "Error procesando archivo comprimido: " + ex.getMessage()));
		}
	}

	@PostMapping("/cargar-individual")
	public ResponseEntity<?> cargarIndividual(@RequestParam("dni") String dni,
			@RequestParam("idCampania") Integer idCampania, @RequestParam("archivo") MultipartFile archivo,
			@AuthenticationPrincipal UserDetails userDetails) {

		if (dni == null || !dni.matches("\\d{8}")) {
			return ResponseEntity.badRequest().body(Map.of("error", "El DNI debe tener 8 dígitos."));
		}

		if (archivo == null || archivo.isEmpty()) {
			return ResponseEntity.badRequest().body(Map.of("error", "No se recibió ningún archivo."));
		}

		String fname = archivo.getOriginalFilename() != null ? archivo.getOriginalFilename().toLowerCase() : "";
		if (!fname.endsWith(".pdf")) {
			return ResponseEntity.badRequest().body(Map.of("error", "Solo se permite un archivo PDF."));
		}

		if (idCampania == null) {
			return ResponseEntity.badRequest().body(Map.of("error", "Debe seleccionar una campaña."));
		}

		try {
			String usuario = userDetails != null ? userDetails.getUsername() : "SISTEMA";
			ResultadoIndividual resultado = certificacionService.procesarCargaIndividual(dni, idCampania, archivo, usuario);

			Map<String, Object> resp = new LinkedHashMap<>();
			resp.put("idLote", resultado.idLote());
			resp.put("dni", resultado.dni());
			resp.put("archivo", resultado.archivo());
			resp.put("rutaRelativa", resultado.rutaRelativa());
			resp.put("estado", resultado.estado());

			return ResponseEntity.ok(resp);

		} catch (IllegalArgumentException ex) {
			return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
		} catch (Exception ex) {
			return ResponseEntity.internalServerError().body(Map.of("error", "Error procesando carga individual: " + ex.getMessage()));
		}
	}

	@GetMapping("/campanias")
	public ResponseEntity<?> listarCampanias() {
		return ResponseEntity.ok(certificacionService.listarCampaniasParaSelect());
	}
}