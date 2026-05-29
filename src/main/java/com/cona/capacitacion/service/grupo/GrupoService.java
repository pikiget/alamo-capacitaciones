package com.cona.capacitacion.service.grupo;

import com.cona.capacitacion.dto.grupo.*;
import com.cona.capacitacion.model.Grupo;
import com.cona.capacitacion.model.Grupo.GrupoEstado;
import com.cona.capacitacion.model.GrupoResponsable;
import com.cona.capacitacion.model.GrupoResponsable.GrupoRol;
import com.cona.capacitacion.repository.AdminGrupoRepository;
import com.cona.capacitacion.repository.AdminGrupoResponsableRepository;
import com.cona.capacitacion.repository.IMatriculaRepository;

import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;
import java.util.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@Service
public class GrupoService {

	private final AdminGrupoRepository grupoRepo;
	private final AdminGrupoResponsableRepository respRepo;
	private final RegistroGrupoAssignService assignService;
	private final IMatriculaRepository matriculaRepo;

	public GrupoService(AdminGrupoRepository grupoRepo, AdminGrupoResponsableRepository respRepo,
			RegistroGrupoAssignService assignService, IMatriculaRepository matriculaRepo) {
		this.grupoRepo = grupoRepo;
		this.respRepo = respRepo;
		this.assignService = assignService;
		this.matriculaRepo = matriculaRepo;
	}

	public GrupoMetaResponse meta() {
		var camp = grupoRepo.metaCampanias().stream().map(r -> new GrupoMetaResponse.CampaniaDto((Integer) r[0], (String) r[1])).toList();

		var cursos = grupoRepo.metaCursosCampania().stream().map(r -> new GrupoMetaResponse.CursoCampaniaDto((Integer) r[0], (Integer) r[1], (String) r[2])).toList();

		var admins = grupoRepo.metaAdmins().stream().map(r -> new GrupoMetaResponse.AdminDto((Integer) r[0], (String) r[1], (String) r[2])).toList();

		return new GrupoMetaResponse(camp, cursos, admins);
	}

	public GrupoListResponse list(Integer campania, Integer curso, String estado, String q, int page, int size) {

		int safePage = Math.max(1, page);
		int safeSize = Math.min(100, Math.max(1, size));

		Pageable pageable = PageRequest.of(safePage - 1, safeSize);

		Page<Object[]> p = grupoRepo.listBase(campania, curso, estado, q, pageable);

		var base = p.getContent();

		long total = p.getTotalElements();
		int totalPages = Math.max(1, p.getTotalPages());

		// IDs para cargar responsables en batch
		List<Integer> ids = base.stream().map(r -> (Integer) r[0]).toList();

		Map<Integer, List<GrupoResponsableDto>> respByGrupo = new HashMap<>();
		if (!ids.isEmpty()) {
			var respRows = respRepo.responsablesByGrupos(ids);
			for (Object[] r : respRows) {
				Integer idGrupo = (Integer) r[0];
				var dto = new GrupoResponsableDto((Integer) r[1], // idUsuario
						(String) r[2], // nombres
						(String) r[3], // apellidos
						(String) r[4], // rol
						toInt01(r[5]) // ✅ antes: ((Number) r[5]).intValue()
				);
				respByGrupo.computeIfAbsent(idGrupo, k -> new ArrayList<>()).add(dto);
			}
		}

		var items = base.stream().map(r -> {
			Integer idGrupo       = (Integer) r[0];
			Integer capacidadMax  = (r[6]  == null ? 45          : ((Number) r[6]).intValue());
			Long totalHistorico   = (r[9]  == null ? 0L          : ((Number) r[9]).longValue());
			Long totalPendientes  = (r[10] == null ? 0L          : ((Number) r[10]).longValue());
			Long totalAprobados   = (r[11] == null ? 0L          : ((Number) r[11]).longValue());
			Long totalRechazados  = (r[12] == null ? 0L          : ((Number) r[12]).longValue());
			Long totalMatriculas  = (r[13] == null ? 0L          : ((Number) r[13]).longValue());
			Integer cuposDisp     = (r[14] == null ? capacidadMax : ((Number) r[14]).intValue());
			String estadoCupo     = calcularEstadoCupo(cuposDisp, capacidadMax);
			return new GrupoItemDto(
					idGrupo,
					(Integer) r[1],  // idCampania
					(Integer) r[2],  // idCursoCampania
					(String)  r[3],  // codigoGrupo
					(String)  r[4],  // nombreGrupo
					(String)  r[5],  // estado
					capacidadMax,
					(String)  r[7],  // cursoNombre
					(String)  r[8],  // campaniaNombre
					totalHistorico,
					totalPendientes,
					totalAprobados,
					totalRechazados,
					totalMatriculas,
					cuposDisp,
					estadoCupo,
					respByGrupo.getOrDefault(idGrupo, List.of()));
		}).toList();

		return new GrupoListResponse(items, safePage, totalPages, total);
	}

