package com.cona.capacitacion.service;

import java.util.Comparator;
import org.springframework.stereotype.Service;
import com.cona.capacitacion.model.Campania;
import com.cona.capacitacion.model.CursoCampania;
import com.cona.capacitacion.model.Registro;
import com.cona.capacitacion.model.Seguimiento;
import com.cona.capacitacion.model.Seguimiento.Procedencia;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.ICursoCampaniaRepository;
import com.cona.capacitacion.repository.ICursoRepository;
import com.cona.capacitacion.repository.IRegistroRepository;
import com.cona.capacitacion.repository.ISeguimientoRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.grupo.RegistroGrupoAssignService;

import jakarta.annotation.Nullable;
import jakarta.transaction.Transactional;

@Service
public class InscripcionService {

	private final ICursoRepository cursoRepo;
	private final ICursoCampaniaRepository cursoCampaniaRepo;
	private final IRegistroRepository registroRepo;
	private final ISeguimientoRepository seguimientoRepo;
	private final IUsuarioRepository usuarioRepo;
	private final RegistroGrupoAssignService assignService;

	public InscripcionService(ICursoRepository cursoRepo,
			ICursoCampaniaRepository cursoCampaniaRepo, IRegistroRepository registroRepo,
			ISeguimientoRepository seguimientoRepo, IUsuarioRepository usuarioRepo,
			RegistroGrupoAssignService assignService) {
		this.cursoRepo = cursoRepo;
		this.cursoCampaniaRepo = cursoCampaniaRepo;
		this.registroRepo = registroRepo;
		this.seguimientoRepo = seguimientoRepo;
		this.usuarioRepo = usuarioRepo;
		this.assignService = assignService;
	}

	/**
	 * Confirma PRE-REGISTRO del usuario a un curso en una campaña. Si no llega
	 * campaniaId, elige una campaña ACTIVA vinculada al curso (si hay varias, toma
	 * la de anio más reciente).
	 */
	@Transactional
	public InscripcionResult confirmar(Integer idUsuario, Integer idCurso, @Nullable Integer campaniaId,
			@Nullable Boolean declaraAportante) {
	    var curso = cursoRepo.findById(idCurso)
	        .orElseThrow(() -> new IllegalArgumentException("Curso inexistente"));
	    if (Boolean.FALSE.equals(curso.getActivo())) {
	        throw new IllegalStateException("El curso no está activo");
	    }

	    CursoCampania cursoCampania;
	    Campania campania;

	    if (campaniaId != null) {
	        cursoCampania = cursoCampaniaRepo
	            .findByCurso_IdCursoAndCampania_IdCampania(idCurso, campaniaId)
	            .orElseThrow(() -> new IllegalArgumentException("El curso no está asociado a la campaña seleccionada"));
	        campania = cursoCampania.getCampania();
	        
	        
	        if (!"ACTIVA".equals(campania.getEstado().name())) {
	            throw new IllegalStateException("La campaña no está ACTIVA");
	        }
	        
	        
	    } else {
	        var activos = cursoCampaniaRepo.findActivosByCurso(idCurso);
	        if (activos.isEmpty()) {
	            throw new IllegalStateException("No hay campañas ACTIVAS asociadas a este curso");
	        }
	        cursoCampania = activos.stream()
	            .max(Comparator.comparingInt(cc -> cc.getCampania().getAnio()))
	            .orElseThrow();
	        campania = cursoCampania.getCampania();
	    }

	    var existente = registroRepo
	        .findByUsuario_IdUsuarioAndCampania_IdCampania(idUsuario, campania.getIdCampania());
	    if (existente.isPresent()) {
	        return new InscripcionResult(false, existente.get()); // NO creado
	    }

	    // crear
	    Usuario usuario = usuarioRepo.findById(idUsuario)
	        .orElseThrow(() -> new IllegalStateException("Usuario no encontrado"));
	    var reg = new Registro();
	    reg.setUsuario(usuario);
	    reg.setCampania(campania);
	    reg.setCursoCampania(cursoCampania);
	    reg.setEstado(Registro.Estado.PRE_REGISTRADO);
	    reg.setDeclaraAportante(declaraAportante);
	    reg = registroRepo.saveAndFlush(reg);
	    
	    Integer idGrupo = assignService.assignOnCreateRegistro(reg.getIdRegistro(), cursoCampania.getIdCursoCampania());
	    if (idGrupo != null) reg.setIdGrupo(idGrupo); // si tu entity tiene el campo
	    
	    registroRepo.flush(); // opcional, pero útil si luego lees en la misma tx

	    var seg = new Seguimiento();
	    seg.setRegistro(reg);
	    seguimientoRepo.saveAndFlush(seg);            
	    seg.setEtapa("NUEVO");
	    seg.setProcedencia(Procedencia.PLATAFORMA);
	    
	    return new InscripcionResult(true, reg);       // creado
	}
}
