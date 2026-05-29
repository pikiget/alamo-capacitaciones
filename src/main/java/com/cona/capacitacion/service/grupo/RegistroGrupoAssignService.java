package com.cona.capacitacion.service.grupo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.cona.capacitacion.repository.AdminGrupoRepository;
import com.cona.capacitacion.repository.IRegistroRepository;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistroGrupoAssignService {

	private final AdminGrupoRepository grupoRepo;
	private final IRegistroRepository registroRepo;
	private final GrupoCupoService grupoCupoService;

	public RegistroGrupoAssignService(AdminGrupoRepository grupoRepo,
			IRegistroRepository registroRepo,
			GrupoCupoService grupoCupoService) {
		this.grupoRepo = grupoRepo;
		this.registroRepo = registroRepo;
		this.grupoCupoService = grupoCupoService;
	}

	/**
	 * Asigna el grupo menos cargado (con cupo disponible) a un registro recién creado.
	 * NUNCA deja el registro sin grupo: si no hay grupos abiertos con cupo,
	 * crea uno automáticamente.
	 *
	 * @return idGrupo asignado (nunca null).
	 */
	@Transactional
	public Integer assignOnCreateRegistro(int idRegistro, int idCursoCampania) {
		var grupo = grupoCupoService.obtenerGrupoDisponibleParaMatricula(idCursoCampania, null);
		registroRepo.assignGrupoToRegistro(idRegistro, grupo.getIdGrupo());
		return grupo.getIdGrupo();
	}

	/**
	 * Distribuye los registros sin grupo (id_grupo IS NULL) entre los grupos ABIERTOS
	 * con cupo disponible. Si no hay grupos con cupo, crea uno automáticamente antes
	 * de distribuir.
	 */
	@Transactional
	public long assignPendientesByCursoCampania(int idCursoCampania) {

		var groups = grupoRepo.openGroupsWithCupoParaMatricula(idCursoCampania);

		// Si no hay grupos con cupo, crear uno automático y reintentar
		if (groups == null || groups.isEmpty()) {
			grupoCupoService.crearGrupoAutomatico(idCursoCampania);
			groups = grupoRepo.openGroupsWithCupoParaMatricula(idCursoCampania);
			if (groups == null || groups.isEmpty()) return 0;
		}

		// PriorityQueue por carga (least-loaded real)
		record G(int idGrupo, long carga) {
		}
		var pq = new java.util.PriorityQueue<G>(Comparator.comparingLong(G::carga).thenComparingInt(G::idGrupo));

		for (Object[] r : groups) {
		    int idGrupo = ((Number) r[0]).intValue();
		    // r[1] = codigoGrupo, r[2] = carga, r[3] = matriculasVigentes
		    long carga = ((Number) r[2]).longValue();
		    pq.add(new G(idGrupo, carga));
		}

		long asignados = 0;

		while (true) {
			var pendientes = registroRepo.findUnassignedIdsByCursoCampania(idCursoCampania, PageRequest.of(0, 500));
			if (pendientes.isEmpty()) break;

			Map<Integer, List<Integer>> bucket = new HashMap<>();

			for (Integer idReg : pendientes) {
				var g = pq.poll();
				if (g == null) break;

				bucket.computeIfAbsent(g.idGrupo(), k -> new ArrayList<>()).add(idReg);
				pq.add(new G(g.idGrupo(), g.carga() + 1));
				asignados++;
			}

			for (var e : bucket.entrySet()) {
				registroRepo.assignGrupoToRegistros(e.getKey(), e.getValue());
			}
		}

		return asignados;
	}

	// ---------------------------------------------------------------------------
	// REBALANCEO SEGURO (solo movibles: PRE_REGISTRADO sin seguimiento activo y sin matrícula)
	// ---------------------------------------------------------------------------

	/**
	 * Redistribuye registros movibles desde grupos con exceso (incluyendo CERRADO/LLENO)
	 * hacia grupos ABIERTO con cupo disponible.
	 *
	 * Fuentes: cualquier grupo con pendientesMovibles > 0.
	 * Destinos: grupos ABIERTO con cuposDisponibles > 0.
	 *
	 * @return Número de registros movidos.
	 */
	@Transactional
	public long rebalanceMoviblesByCursoCampania(int idCursoCampania) {
		return rebalancearInternamente(idCursoCampania, false);
	}

	// ---------------------------------------------------------------------------
	// REBALANCEO FORZADO (todos los PRE_REGISTRADO sin matrícula)
	// ---------------------------------------------------------------------------

	/**
	 * Redistribuye TODOS los registros PRE_REGISTRADO sin matrícula desde grupos
	 * con exceso (incluyendo CERRADO/LLENO) hacia grupos ABIERTO con cupo disponible.
	 *
	 * @return Número de registros movidos.
	 */
	@Transactional
	public long rebalanceForzadoByCursoCampania(int idCursoCampania) {
		return rebalancearInternamente(idCursoCampania, true);
	}

	// ---------------------------------------------------------------------------
	// Algoritmo compartido
	// ---------------------------------------------------------------------------

	private long rebalancearInternamente(int idCursoCampania, boolean forzado) {

		var allRows = grupoRepo.groupsForRebalance(idCursoCampania);
		if (allRows == null || allRows.isEmpty()) return 0;

		record GInfo(int idGrupo, String codigo, String estado, long pendientes, long cuposDisp) {
		}

		List<GInfo> todos = new ArrayList<>();
		for (Object[] r : allRows) {
			todos.add(new GInfo(
					((Number) r[0]).intValue(),
					(String)  r[1],
					(String)  r[2],
					((Number) r[4]).longValue(), // pendientesMovibles
					((Number) r[6]).longValue()  // cuposDisponibles
			));
		}

		// Destinos: ABIERTO con cupo > 0
		List<GInfo> destinos = todos.stream()
				.filter(g -> "ABIERTO".equals(g.estado()) && g.cuposDisp() > 0)
				.sorted(Comparator.comparing(GInfo::codigo))
				.collect(java.util.stream.Collectors.toList());

		if (destinos.isEmpty()) return 0;

		// Total de pendientes a redistribuir (todos los grupos)
		long totalPendientes = todos.stream().mapToLong(GInfo::pendientes).sum();
		if (totalPendientes == 0) return 0;

		// Objetivo: distribuir totalPendientes equitativamente entre destinos
		int nDests = destinos.size();
		long base = totalPendientes / nDests;
		long rem  = totalPendientes % nDests;

		Map<Integer, Long> target = new HashMap<>();
		for (int i = 0; i < nDests; i++) {
			target.put(destinos.get(i).idGrupo(), base + (i < rem ? 1 : 0));
		}

		// Estado actual de pendientes por grupo (para tracking local)
		Map<Integer, Long> load = new HashMap<>();
		for (GInfo g : todos) {
			load.put(g.idGrupo(), g.pendientes());
		}

		// Cola de deficits (destinos que necesitan más pendientes)
		record Need(int idGrupo, long need) {
		}
		Deque<Need> deficits = new ArrayDeque<>();
		for (GInfo d : destinos) {
			long deficit = target.get(d.idGrupo()) - d.pendientes();
			if (deficit > 0) deficits.addLast(new Need(d.idGrupo(), deficit));
		}

		if (deficits.isEmpty()) return 0;

		long moved = 0;

		// Recorrer fuentes: grupos con exceso relativo a su target (o todos si no son destino)
		for (GInfo from : todos) {
			long excess;
			if (target.containsKey(from.idGrupo())) {
				// Este grupo también es destino: solo dar lo que excede su propio target
				excess = from.pendientes() - target.get(from.idGrupo());
			} else {
				// No es destino (CERRADO o LLENO): todos sus pendientes son excess
				excess = from.pendientes();
			}

			if (excess <= 0) continue;

			while (excess > 0 && !deficits.isEmpty()) {
				Need to   = deficits.peekFirst();
				int take  = (int) Math.min(Math.min(excess, to.need()), 500);

				List<Integer> ids = forzado
						? registroRepo.pickAllFromGrupo(idCursoCampania, from.idGrupo(), PageRequest.of(0, take))
						: registroRepo.pickMoviblesFromGrupo(idCursoCampania, from.idGrupo(), PageRequest.of(0, take));

				if (ids.isEmpty()) break; // no hay movibles en este grupo

				int updated = registroRepo.moveRegistrosGrupo(from.idGrupo(), to.idGrupo(), ids);
				if (updated <= 0) break;

				moved  += updated;
				excess -= updated;

				load.put(from.idGrupo(), load.get(from.idGrupo()) - updated);
				load.put(to.idGrupo(),   load.get(to.idGrupo())   + updated);

				long newNeed = to.need() - updated;
				deficits.pollFirst();
				if (newNeed > 0) deficits.addFirst(new Need(to.idGrupo(), newNeed));
			}
		}

		return moved;
	}
}
