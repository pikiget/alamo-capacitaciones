package com.cona.capacitacion.service.scorm;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cona.capacitacion.dto.scorm.ScormTrackingSnapshot;
import com.cona.capacitacion.model.InscripcionScorm;
import com.cona.capacitacion.repository.IInscripcionScormRepository;
import com.cona.capacitacion.service.MoodleClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Encapsula la lógica de sincronización básica de tracking SCORM desde Moodle.
 * Es la única capa que habla con MoodleClient para obtener progreso, aprobado
 * y fecha de finalización.
 *
 * Estrategia:
 *   - Al listar: sincroniza solo inscripciones que nunca se han sincronizado (necesitaSync).
 *   - Al ver detalle: sincroniza siempre para mostrar datos frescos.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScormTrackingService {

    private final MoodleClient moodleClient;
    private final IInscripcionScormRepository inscripcionScormRepo;

    /**
     * Determina si una inscripción necesita ser sincronizada en el listado.
     * Solo son candidatas las que nunca se han sincronizado para tracking.
     */
    public boolean necesitaSync(InscripcionScorm ins) {
        String syncStatus = ins.getUltimoEstadoSync();

        if (syncStatus == null) return true;
        if ("INSCRIPCION_CREADA".equals(syncStatus)) return true;
        if (syncStatus.startsWith("ERROR_SYNC")) return true;

        // No volver a sincronizar estados finales en listado
        boolean estadoFinal =
                ins.getEstado() == InscripcionScorm.Estado.COMPLETADA ||
                ins.getEstado() == InscripcionScorm.Estado.APROBADA ||
                ins.getEstado() == InscripcionScorm.Estado.DESAPROBADA ||
                ins.getEstado() == InscripcionScorm.Estado.ANULADA;

        if (estadoFinal) return false;

        // Para ACTIVA / EN_CURSO / VENCIDA, refrescar si pasó cierto tiempo
        LocalDateTime ref = ins.getDateUpdate() != null ? ins.getDateUpdate() : ins.getDateCreate();
        if (ref == null) return true;

        return ref.isBefore(LocalDateTime.now().minusMinutes(0)); // TEMPORAL
    }

    /**
     * Sincroniza tracking básico de una inscripción desde Moodle.
     * Actualiza progreso_porcentaje, aprobado, fecha_finalizacion, ultimo_estado_sync y estado.
     * Si no hay snapshots de Moodle disponibles, marca SIN_SNAPSHOTS_MOODLE.
     * Si Moodle falla, marca ERROR_SYNC y no pierde los datos anteriores.
     */
    @Transactional
    public void sincronizarInscripcion(InscripcionScorm ins) {
        Integer moodleUserId = ins.getMoodleUserIdSnapshot();
        Integer moodleCourseId = ins.getMoodleCourseIdSnapshot();

        if (moodleUserId == null || moodleCourseId == null) {
            ins.setUltimoEstadoSync("SIN_SNAPSHOTS_MOODLE");
            inscripcionScormRepo.save(ins);
            return;
        }

        try {
            ScormTrackingSnapshot snap = moodleClient.obtenerTrackingBasico(moodleUserId, moodleCourseId);

            ins.setProgresoPorcentaje(snap.getProgresoPorcentaje());
            ins.setAprobado(snap.getAprobado());

            // Si Moodle no devuelve fecha de finalización pero ya aprobó por progreso,
            // guardar fecha local la primera vez
            if (snap.getFechaFinalizacion() != null) {
                ins.setFechaFinalizacion(snap.getFechaFinalizacion());
            } else if (Boolean.TRUE.equals(snap.getAprobado()) && ins.getFechaFinalizacion() == null) {
                ins.setFechaFinalizacion(LocalDateTime.now());
            }

            actualizarEstado(ins, snap);

            // Preservar estado de sync útil
            ins.setUltimoEstadoSync(
                    snap.getUltimoEstadoSync() != null ? snap.getUltimoEstadoSync() : "SYNC_OK"
            );

            inscripcionScormRepo.save(ins);

        } catch (Exception e) {
            log.warn("Error sincronizando tracking SCORM inscripcion={}: {}", ins.getIdInscripcionScorm(), e.getMessage());
            ins.setUltimoEstadoSync("ERROR_SYNC: " + e.getMessage());
            inscripcionScormRepo.save(ins);
        }
    }

    /**
     * Versión que recarga la entidad desde BD antes de sincronizar y la devuelve actualizada.
     * Útil para el detalle donde siempre se quiere el estado más fresco.
     */
    @Transactional
    public InscripcionScorm sincronizarYRecargar(Integer idInscripcion) {
        InscripcionScorm ins = inscripcionScormRepo.findById(idInscripcion)
                .orElseThrow(() -> new IllegalArgumentException("Inscripción no encontrada."));
        sincronizarInscripcion(ins);
        return inscripcionScormRepo.findById(idInscripcion).orElseThrow();
    }

    // ─── privado ───

    private void actualizarEstado(InscripcionScorm ins, ScormTrackingSnapshot snap) {
        LocalDateTime now = LocalDateTime.now();

        if (Boolean.TRUE.equals(snap.getAprobado())) {
            ins.setEstado(InscripcionScorm.Estado.COMPLETADA);
            ins.setAprobado(true);
            ins.setUltimoEstadoSync("CURSO_COMPLETADO");
            return;
        }

        BigDecimal progreso = snap.getProgresoPorcentaje();
        boolean tieneProgreso = progreso != null && progreso.compareTo(BigDecimal.ZERO) > 0;

        // Solo cambiar a VENCIDA si no está ya en un estado final
        boolean estadoFinal = 
        		ins.getEstado() == InscripcionScorm.Estado.COMPLETADA
                || ins.getEstado() == InscripcionScorm.Estado.APROBADA
                || ins.getEstado() == InscripcionScorm.Estado.DESAPROBADA
                || ins.getEstado() == InscripcionScorm.Estado.ANULADA;

        if (!estadoFinal) {
            if (ins.getFechaHabilitacionFin() != null && ins.getFechaHabilitacionFin().isBefore(now)) {
                ins.setEstado(InscripcionScorm.Estado.VENCIDA);
                ins.setUltimoEstadoSync("CURSO_EN_PROGRESO");
            } else if (tieneProgreso) {
                ins.setEstado(InscripcionScorm.Estado.EN_CURSO);
                ins.setUltimoEstadoSync("CURSO_EN_PROGRESO");
            } else {
                ins.setEstado(InscripcionScorm.Estado.ACTIVA);
                ins.setUltimoEstadoSync("SYNC_OK");
            }
        } else {
            ins.setUltimoEstadoSync("SYNC_OK");
        }
    }
}
