package com.cona.capacitacion.service.grupo;

import com.cona.capacitacion.model.Grupo;
import com.cona.capacitacion.repository.AdminGrupoRepository;
import com.cona.capacitacion.repository.IMatriculaRepository;
import com.cona.capacitacion.repository.IRegistroRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Servicio centralizado para gestión del cupo de grupos.
 *
 * Regla principal: el cupo real se calcula exclusivamente con matrículas VIGENTE.
 * Los registros PRE_REGISTRADO NO consumen cupo.
 */
@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class GrupoCupoService {

    private final AdminGrupoRepository grupoRepo;
    private final IMatriculaRepository matriculaRepo;
    private final IRegistroRepository registroRepo;

    // ------------------------------------------------------------------
    // Cupo
    // ------------------------------------------------------------------

    /**
     * Verifica si un grupo puede recibir una nueva matrícula.
     * Un grupo está disponible si está ABIERTO y tiene matrículas vigentes < capacidad_maxima.
     */
    public boolean grupoTieneCupo(Integer idGrupo) {
        Grupo g = grupoRepo.findById(idGrupo)
                .orElseThrow(() -> new IllegalArgumentException("Grupo no encontrado: " + idGrupo));
        if (g.getEstado() == Grupo.GrupoEstado.CERRADO) return false;
        long vigentes = matriculaRepo.countVigentesByGrupo(idGrupo);
        return vigentes < g.getCapacidadMaxima();
    }

    /**
     * Retorna la cantidad de matrículas VIGENTE del grupo.
     */
    public long contarMatriculasVigentes(Integer idGrupo) {
        return matriculaRepo.countVigentesByGrupo(idGrupo);
    }

    /**
     * Si el grupo alcanzó su capacidad máxima de matrículas vigentes,
     * lo cierra automáticamente (ABIERTO → CERRADO) y luego reubica sus
     * pendientes (PRE_REGISTRADO sin matrícula) hacia grupos con cupo disponible.
     */
    public void cerrarGrupoSiLleno(Integer idGrupo) {
        Grupo g = grupoRepo.findById(idGrupo).orElse(null);
        if (g == null || g.getEstado() == Grupo.GrupoEstado.CERRADO) return;

        long vigentes = matriculaRepo.countVigentesByGrupo(idGrupo);
        if (vigentes >= g.getCapacidadMaxima()) {
            g.setEstado(Grupo.GrupoEstado.CERRADO);
            g.setDateUpdate(LocalDateTime.now());
            grupoRepo.save(g);
            log.info("Grupo {} cerrado automáticamente: {}/{} matrículas.",
                    g.getCodigoGrupo(), vigentes, g.getCapacidadMaxima());

            // Reubicar pendientes que quedaron en un grupo sin cupo
            long reubicados = reubicarPendientesDesdeGrupoSinCupo(idGrupo);
            if (reubicados > 0) {
                log.info("Reubicados {} pendientes del grupo {} cerrado.", reubicados, g.getCodigoGrupo());
            }
        }
    }

    // ------------------------------------------------------------------
    // Reubicación de pendientes tras cierre de grupo
    // ------------------------------------------------------------------

    /**
     * Mueve los registros PRE_REGISTRADO sin matrícula de un grupo sin cupo
     * (CERRADO o lleno) hacia grupos ABIERTO con cupo disponible.
     * Si no hay destinos, crea un grupo automático antes de mover.
     *
     * @return Número total de registros reubicados.
     */
    public long reubicarPendientesDesdeGrupoSinCupo(Integer idGrupoOrigen) {
        Grupo grupoOrigen = grupoRepo.findById(idGrupoOrigen).orElse(null);
        if (grupoOrigen == null) return 0;

        int idCursoCampania = grupoOrigen.getIdCursoCampania();

        // Obtener destinos con cupo
        List<Object[]> candidatos = grupoRepo.openGroupsWithCupoParaMatricula(idCursoCampania);
        if (candidatos.isEmpty()) {
            log.warn("Sin grupos destino para reubicar pendientes del grupo {}. Creando grupo automático.",
                    grupoOrigen.getCodigoGrupo());
            crearGrupoAutomatico(idCursoCampania);
            candidatos = grupoRepo.openGroupsWithCupoParaMatricula(idCursoCampania);
            if (candidatos.isEmpty()) {
                log.error("No se pudo crear grupo automático. Pendientes del grupo {} no fueron reubicados.",
                        idGrupoOrigen);
                return 0;
            }
        }

        int nDests = candidatos.size();
        long totalMovidos = 0;
        int destIdx = 0;
        int maxIteraciones = nDests * 40; // guard anti-loop infinito
        int iteraciones = 0;

        while (iteraciones++ < maxIteraciones) {
            List<Integer> batch = registroRepo.findPendientesSinMatriculaByGrupo(
                    idGrupoOrigen, PageRequest.of(0, 300));
            if (batch.isEmpty()) break;

            Integer idDest = ((Number) candidatos.get(destIdx % nDests)[0]).intValue();
            int moved = registroRepo.moveRegistrosGrupo(idGrupoOrigen, idDest, batch);
            if (moved == 0) break; // guard: DB rechazó el move

            totalMovidos += moved;
            destIdx++;
        }

        return totalMovidos;
    }

    // ------------------------------------------------------------------
    // Resolución de grupo para nueva matrícula
    // ------------------------------------------------------------------

    /**
     * Determina qué grupo debe recibir una nueva matrícula.
     *
     * Prioridad:
     * 1. El grupo actual del registro (si tiene cupo).
     * 2. Otro grupo ABIERTO del mismo curso-campaña con cupo (menor carga).
     * 3. Grupo nuevo creado automáticamente.
     *
     * @param idCursoCampania Curso-campaña al que pertenece el registro.
     * @param idGrupoActual   Grupo actual del registro (puede ser null).
     * @return El grupo seleccionado. Nunca null.
     */
    public Grupo obtenerGrupoDisponibleParaMatricula(Integer idCursoCampania, Integer idGrupoActual) {
        // 1. Intentar con el grupo actual
        if (idGrupoActual != null && grupoTieneCupo(idGrupoActual)) {
            return grupoRepo.findById(idGrupoActual)
                    .orElseThrow(() -> new IllegalArgumentException("Grupo no encontrado: " + idGrupoActual));
        }

        // 2. Buscar otro grupo abierto con cupo (ordenado por menor carga)
        List<Object[]> candidatos = grupoRepo.openGroupsWithCupoParaMatricula(idCursoCampania);
        if (!candidatos.isEmpty()) {
            Integer idGrupo = ((Number) candidatos.get(0)[0]).intValue();
            return grupoRepo.findById(idGrupo)
                    .orElseThrow(() -> new IllegalStateException("Grupo cupo no encontrado en BD: " + idGrupo));
        }

        // 3. Crear grupo automático
        log.warn("No hay grupos con cupo en idCursoCampania={}. Creando grupo automático.", idCursoCampania);
        return crearGrupoAutomatico(idCursoCampania);
    }

    // ------------------------------------------------------------------
    // Creación automática de grupos
    // ------------------------------------------------------------------

    /**
     * Crea un nuevo grupo automático con código correlativo GRUPO-001, GRUPO-002, etc.
     * El grupo nace ABIERTO, con capacidad_maxima=45 y sin responsables.
     */
    public Grupo crearGrupoAutomatico(Integer idCursoCampania) {
        String ultimoCodigo = grupoRepo.findMaxCodigoAutoByPattern(idCursoCampania, "GRUPO-%");
        int nextNum = parseSiguienteCorrelativo(ultimoCodigo);
        String nuevoCodigo = String.format("GRUPO-%03d", nextNum);

        Grupo g = new Grupo();
        g.setIdCursoCampania(idCursoCampania);
        g.setCodigoGrupo(nuevoCodigo);
        g.setNombreGrupo(String.format("Grupo generado automáticamente %03d", nextNum));
        g.setEstado(Grupo.GrupoEstado.ABIERTO);
        g.setCapacidadMaxima(45);

        Grupo guardado = grupoRepo.save(g);
        log.info("Grupo automático creado: {} (id={}) para idCursoCampania={}",
                guardado.getCodigoGrupo(), guardado.getIdGrupo(), idCursoCampania);
        return guardado;
    }

    // ------------------------------------------------------------------
    // Helpers privados
    // ------------------------------------------------------------------

    /**
     * Dado el último código encontrado con patrón GRUPO-NNN, retorna el siguiente número.
     * Si no hay código previo, retorna 1.
     */
    private int parseSiguienteCorrelativo(String ultimoCodigo) {
        if (ultimoCodigo == null || ultimoCodigo.isBlank()) return 1;
        try {
            // El código tiene la forma "GRUPO-003" → tomamos lo que sigue al último "-"
            String[] parts = ultimoCodigo.split("-");
            int ultimo = Integer.parseInt(parts[parts.length - 1]);
            return ultimo + 1;
        } catch (NumberFormatException e) {
            log.warn("No se pudo parsear correlativo del código '{}'. Usando 1.", ultimoCodigo);
            return 1;
        }
    }
}
