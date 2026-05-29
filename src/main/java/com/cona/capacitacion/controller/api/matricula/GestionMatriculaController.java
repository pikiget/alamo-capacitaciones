package com.cona.capacitacion.controller.api.matricula;

import com.cona.capacitacion.dto.matricula.GestionMatriculaActualizarRequest;
import com.cona.capacitacion.dto.matricula.GestionMatriculaDetalleDto;
import com.cona.capacitacion.service.GestionMatriculaService;
import com.cona.capacitacion.service.alamo.AlamoWebhookService;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/matricula/gestion")
@RequiredArgsConstructor
public class GestionMatriculaController {

    private final GestionMatriculaService gestionService;
    private final WebSessionUtil web;
    private final AlamoWebhookService alamoWebhook;

    // =========================================================================
    // LISTADO PAGINADO
    // =========================================================================

    @GetMapping("/listado")
    public ResponseEntity<?> listado(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idGrupo,
            @RequestParam(required = false) String estadoAcademico,
            @RequestParam(required = false) String busqueda,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "20") int size,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        Map<String, Object> result = gestionService.obtenerListadoPaginado(
                idCampania, idCurso, idGrupo, estadoAcademico, busqueda, safePage, safeSize);

        return ResponseEntity.ok(result);
    }

    // =========================================================================
    // EXPORTAR EXCEL
    // =========================================================================

    @GetMapping("/exportar")
    public ResponseEntity<Resource> exportar(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idGrupo,
            @RequestParam(required = false) String estadoAcademico,
            @RequestParam(required = false) String busqueda,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).build();

        byte[] bytes = gestionService.exportarExcel(idCampania, idCurso, idGrupo, estadoAcademico, busqueda);

        ByteArrayResource resource = new ByteArrayResource(bytes);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"gestion-matriculas.xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .contentLength(bytes.length)
                .body(resource);
    }

    // =========================================================================
    // DETALLE PARA MODAL DE EDICIÓN
    // =========================================================================

    @GetMapping("/{idMatricula}")
    public ResponseEntity<?> detalle(
            @PathVariable Integer idMatricula,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

        GestionMatriculaDetalleDto dto = gestionService.obtenerDetalle(idMatricula);
        if (dto == null) return ResponseEntity.notFound().build();

        return ResponseEntity.ok(dto);
    }

    // =========================================================================
    // ACTUALIZAR ESTADO MATRÍCULA Y/O ESTADO ACADÉMICO
    // =========================================================================

    @PutMapping("/{idMatricula}")
    public ResponseEntity<?> actualizar(
            @PathVariable Integer idMatricula,
            @RequestBody GestionMatriculaActualizarRequest req,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

        Integer idAdmin = web.getUserId(session);
        gestionService.actualizar(idMatricula, req, idAdmin);

        alamoWebhook.enviarEvento(idAdmin, "MATRICULA", null, "ACTUALIZADA",
                "Matrícula #" + idMatricula + " actualizada", null);

        return ResponseEntity.ok(Map.of("ok", true, "message", "Matrícula actualizada correctamente."));
    }

    // =========================================================================
    // Exception handlers
    // =========================================================================

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> handleIllegalArgument(IllegalArgumentException ex) {
        Map<String, Object> body = new HashMap<>();
        body.put("ok", false);
        body.put("message", ex.getMessage());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<?> handleIllegalState(IllegalStateException ex) {
        Map<String, Object> body = new HashMap<>();
        body.put("ok", false);
        body.put("message", ex.getMessage());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleGeneral(Exception ex) {
        ex.printStackTrace();
        Map<String, Object> body = new HashMap<>();
        body.put("ok", false);
        body.put("message", "Ocurrió un error interno al procesar la solicitud.");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}
