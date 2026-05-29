package com.cona.capacitacion.controller.api.alamo;

import com.cona.capacitacion.model.TareaAlamo;
import com.cona.capacitacion.repository.IPersonaRepository;
import com.cona.capacitacion.repository.ITareaAlamoRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Endpoints para la integración con el sistema Álamo RRHH.
 * Autenticación: cabecera X-Alamo-Token (no requiere sesión de usuario).
 */
@Slf4j
@RestController
@RequestMapping("/api/alamo/tareas")
@RequiredArgsConstructor
public class TareaAlamoController {

    private final ITareaAlamoRepository tareaRepo;
    private final IPersonaRepository    personaRepo;
    private final JdbcTemplate          jdbc;

    @Value("${alamo.webhook.token}")
    private String tokenEsperado;

    // ── Recibir tarea desde Álamo ─────────────────────────────
    @PostMapping
    public ResponseEntity<?> recibirTarea(
            HttpServletRequest request,
            @RequestBody Map<String, Object> payload) {

        if (!tokenEsperado.equals(request.getHeader("X-Alamo-Token"))) {
            return ResponseEntity.status(401).body(Map.of("error", "Token inválido"));
        }

        try {
            Integer idTareaOrigen = getInt(payload, "idTareaOrigen");
            String dniResponsable  = getString(payload, "dniResponsable");
            String titulo          = getString(payload, "titulo");
            String descripcion     = getString(payload, "descripcion");
            String prioridad       = getString(payload, "prioridad");
            String fechaLimiteStr  = getString(payload, "fechaLimite");

            // Idempotente: si ya existe, actualiza
            TareaAlamo tarea = tareaRepo.findByIdTareaOrigen(idTareaOrigen)
                    .orElse(new TareaAlamo());

            tarea.setIdTareaOrigen(idTareaOrigen);
            tarea.setDniResponsable(dniResponsable);
            tarea.setTitulo(titulo != null ? titulo : "Sin título");
            tarea.setDescripcion(descripcion);
            tarea.setPrioridad(prioridad != null ? prioridad : "MEDIA");
            tarea.setFechaLimite(fechaLimiteStr != null ? LocalDate.parse(fechaLimiteStr) : null);

            if (tarea.getRecibidaEn() == null) tarea.setRecibidaEn(LocalDateTime.now());

            // Resolver idPersona por DNI
            personaRepo.findByDni(dniResponsable)
                    .ifPresent(p -> tarea.setIdPersona(p.getIdPersona()));

            TareaAlamo saved = tareaRepo.save(tarea);
            log.info("Tarea Álamo recibida: id={} dni={} titulo={}", saved.getIdTareaAlamo(), dniResponsable, titulo);

            return ResponseEntity.ok(Map.of(
                    "idTareaAlamo", saved.getIdTareaAlamo(),
                    "message",      "Tarea recibida"
            ));

        } catch (Exception e) {
            log.error("Error recibiendo tarea de Álamo: {}", e.getMessage(), e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ── Listar tareas de un colaborador por DNI ───────────────
    @GetMapping("/por-dni/{dni}")
    public ResponseEntity<List<TareaAlamo>> porDni(@PathVariable String dni) {
        return ResponseEntity.ok(tareaRepo.findByDniResponsableOrderByRecibidaEnDesc(dni));
    }

    // ── Listar todas las tareas Álamo (admin) ─────────────────
    @GetMapping
    public ResponseEntity<List<TareaAlamo>> todas(
            HttpServletRequest request,
            @RequestParam(required = false) String estado) {

        if (!tokenEsperado.equals(request.getHeader("X-Alamo-Token"))) {
            return ResponseEntity.status(401).build();
        }

        List<TareaAlamo> lista = estado != null
                ? tareaRepo.findByEstadoOrderByRecibidaEnDesc(estado)
                : tareaRepo.findAll();
        return ResponseEntity.ok(lista);
    }

    // ── Completar tarea y notificar a Álamo ───────────────────
    @PostMapping("/{id}/completar")
    public ResponseEntity<?> completar(
            HttpServletRequest request,
            @PathVariable Integer id) {

        if (!tokenEsperado.equals(request.getHeader("X-Alamo-Token"))) {
            return ResponseEntity.status(401).body(Map.of("error", "Token inválido"));
        }

        return tareaRepo.findById(id).map(t -> {
            t.setEstado("COMPLETADA");
            t.setPorcentaje(100);
            t.setCompletadaEn(LocalDateTime.now());
            tareaRepo.save(t);
            log.info("Tarea Álamo {} marcada COMPLETADA", id);
            return ResponseEntity.ok(Map.of("message", "Tarea completada"));
        }).orElse(ResponseEntity.notFound().build());
    }

    // ── Lista de admins activos (para Monitor Capacitaciones en Álamo) ──
    @GetMapping("/admins")
    public ResponseEntity<?> listarAdmins(HttpServletRequest request) {
        if (!tokenEsperado.equals(request.getHeader("X-Alamo-Token"))) {
            return ResponseEntity.status(401).build();
        }
        var admins = jdbc.queryForList("""
            SELECT u.id_usuario,
                   u.username AS dni,
                   CONCAT(a.nombres, ' ', a.apellidos) AS nombre
            FROM tb_usuario u
            JOIN tb_admin a ON a.id_usuario = u.id_usuario
            WHERE u.rol = 'ADMIN' AND u.estado = 'ACTIVO'
            ORDER BY nombre
        """);
        return ResponseEntity.ok(admins);
    }

    // ── Resumen diario de actividad por admin (leído desde tb_evento_seguimiento) ──
    @GetMapping("/resumen")
    public ResponseEntity<?> resumenDia(
            HttpServletRequest request,
            @RequestParam(required = false) String fecha) {

        if (!tokenEsperado.equals(request.getHeader("X-Alamo-Token"))) {
            return ResponseEntity.status(401).build();
        }

        String dia = (fecha != null) ? fecha : LocalDate.now().toString();

        var resumen = jdbc.queryForList("""
            SELECT u.id_usuario AS idAdmin,
                   u.username   AS dni,
                   CONCAT(a.nombres, ' ', a.apellidos) AS nombre,
                   SUM(CASE WHEN e.tipo_evento = 'LLAMADA'                              THEN 1 ELSE 0 END) AS llamadas,
                   SUM(CASE WHEN e.tipo_evento = 'MENSAJE' AND e.canal = 'WSP'         THEN 1 ELSE 0 END) AS wsp,
                   SUM(CASE WHEN e.tipo_evento = 'MENSAJE' AND e.canal = 'SMS'         THEN 1 ELSE 0 END) AS sms,
                   SUM(CASE WHEN e.tipo_evento = 'MENSAJE' AND e.canal = 'CORREO'      THEN 1 ELSE 0 END) AS correo,
                   SUM(CASE WHEN e.tipo_evento = 'BOLETA'                              THEN 1 ELSE 0 END) AS boletas,
                   SUM(CASE WHEN e.tipo_evento = 'MATRICULA'                           THEN 1 ELSE 0 END) AS matriculas,
                   SUM(CASE WHEN e.tipo_evento = 'APORTANTE'                           THEN 1 ELSE 0 END) AS aportantes,
                   MAX(e.fecha_evento) AS ultimaActividad
            FROM tb_usuario u
            JOIN tb_admin a ON a.id_usuario = u.id_usuario
            LEFT JOIN tb_evento_seguimiento e
                   ON e.id_admin = u.id_usuario
                  AND DATE(e.fecha_evento) = ?
            WHERE u.rol = 'ADMIN' AND u.estado = 'ACTIVO'
            GROUP BY u.id_usuario, u.username, nombre
            ORDER BY nombre
        """, dia);

        return ResponseEntity.ok(resumen);
    }

    // ── Detalle de actividad de un admin en un día ──
    @GetMapping("/detalle/{dni}")
    public ResponseEntity<?> detalleDia(
            HttpServletRequest request,
            @PathVariable String dni,
            @RequestParam(required = false) String fecha) {

        if (!tokenEsperado.equals(request.getHeader("X-Alamo-Token"))) {
            return ResponseEntity.status(401).build();
        }

        String dia = (fecha != null) ? fecha : LocalDate.now().toString();

        var eventos = jdbc.queryForList("""
            SELECT e.tipo_evento  AS tipoEvento,
                   e.canal,
                   e.resultado,
                   e.detalle,
                   e.fecha_evento AS fechaEvento
            FROM tb_evento_seguimiento e
            JOIN tb_usuario u ON u.id_usuario = e.id_admin
            WHERE u.username = ?
              AND DATE(e.fecha_evento) = ?
            ORDER BY e.fecha_evento DESC
        """, dni, dia);

        return ResponseEntity.ok(eventos);
    }

    // ── Helpers ───────────────────────────────────────────────
    private String getString(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v != null ? v.toString() : null;
    }

    private Integer getInt(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof Number n ? n.intValue() : null;
    }
}