	@Transactional
	public GrupoCreateResponse create(GrupoUpsertRequest req) {

		String codigo = req.codigoGrupo().trim();

		if (grupoRepo.existsByIdCursoCampaniaAndCodigoGrupo(req.idCursoCampania(), codigo)) {
			throw new IllegalArgumentException("Ya existe un grupo con ese código en este curso/campaña.");
		}
		
		int capacidad = (req.capacidadMaxima() != null && req.capacidadMaxima() > 0) ? req.capacidadMaxima() : 45;

		Grupo g = new Grupo();
		g.setIdCursoCampania(req.idCursoCampania());
		g.setCodigoGrupo(req.codigoGrupo().trim());
		g.setNombreGrupo(req.nombreGrupo());
		g.setEstado(GrupoEstado.valueOf(req.estado().trim().toUpperCase()));
		g.setCapacidadMaxima(capacidad);
		Grupo saved = grupoRepo.save(g);

		int idCc = saved.getIdCursoCampania();
		
		// 1) Backfill pendientes (id_grupo IS NULL)
		assignService.assignPendientesByCursoCampania(idCc);

		// 2) Rebalance SAFE (solo movibles) cuando aparece un nuevo grupo
		assignService.rebalanceMoviblesByCursoCampania(idCc);
		
		
		return new GrupoCreateResponse(saved.getIdGrupo());
	}

	@Transactional
	public void update(Integer idGrupo, GrupoUpsertRequest req) {
		Grupo g = grupoRepo.findById(idGrupo).orElseThrow(() -> new IllegalArgumentException("Grupo no encontrado"));

		// Validar: no cambiar idCursoCampania si ya tiene registros o matrículas
		if (!g.getIdCursoCampania().equals(req.idCursoCampania())) {
			boolean tieneRegistros = !grupoRepo.openGroupsWithLoad(g.getIdCursoCampania()).isEmpty()
					|| matriculaRepo.countVigentesByGrupo(idGrupo) > 0;
			// Chequeo más directo: si el grupo tiene matrícula vigente, bloquear cambio de cc
			if (matriculaRepo.countVigentesByGrupo(idGrupo) > 0) {
				throw new IllegalArgumentException("No se puede cambiar el curso-campaña: el grupo tiene matrículas vigentes.");
			}
		}

		// Validar: nueva capacidad_maxima no puede ser menor que las matrículas vigentes actuales
		int nuevaCapacidad = (req.capacidadMaxima() != null && req.capacidadMaxima() > 0) ? req.capacidadMaxima() : 45;
		long vigentes = matriculaRepo.countVigentesByGrupo(idGrupo);
		if (nuevaCapacidad < vigentes) {
			throw new IllegalArgumentException(
					"La capacidad máxima (" + nuevaCapacidad + ") no puede ser menor al número de matrículas vigentes actuales (" + vigentes + ").");
		}

		// Validar: no se puede reabrir (ABIERTO) un grupo cuya capacidad ya está cubierta
		boolean solicitaAbierto = "ABIERTO".equalsIgnoreCase(req.estado() != null ? req.estado().trim() : "");
		if (solicitaAbierto && nuevaCapacidad <= vigentes) {
			throw new IllegalArgumentException(
					"No se puede abrir el grupo: la capacidad máxima (" + nuevaCapacidad
					+ ") debe ser mayor que las matrículas vigentes actuales (" + vigentes + ").");
		}

		g.setIdCursoCampania(req.idCursoCampania());
		g.setCodigoGrupo(req.codigoGrupo().trim());
		g.setNombreGrupo(req.nombreGrupo());
		g.setEstado(GrupoEstado.valueOf(req.estado().trim().toUpperCase()));
		g.setCapacidadMaxima(nuevaCapacidad);
		grupoRepo.save(g);

		assignService.assignPendientesByCursoCampania(g.getIdCursoCampania());
		assignService.rebalanceMoviblesByCursoCampania(g.getIdCursoCampania());
	}

