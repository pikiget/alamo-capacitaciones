package com.cona.capacitacion.service.scorm;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cona.capacitacion.dto.scorm.CursoScormPortalDto;
import com.cona.capacitacion.model.CursoScorm;
import com.cona.capacitacion.model.InscripcionScorm;
import com.cona.capacitacion.model.SolicitudScorm;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.ICursoScormRepository;
import com.cona.capacitacion.repository.IInscripcionScormRepository;
import com.cona.capacitacion.repository.ISolicitudScormRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.MoodleClient;

import lombok.RequiredArgsConstructor;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ScormPortalService {

    private final ICursoScormRepository cursoScormRepo;
    private final ISolicitudScormRepository solicitudScormRepo;
    private final IInscripcionScormRepository inscripcionScormRepo;
    private final IUsuarioRepository usuarioRepo;
    private final MoodleClient moodleClient;
    
    @Value("${moodle.base-url:http://localhost/moodle}")
    private String moodleBaseUrl;

    
    public List<CursoScormPortalDto> listarCursosParaPortal(Integer idUsuario) {
        List<CursoScorm> cursos = cursoScormRepo.findByActivoTrueOrderByIdCursoScorm();
        List<CursoScormPortalDto> out = new ArrayList<>();

        List<InscripcionScorm.Estado> estadosInscripcionActiva = List.of(
                InscripcionScorm.Estado.ACTIVA,
                InscripcionScorm.Estado.EN_CURSO
        );

        Optional<InscripcionScorm> inscripcionActivaGlobalOpt =
                inscripcionScormRepo.findTopByIdUsuarioAndEstadoInOrderByDateCreateDesc(
                        idUsuario, estadosInscripcionActiva
                );

        List<SolicitudScorm> solicitudesUsuario = solicitudScormRepo.findByIdUsuarioOrderByFechaSolicitudDesc(idUsuario);

        SolicitudScorm solicitudActivaGlobal = solicitudesUsuario.stream()
                .filter(this::solicitudSigueBloqueando)
                .findFirst()
                .orElse(null);

        Integer cursoBloqueantePorSolicitud = solicitudActivaGlobal != null
                ? solicitudActivaGlobal.getIdCursoScorm()
                : null;

        Integer cursoBloqueantePorInscripcion = inscripcionActivaGlobalOpt
                .map(InscripcionScorm::getIdCursoScorm)
                .orElse(null);

        boolean tieneSolicitudActivaGlobal = solicitudActivaGlobal != null;
        boolean tieneInscripcionActivaGlobal = inscripcionActivaGlobalOpt.isPresent();

        for (CursoScorm curso : cursos) {
            Optional<InscripcionScorm> insOpt =
                    inscripcionScormRepo.findByIdUsuarioAndIdCursoScorm(idUsuario, curso.getIdCursoScorm());

            Optional<SolicitudScorm> solOpt =
                    solicitudScormRepo.findTopByIdUsuarioAndIdCursoScormOrderByFechaSolicitudDesc(
                            idUsuario, curso.getIdCursoScorm());

            String estadoUsuario = "DISPONIBLE";
            String badgeTexto = "Disponible";
            String observacion = null;
            String urlCurso = null;

            boolean bloqueado = false;
            String bloqueoTexto = null;
            boolean puedeSolicitar = true;
            boolean puedeIngresar = false;
            boolean finalizado = false;

            if (curso.getMoodleCourseId() != null) {
                urlCurso = moodleBaseUrl + "/course/view.php?id=" + curso.getMoodleCourseId();
            }

            if (insOpt.isPresent()) {
                InscripcionScorm ins = insOpt.get();

                switch (ins.getEstado()) {
                    case ACTIVA, EN_CURSO -> {
                        estadoUsuario = "INSCRITO_ACTIVO";
                        badgeTexto = "Curso en progreso";
                        puedeIngresar = true;
                        puedeSolicitar = false;
                    }
                    case COMPLETADA, APROBADA, DESAPROBADA, VENCIDA, ANULADA -> {
                        estadoUsuario = "CURSO_FINALIZADO";
                        finalizado = true;
                        puedeIngresar = true;
                        puedeSolicitar = true;

                        if (ins.getEstado() == InscripcionScorm.Estado.APROBADA) {
                            badgeTexto = "Curso finalizado - aprobado";
                        } else if (ins.getEstado() == InscripcionScorm.Estado.DESAPROBADA) {
                            badgeTexto = "Curso finalizado - desaprobado";
                        } else if (ins.getEstado() == InscripcionScorm.Estado.COMPLETADA) {
                            badgeTexto = "Curso finalizado";
                        } else if (ins.getEstado() == InscripcionScorm.Estado.VENCIDA) {
                            badgeTexto = "Curso vencido";
                        } else {
                            badgeTexto = "Curso cerrado";
                        }
                    }
                }
            } else if (solOpt.isPresent()) {
                SolicitudScorm sol = solOpt.get();

                switch (sol.getEstado()) {
                    case PENDIENTE -> {
                        estadoUsuario = "SOLICITUD_PENDIENTE";
                        badgeTexto = "Solicitud enviada";
                        observacion = sol.getObservacionAdmin();
                        puedeSolicitar = false;
                    }
                    case OBSERVADA -> {
                        estadoUsuario = "SOLICITUD_OBSERVADA";
                        badgeTexto = "Solicitud observada";
                        observacion = sol.getObservacionAdmin();
                        puedeSolicitar = false;
                    }
                    case APROBADA -> {
                        boolean sigueBloqueando = solicitudSigueBloqueando(sol);

                        if (sigueBloqueando) {
                            estadoUsuario = "SOLICITUD_APROBADA";
                            badgeTexto = "Aprobada en proceso";
                            observacion = sol.getObservacionAdmin();
                            puedeSolicitar = false;
                        } else {
                            estadoUsuario = "DISPONIBLE";
                            badgeTexto = "Disponible";
                            puedeSolicitar = true;
                        }
                    }
                    case RECHAZADA -> {
                        estadoUsuario = "SOLICITUD_RECHAZADA";
                        badgeTexto = "Solicitud rechazada";
                        observacion = sol.getObservacionAdmin();
                        puedeSolicitar = true;
                    }
                    case ERROR_TECNICO -> {
                        estadoUsuario = "SOLICITUD_ERROR";
                        badgeTexto = "Error técnico";
                        observacion = sol.getDetalleErrorTecnico();
                        puedeSolicitar = true;
                    }
                }
            }

            // BLOQUEO GLOBAL POR INSCRIPCIÓN ACTIVA EN OTRO CURSO
            if (!"INSCRITO_ACTIVO".equals(estadoUsuario)
                    && !finalizado
                    && tieneInscripcionActivaGlobal
                    && !Objects.equals(curso.getIdCursoScorm(), cursoBloqueantePorInscripcion)) {

                bloqueado = true;
                bloqueoTexto = "Debes finalizar tu curso actual para poder solicitar otro.";
                puedeSolicitar = false;
            }

            // BLOQUEO GLOBAL POR SOLICITUD ACTIVA EN OTRO CURSO
            if (!bloqueado
                    && !"SOLICITUD_PENDIENTE".equals(estadoUsuario)
                    && !"SOLICITUD_OBSERVADA".equals(estadoUsuario)
                    && !"SOLICITUD_APROBADA".equals(estadoUsuario)
                    && !finalizado
                    && tieneSolicitudActivaGlobal
                    && !Objects.equals(curso.getIdCursoScorm(), cursoBloqueantePorSolicitud)) {

                bloqueado = true;
                bloqueoTexto = "Ya tienes una solicitud en proceso. Debes esperar su resolución para solicitar otro curso.";
                puedeSolicitar = false;
            }

            out.add(CursoScormPortalDto.builder()
                    .idCursoScorm(curso.getIdCursoScorm())
                    .nombre(curso.getNombre())
                    .descripcion(curso.getDescripcion())
                    .imagen(curso.getImagen())
                    .moodleCourseId(curso.getMoodleCourseId())
                    .activo(curso.getActivo())
                    .estadoUsuario(estadoUsuario)
                    .badgeTexto(badgeTexto)
                    .observacion(observacion)
                    .urlCurso(urlCurso)
                    .bloqueado(bloqueado)
                    .bloqueoTexto(bloqueoTexto)
                    .puedeSolicitar(puedeSolicitar)
                    .puedeIngresar(puedeIngresar)
                    .finalizado(finalizado)
                    .build());
        }

        return out;
    }

    @Transactional
    public void solicitarAcceso(Integer idUsuario, Integer idCursoScorm, String observacionUsuario) {
        CursoScorm curso = cursoScormRepo.findById(idCursoScorm)
                .orElseThrow(() -> new IllegalArgumentException("Curso SCORM no encontrado."));

        if (!Boolean.TRUE.equals(curso.getActivo())) {
            throw new IllegalStateException("El curso no se encuentra disponible.");
        }

        // 1. Bloqueo global por inscripción activa en cualquier curso
        boolean tieneInscripcionActivaGlobal = inscripcionScormRepo.existsByIdUsuarioAndEstadoIn(
                idUsuario,
                List.of(
                        InscripcionScorm.Estado.ACTIVA,
                        InscripcionScorm.Estado.EN_CURSO
                )
        );

        if (tieneInscripcionActivaGlobal) {
            throw new IllegalStateException("Ya cuentas con un curso activo. Debes finalizarlo antes de solicitar otro.");
        }

        // 2. Bloqueo global por solicitud activa en cualquier curso
        List<SolicitudScorm> solicitudesUsuario =
                solicitudScormRepo.findByIdUsuarioOrderByFechaSolicitudDesc(idUsuario);

        boolean tieneSolicitudActivaGlobal = solicitudesUsuario.stream()
                .anyMatch(this::solicitudSigueBloqueando);

        if (tieneSolicitudActivaGlobal) {
            throw new IllegalStateException("Ya tienes una solicitud en proceso. Debes esperar su resolución.");
        }

        // 3. Evita duplicar una inscripción ya registrada para ese curso
        boolean yaTieneInscripcionCurso = inscripcionScormRepo.existsByIdUsuarioAndIdCursoScorm(
                idUsuario,
                idCursoScorm
        );

        if (yaTieneInscripcionCurso) {
            throw new IllegalStateException("Ya cuentas con una inscripción registrada para este curso.");
        }

        // 4. Crea nueva solicitud (si antes fue rechazada o con error técnico, sí se permite)
        SolicitudScorm solicitud = new SolicitudScorm();
        solicitud.setIdUsuario(idUsuario);
        solicitud.setIdCursoScorm(idCursoScorm);
        solicitud.setEstado(SolicitudScorm.Estado.PENDIENTE);
        solicitud.setObservacionUsuario(
                observacionUsuario != null && !observacionUsuario.isBlank()
                        ? observacionUsuario.trim()
                        : null
        );

        solicitudScormRepo.save(solicitud);
    }

    public List<SolicitudScorm> listarMisSolicitudes(Integer idUsuario) {
        return solicitudScormRepo.findByIdUsuarioOrderByFechaSolicitudDesc(idUsuario);
    }
    
    public String generarLaunchUrl(Integer idUsuario, Integer idCursoScorm) {
        CursoScorm curso = cursoScormRepo.findById(idCursoScorm)
                .orElseThrow(() -> new IllegalArgumentException("Curso SCORM no encontrado."));

        if (!Boolean.TRUE.equals(curso.getActivo())) {
            throw new IllegalStateException("El curso no está activo.");
        }

        if (curso.getMoodleCourseId() == null) {
            throw new IllegalStateException("El curso no tiene moodleCourseId configurado.");
        }

        inscripcionScormRepo.findByIdUsuarioAndIdCursoScorm(idUsuario, idCursoScorm)
                .orElseThrow(() -> new IllegalStateException("No cuentas con inscripción activa para este curso."));

        Usuario usuario = usuarioRepo.findById(idUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        moodleClient.ensureMoodleUser(usuario);

        // Variante Direct SSO
        String wantsUrl = "/course/view.php?id=" + curso.getMoodleCourseId();

        return moodleBaseUrl
                + "/admin/tool/directsso/login.php"
                + "?auth=oauth2"
                + "&want=" + URLEncoder.encode(wantsUrl, StandardCharsets.UTF_8);
    }
    
    private boolean solicitudSigueBloqueando(SolicitudScorm solicitud) {
        if (solicitud == null) return false;

        return switch (solicitud.getEstado()) {
            case PENDIENTE, OBSERVADA -> true;

            case APROBADA -> !inscripcionScormRepo
                    .existsByIdUsuarioAndIdCursoScorm(
                            solicitud.getIdUsuario(),
                            solicitud.getIdCursoScorm()
                    );

            case RECHAZADA, ERROR_TECNICO -> false;
        };
    }
    
}