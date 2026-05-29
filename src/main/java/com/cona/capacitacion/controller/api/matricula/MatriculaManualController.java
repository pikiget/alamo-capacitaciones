package com.cona.capacitacion.controller.api.matricula;

import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.dto.matricula.MatriculaManualRequest;
import com.cona.capacitacion.service.MatriculaManualService;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/matricula/manual")
@RequiredArgsConstructor
public class MatriculaManualController {

    private final MatriculaManualService matriculaManualService;

    @GetMapping("/campanias")
    public ResponseEntity<?> listarCampanias() {
        return ResponseEntity.ok(Map.of("ok", true, "message", "Campañas obtenidas correctamente.",
                "data", matriculaManualService.listarCampanias()));
    }

    @GetMapping("/campanias/{idCampania}/cursos")
    public ResponseEntity<?> listarCursos(@PathVariable Integer idCampania) {
        return ResponseEntity.ok(Map.of("ok", true, "message", "Cursos obtenidos correctamente.",
                "data", matriculaManualService.listarCursosPorCampania(idCampania)));
    }

    @PostMapping("/preview")
    public ResponseEntity<?> preview(@RequestBody @Valid MatriculaManualRequest req) {
        return ResponseEntity.ok(Map.of("ok", true, "message", "Validación previa completada.",
                "data", matriculaManualService.preview(req)));
    }

    @PostMapping("/crear")
    public ResponseEntity<?> crearManual(@RequestBody @Valid MatriculaManualRequest req,
            HttpSession session) {
        return ResponseEntity.ok(Map.of("ok", true, "message", "Matrícula manual generada correctamente.",
                "data", matriculaManualService.crearManual(req, session)));
    }

    // -------------------------------------------------------------------------
    // Exception handlers
    // -------------------------------------------------------------------------

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> handleIllegalArgument(IllegalArgumentException ex) {
        Map<String, Object> body = new HashMap<>();
        body.put("ok", false);
        body.put("message", ex.getMessage());
        body.put("data", null);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<?> handleSecurity(SecurityException ex) {
        Map<String, Object> body = new HashMap<>();
        body.put("ok", false);
        body.put("message", ex.getMessage());
        body.put("data", null);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleGeneral(Exception ex) {
        ex.printStackTrace();
        Map<String, Object> body = new HashMap<>();
        body.put("ok", false);
        body.put("message", "Ocurrió un error interno al procesar la solicitud.");
        body.put("data", null);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}
