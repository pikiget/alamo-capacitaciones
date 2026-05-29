package com.cona.capacitacion.controller.usuario.scorm;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.dto.scorm.SolicitudScormCreateDto;
import com.cona.capacitacion.service.scorm.ScormPortalService;
import com.cona.capacitacion.web.util.WebSessionUtil;
import org.springframework.http.HttpStatus;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

import java.net.URI;

import org.springframework.http.HttpHeaders;

@RestController
@RequestMapping("/api/scorm")
@RequiredArgsConstructor

public class ScormPortalController {

    private final ScormPortalService scormPortalService;
    private final WebSessionUtil web;

    @GetMapping("/cursos")
    public ResponseEntity<?> listarCursos(HttpSession session) {
        Integer uid = web.getUserId(session);
        if (uid == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("ok", false, "message", "Sesión expirada."));
        }

        return ResponseEntity.ok(Map.of(
                "ok", true,
                "data", scormPortalService.listarCursosParaPortal(uid)
        ));
    }

    @PostMapping("/cursos/{idCursoScorm}/solicitudes")
    public ResponseEntity<?> solicitarAcceso(
            @PathVariable Integer idCursoScorm,
            @RequestBody(required = false) SolicitudScormCreateDto dto,
            HttpSession session
    ) {
        Integer uid = web.getUserId(session);
        if (uid == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("ok", false, "message", "Sesión expirada."));
        }

        try {
            scormPortalService.solicitarAcceso(
                    uid,
                    idCursoScorm,
                    dto != null ? dto.getObservacionUsuario() : null
            );
            return ResponseEntity.ok(Map.of(
                    "ok", true,
                    "message", "Tu solicitud fue enviada correctamente."
            ));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "ok", false,
                    "message", ex.getMessage()
            ));
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "ok", false,
                    "message", "No se pudo registrar la solicitud."
            ));
        }
    }

    @GetMapping("/mis-solicitudes")
    public ResponseEntity<?> listarMisSolicitudes(HttpSession session) {
        Integer uid = web.getUserId(session);
        if (uid == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("ok", false, "message", "Sesión expirada."));
        }

        return ResponseEntity.ok(Map.of(
                "ok", true,
                "data", scormPortalService.listarMisSolicitudes(uid)
        ));
    }

    @GetMapping("/cursos/{idCursoScorm}/launch")
    public ResponseEntity<?> launchCurso(
            @PathVariable Integer idCursoScorm,
            HttpSession session
    ) {
        Integer uid = web.getUserId(session);
        if (uid == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("ok", false, "message", "Sesión expirada."));
        }

        try {
            String redirectUrl = scormPortalService.generarLaunchUrl(uid, idCursoScorm);
            HttpHeaders headers = new HttpHeaders();
            headers.setLocation(URI.create(redirectUrl));
            return new ResponseEntity<>(headers, HttpStatus.FOUND);

        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "ok", false,
                    "message", ex.getMessage()
            ));
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "ok", false,
                    "message", "No se pudo abrir el curso."
            ));
        }
    }
    
}