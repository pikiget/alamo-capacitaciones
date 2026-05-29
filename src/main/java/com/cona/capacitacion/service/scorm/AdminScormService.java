package com.cona.capacitacion.service.scorm;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cona.capacitacion.dto.scorm.CursoScormFiltroDto;
import com.cona.capacitacion.dto.scorm.InscripcionScormAdminDto;
import com.cona.capacitacion.dto.scorm.SolicitudScormAdminDto;
import com.cona.capacitacion.model.CertificadoScorm;
import com.cona.capacitacion.model.CursoScorm;
import com.cona.capacitacion.model.InscripcionScorm;
import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.model.SolicitudScorm;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.ICertificadoScormRepository;
import com.cona.capacitacion.repository.ICursoScormRepository;
import com.cona.capacitacion.repository.IInscripcionScormRepository;
import com.cona.capacitacion.repository.ISolicitudScormRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.MoodleClient;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AdminScormService {

    private final ISolicitudScormRepository solicitudScormRepo;
    private final IInscripcionScormRepository inscripcionScormRepo;
    private final ICursoScormRepository cursoScormRepo;
    private final IUsuarioRepository usuarioRepo;
    private final ScormDocumentacionService documentacionService;
    private final ScormTrackingService trackingService;
    private final MoodleClient moodleClient;
    private final ICertificadoScormRepository certificadoScormRepo;
    
    // ──────────────────────────────── CURSOS ────────────────────────────────

    @Transactional(readOnly = true)
    public List<CursoScormFiltroDto> listarCursosParaFiltros() {
        return cursoScormRepo.findAll().stream()
                .map(c -> CursoScormFiltroDto.builder()
                        .idCursoScorm(c.getIdCursoScorm())
                        .nombre(c.getNombre())
                        .build())
                .toList();
    }

    // ──────────────────────────────── SOLICITUDES ────────────────────────────────

    @Transactional(readOnly = true)
    public List<SolicitudScormAdminDto> listarTodasLasSolicitudes() {
        return solicitudScormRepo.findAllByOrderByFechaSolicitudDesc()
                .stream()
                .map(this::toSolicitudAdminDto)
                .toList();
    }

    @Transactional
    public void observarSolicitud(Integer idSolicitud, String observacionAdmin, Integer idAdmin) {
        if (observacionAdmin == null || observacionAdmin.isBlank()) {
            throw new IllegalArgumentException("La observación es obligatoria.");
        }
        SolicitudScorm s = solicitudScormRepo.findById(idSolicitud)
                .orElseThrow(() -> new IllegalArgumentException("Solicitud no encontrada."));

        s.setEstado(SolicitudScorm.Estado.OBSERVADA);
        s.setObservacionAdmin(observacionAdmin.trim());
        s.setFechaRevision(LocalDateTime.now());
        s.setFechaResolucion(LocalDateTime.now());
        s.setIdAdminRevisor(idAdmin);
        // estadoDocumentalVisual NO se persiste — se calcula dinámicamente al consultar
    }

    @Transactional
    public void rechazarSolicitud(Integer idSolicitud, String observacionAdmin, Integer idAdmin) {
        if (observacionAdmin == null || observacionAdmin.isBlank()) {
            throw new IllegalArgumentException("La observación es obligatoria.");
        }
        SolicitudScorm s = solicitudScormRepo.findById(idSolicitud)
                .orElseThrow(() -> new IllegalArgumentException("Solicitud no encontrada."));

        s.setEstado(SolicitudScorm.Estado.RECHAZADA);
        s.setObservacionAdmin(observacionAdmin.trim());
        s.setFechaRevision(LocalDateTime.now());
        s.setFechaResolucion(LocalDateTime.now());
        s.setIdAdminRevisor(idAdmin);
        // estadoDocumentalVisual NO se persiste
    }

    @Transactional
    public void aprobarSolicitud(Integer idSolicitud, Integer idAdmin) {
        SolicitudScorm s = solicitudScormRepo.findById(idSolicitud)
                .orElseThrow(() -> new IllegalArgumentException("Solicitud no encontrada."));

        if (s.getEstado() == SolicitudScorm.Estado.APROBADA) {
            throw new IllegalStateException("La solicitud ya fue aprobada.");
        }

        if (inscripcionScormRepo.existsByIdUsuarioAndIdCursoScorm(s.getIdUsuario(), s.getIdCursoScorm())) {
            throw new IllegalStateException("El usuario ya tiene una inscripción SCORM para este curso.");
        }

        Usuario usuario = usuarioRepo.findById(s.getIdUsuario())
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        CursoScorm curso = cursoScormRepo.findById(s.getIdCursoScorm())
                .orElseThrow(() -> new IllegalArgumentException("Curso SCORM no encontrado."));

        if (curso.getMoodleCourseId() == null) {
            s.setEstado(SolicitudScorm.Estado.ERROR_TECNICO);
            s.setFechaRevision(LocalDateTime.now());
            s.setFechaResolucion(LocalDateTime.now());
            s.setIdAdminRevisor(idAdmin);
            s.setResultadoTecnico("ERROR");
            s.setDetalleErrorTecnico("El curso SCORM no tiene moodle_course_id configurado.");
            throw new IllegalStateException("El curso SCORM no tiene moodle_course_id configurado.");
        }

        try {
            Integer moodleUserId = moodleClient.ensureMoodleUser(usuario);
            moodleClient.enrolUserToCourse(moodleUserId, curso.getMoodleCourseId());

            InscripcionScorm ins = new InscripcionScorm();
            ins.setIdUsuario(usuario.getIdUsuario());
            ins.setIdCursoScorm(curso.getIdCursoScorm());
            ins.setIdSolicitudScorm(s.getIdSolicitudScorm());
            ins.setMoodleUserIdSnapshot(moodleUserId);
            ins.setMoodleCourseIdSnapshot(curso.getMoodleCourseId());
            ins.setEstado(InscripcionScorm.Estado.ACTIVA);
            ins.setFechaHabilitacionInicio(LocalDateTime.now());
            ins.setFechaHabilitacionFin(LocalDateTime.now().plusMonths(1));
            ins.setUltimoEstadoSync("INSCRIPCION_CREADA");

            inscripcionScormRepo.save(ins);

            s.setEstado(SolicitudScorm.Estado.APROBADA);
            s.setFechaRevision(LocalDateTime.now());
            s.setFechaResolucion(LocalDateTime.now());
            s.setIdAdminRevisor(idAdmin);
            s.setResultadoTecnico("OK");
            s.setDetalleErrorTecnico(null);

        } catch (Exception ex) {
            s.setEstado(SolicitudScorm.Estado.ERROR_TECNICO);
            s.setFechaRevision(LocalDateTime.now());
            s.setFechaResolucion(LocalDateTime.now());
            s.setIdAdminRevisor(idAdmin);
            s.setResultadoTecnico("ERROR");
            s.setDetalleErrorTecnico(ex.getMessage());
            throw ex;
        }
    }

    // ──────────────────────────────── INSCRIPCIONES ────────────────────────────────

    /**
     * Lista todas las inscripciones.
     * Antes de mapear, sincroniza con Moodle las que nunca se han sincronizado
     * para tracking (ultimoEstadoSync == INSCRIPCION_CREADA o nunca seteado).
     * Las que ya tienen datos de tracking usan el valor persistido sin nueva llamada.
     */
    @Transactional
    public List<InscripcionScormAdminDto> listarTodasLasInscripciones() {
        List<InscripcionScorm> inscripciones = inscripcionScormRepo.findAllByOrderByDateCreateDesc();

        List<Integer> idsASincronizar = inscripciones.stream()
                .filter(trackingService::necesitaSync)
                .map(InscripcionScorm::getIdInscripcionScorm)
                .toList();
        
        for (Integer id : idsASincronizar) {
            trackingService.sincronizarYRecargar(id);
        }

        // Reconsultar para mapear datos ya actualizados
        List<InscripcionScorm> refrescadas = inscripcionScormRepo.findAllByOrderByDateCreateDesc();
        
        return refrescadas.stream()
                .map(this::toInscripcionAdminDto)
                .toList();
    }

    /**
     * Devuelve el detalle de una inscripción, siempre sincronizando primero con Moodle
     * para mostrar el estado más reciente.
     */
    @Transactional
    public InscripcionScormAdminDto obtenerDetalleInscripcion(Integer idInscripcion) {
        InscripcionScorm ins = trackingService.sincronizarYRecargar(idInscripcion);
        return toInscripcionAdminDto(ins);
    }

    /**
     * Fuerza una sincronización de tracking para una inscripción específica.
     * Puede ser invocado explícitamente por el admin desde el módulo.
     */
    @Transactional
    public InscripcionScormAdminDto sincronizarInscripcion(Integer idInscripcion) {
        InscripcionScorm ins = trackingService.sincronizarYRecargar(idInscripcion);
        return toInscripcionAdminDto(ins);
    }
    
    
    
    @Transactional
    public int sincronizarTodasLasInscripciones() {
        List<InscripcionScorm> inscripciones = inscripcionScormRepo.findAllByOrderByDateCreateDesc();

        int total = 0;

        for (InscripcionScorm ins : inscripciones) {
            trackingService.sincronizarYRecargar(ins.getIdInscripcionScorm());
            total++;
        }

        return total;
    }
    

    // ──────────────────────────────── MAPEO ────────────────────────────────

    private SolicitudScormAdminDto toSolicitudAdminDto(SolicitudScorm s) {
        Usuario u = usuarioRepo.findById(s.getIdUsuario()).orElse(null);
        CursoScorm c = cursoScormRepo.findById(s.getIdCursoScorm()).orElse(null);

        String nombres = null;
        String dni = null;
        String telefono = null;
        if (u != null) {
            Persona p = u.getPersona();
            if (p != null) {
                nombres = (trim(p.getNombres()) + " " + trim(p.getApellidos())).trim();
                dni = p.getDni();
                telefono = p.getTelefono();
            }
        }
        
        return SolicitudScormAdminDto.builder()
                .idSolicitudScorm(s.getIdSolicitudScorm())
                .idUsuario(s.getIdUsuario())
                .username(u != null ? u.getUsername() : null)
                .dni(dni)
                .nombresCompletos(nombres)
                .telefono(telefono)
                .correo(u != null ? u.getCorreo() : null)
                .idCursoScorm(s.getIdCursoScorm())
                .nombreCurso(c != null ? c.getNombre() : null)
                .estado(s.getEstado().name())
                .estadoDocumentalVisual(documentacionService.calcularEstadoDocumentalVisual(s.getIdUsuario()))
                .observacionUsuario(s.getObservacionUsuario())
                .observacionAdmin(s.getObservacionAdmin())
                .resultadoTecnico(s.getResultadoTecnico())
                .detalleErrorTecnico(s.getDetalleErrorTecnico())
                .fechaSolicitud(s.getFechaSolicitud())
                .fechaRevision(s.getFechaRevision())
                .fechaResolucion(s.getFechaResolucion())
                .build();
    }

    private InscripcionScormAdminDto toInscripcionAdminDto(InscripcionScorm ins) {
        Usuario u = usuarioRepo.findById(ins.getIdUsuario()).orElse(null);
        CursoScorm c = cursoScormRepo.findById(ins.getIdCursoScorm()).orElse(null);

        String nombres = null;
        String dni = null;
        String telefono = null;
        if (u != null) {
            Persona p = u.getPersona();
            if (p != null) {
                nombres = (trim(p.getNombres()) + " " + trim(p.getApellidos())).trim();
                dni = p.getDni();
                telefono = p.getTelefono();
            }
        }
        
        Optional<CertificadoScorm> certOpt = certificadoScormRepo.findByIdInscripcionScormAndEstado(
                ins.getIdInscripcionScorm(),
                CertificadoScorm.Estado.EMITIDO
        );

        return InscripcionScormAdminDto.builder()
                .idInscripcionScorm(ins.getIdInscripcionScorm())
                .fechaCreacion(ins.getDateCreate())
                .dni(dni)
                .nombresCompletos(nombres)
                .telefono(telefono)
                .correo(u != null ? u.getCorreo() : null)
                .nombreCurso(c != null ? c.getNombre() : null)
                .estado(ins.getEstado().name())
                .fechaHabilitacionInicio(ins.getFechaHabilitacionInicio())
                .fechaHabilitacionFin(ins.getFechaHabilitacionFin())
                .progresoPorcentaje(ins.getProgresoPorcentaje())
                .aprobado(ins.getAprobado())
                .fechaFinalizacion(ins.getFechaFinalizacion())
                .idUsuario(ins.getIdUsuario())
                .username(u != null ? u.getUsername() : null)
                .idCursoScorm(ins.getIdCursoScorm())
                .idSolicitudScorm(ins.getIdSolicitudScorm())
                .ultimoEstadoSync(ins.getUltimoEstadoSync())
                .fechaUltimoAcceso(ins.getFechaUltimoAcceso())
                .certificadoGenerado(certOpt.isPresent())
                .idCertificadoScorm(certOpt.map(CertificadoScorm::getIdCertificadoScorm).orElse(null))
                .codigoCertificado(certOpt.map(CertificadoScorm::getCodigoCertificado).orElse(null))
                .build();
    }

    private static String trim(String s) {
        return s != null ? s.trim() : "";
    }
}
