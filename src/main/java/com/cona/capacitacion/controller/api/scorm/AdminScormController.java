package com.cona.capacitacion.controller.api.scorm;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.model.CertificadoScorm;
import com.cona.capacitacion.service.scorm.AdminScormService;
import com.cona.capacitacion.service.scorm.ScormCertificadoService;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

@RestController
@RequestMapping("/api/admin/scorm")
@RequiredArgsConstructor
public class AdminScormController {

    private final AdminScormService adminScormService;
    private final WebSessionUtil web;
    private final ScormCertificadoService scormCertificadoService;
    
    // ────────────── CURSOS (para filtros) ──────────────

    @GetMapping("/cursos")
    public ResponseEntity<?> listarCursos(HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        return ok(adminScormService.listarCursosParaFiltros());
    }

    // ────────────── SOLICITUDES ──────────────

    @GetMapping("/solicitudes")
    public ResponseEntity<?> listarSolicitudes(HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        return ok(adminScormService.listarTodasLasSolicitudes());
    }

    @PostMapping("/solicitudes/{idSolicitud}/aprobar")
    public ResponseEntity<?> aprobar(
            @PathVariable Integer idSolicitud,
            HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        Integer idAdmin = web.getUserId(session);
        try {
            adminScormService.aprobarSolicitud(idSolicitud, idAdmin);
            return ResponseEntity.ok(Map.of("ok", true, "message", "Solicitud aprobada correctamente."));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().body(Map.of("ok", false, "message", ex.getMessage()));
        }
    }

    @PostMapping("/solicitudes/{idSolicitud}/observar")
    public ResponseEntity<?> observar(
            @PathVariable Integer idSolicitud,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        String obs = body.getOrDefault("observacionAdmin", "").trim();
        if (obs.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "La observación es obligatoria."));
        }
        Integer idAdmin = web.getUserId(session);
        try {
            adminScormService.observarSolicitud(idSolicitud, obs, idAdmin);
            return ResponseEntity.ok(Map.of("ok", true, "message", "Solicitud observada."));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().body(Map.of("ok", false, "message", ex.getMessage()));
        }
    }

    @PostMapping("/solicitudes/{idSolicitud}/rechazar")
    public ResponseEntity<?> rechazar(
            @PathVariable Integer idSolicitud,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        String obs = body.getOrDefault("observacionAdmin", "").trim();
        if (obs.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "message", "La observación es obligatoria."));
        }
        Integer idAdmin = web.getUserId(session);
        try {
            adminScormService.rechazarSolicitud(idSolicitud, obs, idAdmin);
            return ResponseEntity.ok(Map.of("ok", true, "message", "Solicitud rechazada."));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().body(Map.of("ok", false, "message", ex.getMessage()));
        }
    }

    // ────────────── INSCRIPCIONES ──────────────

    @GetMapping("/inscripciones")
    public ResponseEntity<?> listarInscripciones(HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        return ok(adminScormService.listarTodasLasInscripciones());
    }

    @GetMapping("/inscripciones/{idInscripcion}")
    public ResponseEntity<?> detalleInscripcion(
            @PathVariable Integer idInscripcion,
            HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        try {
            return ok(adminScormService.obtenerDetalleInscripcion(idInscripcion));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "message", ex.getMessage()));
        }
    }

    @PostMapping("/inscripciones/{idInscripcion}/sincronizar")
    public ResponseEntity<?> sincronizarInscripcion(
            @PathVariable Integer idInscripcion,
            HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        try {
            return ok(adminScormService.sincronizarInscripcion(idInscripcion));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().body(Map.of("ok", false, "message", ex.getMessage()));
        }
    }

    @PostMapping("/inscripciones/sincronizar")
    public ResponseEntity<?> sincronizarInscripciones(HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();

        try {
            int total = adminScormService.sincronizarTodasLasInscripciones();
            return ResponseEntity.ok(Map.of(
                    "ok", true,
                    "message", "Sincronización completada.",
                    "total", total
            ));
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "ok", false,
                    "message", ex.getMessage()
            ));
        }
    }
    
	@PostMapping("/inscripciones/{idInscripcion}/certificado/generar")
	public ResponseEntity<?> generarYGuardarCertificado(@PathVariable Integer idInscripcion, HttpSession session) {

		if (!web.isAdmin(session)) return forbidden();

		try {
			CertificadoScorm cert = scormCertificadoService.generarYGuardarCertificado(idInscripcion);

			return ResponseEntity.ok(Map.of("ok", true, "message", "Certificado generado correctamente.", "idCertificadoScorm",
					cert.getIdCertificadoScorm(), "codigoCertificado", cert.getCodigoCertificado()));

		} catch (IllegalArgumentException | IllegalStateException ex) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", ex.getMessage()));
		} catch (Exception ex) {
			return ResponseEntity.internalServerError().body(Map.of("ok", false, "message", ex.getMessage()));
		}
	}
    
	
	
	@GetMapping("/certificados/{idCertificado}/ver")
	public ResponseEntity<?> verCertificado(@PathVariable Integer idCertificado, HttpSession session) {

		if (!web.isAdmin(session)) return forbidden();

		try {
			CertificadoScorm cert = scormCertificadoService.obtenerCertificadoEmitido(idCertificado);
			byte[] pdf = scormCertificadoService.leerArchivoCertificado(idCertificado);

			return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + cert.getNombreArchivo() + "\"")
					.contentType(MediaType.APPLICATION_PDF).body(pdf);

		} catch (IllegalArgumentException | IllegalStateException ex) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", ex.getMessage()));
		} catch (Exception ex) {
			return ResponseEntity.internalServerError().body(Map.of("ok", false, "message", ex.getMessage()));
		}
	}

	@GetMapping("/certificados/{idCertificado}/descargar")
	public ResponseEntity<?> descargarCertificado(@PathVariable Integer idCertificado, HttpSession session) {

		if (!web.isAdmin(session)) return forbidden();

		try {
			CertificadoScorm cert = scormCertificadoService.obtenerCertificadoEmitido(idCertificado);
			byte[] pdf = scormCertificadoService.leerArchivoCertificado(idCertificado);

			return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + cert.getNombreArchivo() + "\"")
					.contentType(MediaType.APPLICATION_PDF).body(pdf);

		} catch (IllegalArgumentException | IllegalStateException ex) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", ex.getMessage()));
		} catch (Exception ex) {
			return ResponseEntity.internalServerError().body(Map.of("ok", false, "message", ex.getMessage()));
		}
	}
	
	
	
	
    // ────────────── HELPERS ──────────────

    private ResponseEntity<?> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("ok", false, "message", "Acceso denegado."));
    }

    private ResponseEntity<?> ok(Object data) {
        return ResponseEntity.ok(Map.of("ok", true, "data", data));
    }
}
