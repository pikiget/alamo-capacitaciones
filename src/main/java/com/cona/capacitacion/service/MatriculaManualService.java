package com.cona.capacitacion.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.cona.capacitacion.dto.campania.CampaniaOptionDto;
import com.cona.capacitacion.dto.campania.CursoCampaniaOptionDto;
import com.cona.capacitacion.dto.matricula.MatriculaManualCreateResponse;
import com.cona.capacitacion.dto.matricula.MatriculaManualPreviewResponse;
import com.cona.capacitacion.dto.matricula.MatriculaManualRequest;
import com.cona.capacitacion.model.Campania;
import com.cona.capacitacion.model.CursoCampania;
import com.cona.capacitacion.model.EventoSeguimiento;
import com.cona.capacitacion.model.Grupo;
import com.cona.capacitacion.model.Matricula;
import com.cona.capacitacion.model.Registro;
import com.cona.capacitacion.model.Seguimiento;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.ICampaniaRepository;
import com.cona.capacitacion.repository.ICursoCampaniaRepository;
import com.cona.capacitacion.repository.IEventoSeguimientoRepository;
import com.cona.capacitacion.repository.IMatriculaRepository;
import com.cona.capacitacion.repository.IRegistroRepository;
import com.cona.capacitacion.repository.ISeguimientoRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.grupo.GrupoCupoService;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MatriculaManualService {

    private final ICampaniaRepository campaniaRepository;
    private final ICursoCampaniaRepository cursoCampaniaRepository;
    private final IUsuarioRepository usuarioRepository;
    private final IRegistroRepository registroRepository;
    private final ISeguimientoRepository seguimientoRepository;
    private final IEventoSeguimientoRepository eventoSeguimientoRepository;
    private final IMatriculaRepository matriculaRepository;
    private final GrupoCupoService grupoCupoService;
    private final WebSessionUtil webSessionUtil;
    private final JdbcTemplate jdbc;

    @Transactional(readOnly = true)
    public List<CampaniaOptionDto> listarCampanias() {
        return campaniaRepository.findAll()
                .stream()
                .map(c -> new CampaniaOptionDto(
                        c.getIdCampania(),
                        construirNombreCampania(c)
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CursoCampaniaOptionDto> listarCursosPorCampania(Integer idCampania) {
        return cursoCampaniaRepository.findAllByCampania(idCampania)
                .stream()
                .map(cc -> new CursoCampaniaOptionDto(
                        cc.getIdCursoCampania(),
                        cc.getCurso().getIdCurso(),
                        cc.getCurso().getNombreCurso()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public MatriculaManualPreviewResponse preview(MatriculaManualRequest req) {
        String dni = normalizarDni(req.getDni());

        Usuario usuario = usuarioRepository.findByUsernameWithPersona(dni)
                .orElseThrow(() -> new IllegalArgumentException("No existe un usuario asociado al DNI ingresado."));

        if (usuario.getPersona() == null) {
            throw new IllegalArgumentException("El usuario encontrado no tiene una persona vinculada.");
        }

        if (!dni.equals(usuario.getPersona().getDni())) {
            throw new IllegalArgumentException("El DNI del usuario no coincide con la persona vinculada.");
        }

        CursoCampania cursoCampania = cursoCampaniaRepository
                .findByIdCursoCampaniaAndCampania_IdCampania(req.getIdCursoCampania(), req.getIdCampania())
                .orElseThrow(() -> new IllegalArgumentException("La combinación campaña/curso seleccionada no es válida."));

        Optional<Registro> optRegistroPrevio = registroRepository
                .findByUsuario_IdUsuarioAndCampania_IdCampania(usuario.getIdUsuario(), req.getIdCampania());

        boolean existeRegistroPrevio = optRegistroPrevio.isPresent();
        boolean existeSeguimientoPrevio = false;
        boolean existeMatriculaPrevia = false;
        Integer idRegistroPrevio = null;
        Integer idMatriculaPrevia = null;

        if (optRegistroPrevio.isPresent()) {
            idRegistroPrevio = optRegistroPrevio.get().getIdRegistro();
            existeSeguimientoPrevio = seguimientoRepository.existsByRegistro_IdRegistro(idRegistroPrevio);

            Optional<Matricula> optMatricula = matriculaRepository.findByRegistro_IdRegistro(idRegistroPrevio);
            if (optMatricula.isPresent()) {
                existeMatriculaPrevia = true;
                idMatriculaPrevia = optMatricula.get().getIdMatricula();
            }
        }

        String accion;
        String message;

        if (existeMatriculaPrevia) {
            accion = "BLOQUEADO";
            message = "El usuario ya cuenta con una matrícula existente en la campaña seleccionada.";
        } else if (existeRegistroPrevio) {
            accion = "REEMPLAZAR";
            message = "Existe un registro previo en la campaña. Se reemplazará por un nuevo registro con matrícula válida.";
        } else {
            accion = "CREAR";
            message = "No existe registro previo. Se procederá con la creación completa de registro, seguimiento, evento y matrícula.";
        }

        return MatriculaManualPreviewResponse.builder()
                .accion(accion)
                .idUsuario(usuario.getIdUsuario())
                .idPersona(usuario.getPersona().getIdPersona())
                .dni(dni)
                .usuarioNombreCompleto(nombreCompleto(usuario))
                .idCampania(cursoCampania.getCampania().getIdCampania())
                .campaniaNombre(construirNombreCampania(cursoCampania.getCampania()))
                .idCursoCampania(cursoCampania.getIdCursoCampania())
                .cursoNombre(cursoCampania.getCurso().getNombreCurso())
                .existeRegistroPrevio(existeRegistroPrevio)
                .existeSeguimientoPrevio(existeSeguimientoPrevio)
                .existeMatriculaPrevia(existeMatriculaPrevia)
                .idRegistroPrevio(idRegistroPrevio)
                .idMatriculaPrevia(idMatriculaPrevia)
                .message(message)
                .build();
    }

    @Transactional
    public MatriculaManualCreateResponse crearManual(MatriculaManualRequest req, HttpSession session) {
    	
        Integer adminId = webSessionUtil.getUserId(session);
        if (adminId == null) {
            throw new IllegalStateException("No se pudo identificar al usuario admin en sesión.");
        }
        if (!webSessionUtil.isAdmin(session)) {
            throw new SecurityException("Acceso denegado.");
        }

        Usuario admin = usuarioRepository.findById(adminId)
                .orElseThrow(() -> new IllegalArgumentException("No se encontró el usuario admin en la base de datos."));
        
        MatriculaManualPreviewResponse preview = preview(req);

        if ("BLOQUEADO".equals(preview.getAccion())) {
            throw new IllegalArgumentException(preview.getMessage());
        }

        Usuario usuario = usuarioRepository.findById(preview.getIdUsuario())
                .orElseThrow(() -> new IllegalArgumentException("No se encontró el usuario a matricular."));

        Campania campania = campaniaRepository.findById(req.getIdCampania())
                .orElseThrow(() -> new IllegalArgumentException("No se encontró la campaña seleccionada."));

        CursoCampania cursoCampania = cursoCampaniaRepository
                .findByIdCursoCampaniaAndCampania_IdCampania(req.getIdCursoCampania(), req.getIdCampania())
                .orElseThrow(() -> new IllegalArgumentException("La combinación campaña/curso seleccionada no es válida."));

        String accionEjecutada = "CREADO";

        // Si existe registro previo pero sin matrícula, eliminamos trazabilidad anterior
        if (preview.isExisteRegistroPrevio()) {
            Integer idRegistroPrevio = preview.getIdRegistroPrevio();
            eliminarTrazabilidadPrevia(idRegistroPrevio);
            accionEjecutada = "REEMPLAZADO";
        }

        LocalDateTime now = LocalDateTime.now();

        // Resolver grupo con cupo antes de crear el registro
        Grupo grupoSeleccionado = grupoCupoService.obtenerGrupoDisponibleParaMatricula(
                cursoCampania.getIdCursoCampania(), null);

        Registro registro = new Registro();
        registro.setUsuario(usuario);
        registro.setCampania(campania);
        registro.setCursoCampania(cursoCampania);
        registro.setEstado(Registro.Estado.APROBADO);
        registro.setDeclaraAportante(null);
        registro.setDateCreate(now);
        registro.setUserCreate(adminId);
        registro.setIdGrupo(grupoSeleccionado.getIdGrupo());
        registro = registroRepository.save(registro);

        Seguimiento seguimiento = new Seguimiento();
        seguimiento.setRegistro(registro);
        seguimiento.setFechaLlamada(null);
        seguimiento.setFechaLlamadaDt(null);
        seguimiento.setCondicionLlamada(null);
        seguimiento.setProcedencia(Seguimiento.Procedencia.PLATAFORMA); // ajustar enum real
        seguimiento.setMensajeEnviado(false);
        seguimiento.setMensajeRespondio(false);
        seguimiento.setLinkZoomEnviado(false);
        seguimiento.setIngresoZoom(false);
        seguimiento.setSalvadoZoom(false);
        seguimiento.setCorteCampania("NINGUNO");
        seguimiento.setCondicionFinal("MATRICULADO");
        seguimiento.setObservacion(construirObservacion(req));
        seguimiento.setDateCreate(now);
        seguimiento.setUserCreate(adminId);
        seguimiento.setSemaforo(null);
        seguimiento.setEtapa("CIERRE");
        seguimiento.setUltimoContactoDt(null);
        seguimiento.setUltimoEventoTipo(null);
        seguimiento.setEstadoBoleta(null);
        seguimiento = seguimientoRepository.save(seguimiento);

        String codigoMatricula = resolverCodigoMatricula(cursoCampania.getIdCursoCampania());

        Matricula matricula = new Matricula();
        matricula.setRegistro(registro);
        matricula.setUsuario(usuario);
        matricula.setCursoCampania(cursoCampania);
        matricula.setCodigoMatricula(codigoMatricula);
        matricula.setEstado(Matricula.Estado.VIGENTE);
        matricula.setIdGrupo(grupoSeleccionado.getIdGrupo()); // FK real al grupo
        matricula.setInicioClase(null);
        matricula.setTerminoClase(null);
        matricula.setFechaMatricula(now);
        matricula.setDateCreate(now);
        matricula.setUserCreate(adminId);
        matricula = matriculaRepository.save(matricula);

        // Cerrar grupo si alcanzó su capacidad máxima
        grupoCupoService.cerrarGrupoSiLleno(grupoSeleccionado.getIdGrupo());

        EventoSeguimiento evento = new EventoSeguimiento();
        evento.setRegistro(registro);
        evento.setAdmin(admin);
        evento.setTipoEvento("MATRICULA_MANUAL");
        evento.setCategoria(EventoSeguimiento.Categoria.SISTEMA); // ajustar enum real
        evento.setCanal(EventoSeguimiento.Canal.SISTEMA); // ajustar enum real
        evento.setDireccion(EventoSeguimiento.Direccion.N_A); // ajustar enum real
        evento.setResultado(EventoSeguimiento.Resultado.CONFIRMADO); // o N_A si prefieres
        evento.setDetalle("Creación manual de matrícula para el usuario " + preview.getDni() + " en campaña " + preview.getCampaniaNombre() + " y curso " + preview.getCursoNombre() + ".");
        evento.setFechaEvento(now);
        evento.setDateCreate(now);
        evento.setUserCreate(adminId);
        eventoSeguimientoRepository.save(evento);

        return MatriculaManualCreateResponse.builder()
                .idRegistroNuevo(registro.getIdRegistro())
                .idMatriculaNueva(matricula.getIdMatricula())
                .codigoMatricula(codigoMatricula)
                .accionEjecutada(accionEjecutada)
                .message("Matrícula manual generada correctamente.")
                .build();
    }

    private void eliminarTrazabilidadPrevia(Integer idRegistro) {
        // Orden importante
        jdbc.update("DELETE FROM tb_seg_correo_envio WHERE id_registro = ?", idRegistro);
        jdbc.update("DELETE FROM tb_seg_sms_envio WHERE id_registro = ?", idRegistro);

        eventoSeguimientoRepository.deleteByRegistroId(idRegistro);
        seguimientoRepository.deleteByRegistroId(idRegistro);
        matriculaRepository.deleteByRegistroId(idRegistro);
        registroRepository.deleteByIdRegistro(idRegistro);
    }

    private String resolverCodigoMatricula(Integer idCursoCampania) {
        List<String> codigos = matriculaRepository.findCodigosByCursoCampania(idCursoCampania);

        if (codigos != null && !codigos.isEmpty() && StringUtils.hasText(codigos.get(0))) {
            return codigos.get(0).trim();
        }

        // fallback porque codigo_matricula es NOT NULL
        return "MAT-CC-" + idCursoCampania;
    }

    private String construirObservacion(MatriculaManualRequest req) {
        String base = "Matrícula manual generada para regularización de registro histórico.";
        if (StringUtils.hasText(req.getObservacion())) {
            return base + " Observación: " + req.getObservacion().trim();
        }
        return base;
    }

    private String normalizarDni(String dni) {
        if (dni == null) return "";
        return dni.replaceAll("\\D", "").trim();
    }

    private String nombreCompleto(Usuario u) {
        if (u.getPersona() == null) return "";
        String n = u.getPersona().getNombres() == null ? "" : u.getPersona().getNombres().trim();
        String a = u.getPersona().getApellidos() == null ? "" : u.getPersona().getApellidos().trim();
        return (n + " " + a).trim();
    }

    private String construirNombreCampania(Campania c) {
        String codigo = (c.getCodigoCampania() == null || c.getCodigoCampania().isBlank()) ? "Campaña" : c.getCodigoCampania().trim();
        return codigo + " " + c.getAnio();
    }
}