	@Transactional
	public void setResponsables(Integer idGrupo, GrupoResponsablesRequest req) {
		var resps = req.responsables() == null ? List.<GrupoResponsablesRequest.Resp>of() : req.responsables();

		boolean hasPrincipalActivo = resps.stream().anyMatch(r -> "PRINCIPAL".equalsIgnoreCase(r.rol()) && Integer.valueOf(1).equals(r.activo()));
		if (!hasPrincipalActivo) {
			throw new IllegalArgumentException("Debe existir al menos un responsable PRINCIPAL activo.");
		}

		// Reemplazo total (simple y consistente)
		respRepo.deleteByGrupo(idGrupo);

		// Inserta nuevos
		for (var r : resps) {
			GrupoResponsable gr = new GrupoResponsable();
			gr.setIdGrupo(idGrupo);
			gr.setIdUsuarioAdmin(r.idUsuario());
			gr.setRol(GrupoRol.valueOf(r.rol().trim().toUpperCase()));
			gr.setActivo(r.activo() != null && r.activo() == 1);
			respRepo.save(gr);
		}
	}

	@Transactional
	public GrupoRebalanceoResponse rebalanceo(GrupoRebalanceoRequest req) {
		int idCc = req.idCursoCampania();
		String tipo = req.tipo().trim().toUpperCase();
		long moved;
		String msg;

		if ("FORZADO".equals(tipo)) {
			moved = assignService.rebalanceForzadoByCursoCampania(idCc);
			msg = moved > 0
					? "Rebalanceo forzado: se redistribuyeron " + moved + " registros."
					: "Sin cambios: la distribución ya es óptima o no hay 2+ grupos abiertos.";
		} else {
			// SEGURO: backfill pendientes primero, luego rebalanceo safe
			assignService.assignPendientesByCursoCampania(idCc);
			moved = assignService.rebalanceMoviblesByCursoCampania(idCc);
			msg = moved > 0
					? "Rebalanceo seguro: se redistribuyeron " + moved + " registros movibles."
					: "Sin cambios: no hay registros movibles o la distribución ya es óptima.";
		}
		return new GrupoRebalanceoResponse(moved, tipo, msg);
	}

	private static int toInt01(Object v) {
		if (v == null) return 0;
		if (v instanceof Number n) return n.intValue();
		if (v instanceof Boolean b) return b ? 1 : 0;
		if (v instanceof String s) return Integer.parseInt(s.trim());
		throw new IllegalArgumentException("Tipo no soportado para int: " + v.getClass());
	}

	/**
	 * Calcula el estado de cupo textual basado en los cupos disponibles.
	 * - LLENO: 0 cupos.
	 * - CASI_LLENO: cupos <= 10% de la capacidad máxima (al menos 1 libre).
	 * - DISPONIBLE: más del 10% libre.
	 */
	private static String calcularEstadoCupo(int cuposDisponibles, int capacidadMaxima) {
		if (cuposDisponibles <= 0) return "LLENO";
		double umbral = Math.max(1, capacidadMaxima * 0.10);
		if (cuposDisponibles <= umbral) return "CASI_LLENO";
		return "DISPONIBLE";
	}

}