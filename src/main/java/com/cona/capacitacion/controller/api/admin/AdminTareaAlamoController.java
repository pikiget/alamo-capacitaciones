package com.cona.capacitacion.controller.api.admin;

import com.cona.capacitacion.model.TareaAlamo;
import com.cona.capacitacion.repository.ITareaAlamoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Endpoints de admin del panel Capacitaciones para visualizar y gestionar
 * tareas recibidas desde Álamo RRHH. Acceso por sesión (no requiere token).
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/tareas-alamo")
@RequiredArgsConstructor
public class AdminTareaAlamoController {

    private final ITareaAlamoRepository tareaRepo;

    @GetMapping
    public ResponseEntity<List<TareaAlamo>> listar(
            @RequestParam(required = false) String estado) {
        List<TareaAlamo> lista = estado != null
                ? tareaRepo.findByEstadoOrderByRecibidaEnDesc(estado)
                : tareaRepo.findAll();
        return ResponseEntity.ok(lista);
    }

    @PostMapping("/{id}/completar")
    public ResponseEntity<?> completar(@PathVariable Integer id) {
        return tareaRepo.findById(id).map(t -> {
            if ("COMPLETADA".equals(t.getEstado())) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "La tarea ya está completada"));
            }
            t.setEstado("COMPLETADA");
            t.setPorcentaje(100);
            t.setCompletadaEn(LocalDateTime.now());
            tareaRepo.save(t);
            log.info("Tarea Álamo {} marcada COMPLETADA por admin de Capacitaciones", id);
            return ResponseEntity.ok(Map.of("message", "Tarea marcada como completada"));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/{id}/estado")
    public ResponseEntity<?> cambiarEstado(
            @PathVariable Integer id,
            @RequestBody Map<String, String> body) {
        String nuevoEstado = body.get("estado");
        if (nuevoEstado == null || nuevoEstado.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "estado requerido"));
        }
        return tareaRepo.findById(id).map(t -> {
            t.setEstado(nuevoEstado);
            if ("COMPLETADA".equals(nuevoEstado)) {
                t.setPorcentaje(100);
                t.setCompletadaEn(LocalDateTime.now());
            }
            tareaRepo.save(t);
            return ResponseEntity.ok(Map.of("message", "Estado actualizado"));
        }).orElse(ResponseEntity.notFound().build());
    }
}
