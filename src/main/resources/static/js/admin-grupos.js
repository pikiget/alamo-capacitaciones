(() => {
	const $ = (id) => document.getElementById(id);

	// ====== ESTADO ======
	const state = {
		inited: false,
		data: [],          // todos los grupos cargados del servidor
		admins: [],
		campanias: [],
		cursosByCampania: new Map(),
		metaLoaded: false,
	};

	// ====== UTILIDADES ======

	function escapeHtml(str) {
		return String(str ?? "")
			.replaceAll("&", "&amp;")
			.replaceAll("<", "&lt;")
			.replaceAll(">", "&gt;")
			.replaceAll('"', "&quot;")
			.replaceAll("'", "&#039;");
	}

	async function fetchJson(url, opts = {}) {
		const resp = await fetch(url, {
			headers: { Accept: "application/json", "Content-Type": "application/json", ...(opts.headers || {}) },
			...opts,
		});
		const ct = resp.headers.get("content-type") || "";
		const payload = ct.includes("application/json")
			? await resp.json().catch(() => null)
			: await resp.text().catch(() => null);
		if (!resp.ok) {
			const msg = (payload && typeof payload === "object" && payload.message)
				? payload.message
				: (typeof payload === "string" && payload.trim()) ? payload : `HTTP ${resp.status}`;
			throw new Error(msg);
		}
		return payload;
	}

	// ====== TOASTS ======

	function showGrupoToast(type, msg) {
		const container = $("grpToastContainer");
		if (!container) return;
		const iconMap = {
			success: "bi-check-circle-fill text-success",
			danger:  "bi-x-circle-fill text-danger",
			warning: "bi-exclamation-triangle-fill text-warning",
			info:    "bi-info-circle-fill text-info",
		};
		const icon = iconMap[type] || iconMap.info;
		const id = "grpToast_" + Date.now();
		container.insertAdjacentHTML("beforeend", `
      <div id="${id}" class="toast align-items-center text-bg-${type === "danger" ? "danger" : type === "warning" ? "warning" : "light"} border-0" role="alert" aria-live="assertive">
        <div class="d-flex">
          <div class="toast-body d-flex align-items-center gap-2" style="color:${type === "danger" ? "#fff" : type === "warning" ? "#664d03" : "#111"};">
            <i class="bi ${icon} flex-shrink-0"></i>
            <span>${escapeHtml(msg)}</span>
          </div>
          <button type="button" class="btn-close me-2 m-auto ${type === "danger" ? "btn-close-white" : ""}" data-bs-dismiss="toast"></button>
        </div>
      </div>`);
		const el = $(id);
		const toast = new bootstrap.Toast(el, { delay: 6000 });
		toast.show();
		el.addEventListener("hidden.bs.toast", () => el.remove());
	}

	// ====== LOADER ======

	function setLoading(on) {
		$("grpLoader")?.classList.toggle("d-none", !on);
	}

	// ====== META ======

	async function loadMetaOnce() {
		if (state.metaLoaded) return;
		try {
			const data = await fetchJson("/api/admin/grupos/meta");
			state.campanias = data.campanias || [];
			state.admins = data.admins || [];
			state.cursosByCampania = new Map();
			for (const c of (data.cursos || [])) {
				const arr = state.cursosByCampania.get(c.idCampania) || [];
				arr.push(c);
				state.cursosByCampania.set(c.idCampania, arr);
			}
			state.metaLoaded = true;
			poblarCampaniasFiltro();
			poblarCampaniasModal();
		} catch (e) {
			showGrupoToast("danger", "Error cargando meta: " + e.message);
		}
	}

	function poblarCampaniasFiltro() {
		const sel = $("grpFilterCampania");
		if (!sel) return;
		const prev = sel.value;
		sel.innerHTML = `<option value="">Campaña: Todas</option>` +
			state.campanias.map(c => `<option value="${c.idCampania}">${escapeHtml(c.nombre)}</option>`).join("");
		if (prev) sel.value = prev;
	}

	function poblarCampaniasModal() {
		const sel = $("grp_ccCampania");
		if (!sel) return;
		sel.innerHTML = `<option value="">Selecciona campaña…</option>` +
			state.campanias.map(c => `<option value="${c.idCampania}">${escapeHtml(c.nombre)}</option>`).join("");
	}

	function poblarCursosModal(idCampania) {
		const sel = $("grp_ccCurso");
		if (!sel) return;
		const cursos = state.cursosByCampania.get(Number(idCampania)) || [];
		sel.innerHTML = cursos.length
			? cursos.map(c => `<option value="${c.idCursoCampania}">${escapeHtml(c.cursoNombre)}</option>`).join("")
			: `<option value="">Sin cursos para esta campaña</option>`;
		sel.disabled = cursos.length === 0;
	}

	// ====== CARGA DE LISTA ======

	async function loadList() {
		setLoading(true);
		try {
			// Cargamos hasta 200 grupos — sin paginación en frontend
			const data = await fetchJson("/api/admin/grupos?page=1&size=200");
			state.data = data.items || [];
			renderFiltered();
		} catch (e) {
			showGrupoToast("danger", "Error cargando grupos: " + e.message);
		} finally {
			setLoading(false);
		}
	}

	// ====== FILTROS FRONTEND ======

	function applyFrontendFilter(grupos) {
		const campania = $("grpFilterCampania")?.value || "";
		const estado   = $("grpFilterEstado")?.value || "";
		const q        = ($("grpSearchInput")?.value || "").toLowerCase().trim();

		return grupos.filter(g => {
			if (campania && String(g.idCampania) !== campania) return false;
			if (estado && g.estado !== estado) return false;
			if (q) {
				const haystack = [
					g.codigoGrupo,
					g.nombreGrupo,
					g.cursoNombre,
					g.campaniaNombre,
					...(g.responsables || []).map(r => `${r.nombres} ${r.apellidos}`),
				].join(" ").toLowerCase();
				if (!haystack.includes(q)) return false;
			}
			return true;
		});
	}

	function renderFiltered() {
		renderSecciones(applyFrontendFilter(state.data));
	}

	// ====== RENDER SECCIONES ======

	function groupBySec(grupos) {
		const map = new Map();
		for (const g of grupos) {
			const key = g.idCursoCampania;
			if (!map.has(key)) {
				map.set(key, {
					idCursoCampania: g.idCursoCampania,
					cursoNombre: g.cursoNombre,
					campaniaNombre: g.campaniaNombre,
					grupos: [],
				});
			}
			map.get(key).grupos.push(g);
		}
		return [...map.values()];
	}

	/**
	 * Calcula info de la barra de progreso basada en matrículas vigentes vs capacidad máxima.
	 * @param {number} matriculas  - Matrículas vigentes del grupo.
	 * @param {number} capacidad   - Capacidad máxima del grupo.
	 */
	function barInfo(matriculas, capacidad) {
		if (capacidad && capacidad > 0) {
			const pct = Math.min(100, Math.round((matriculas / capacidad) * 100));
			const color = pct <= 70 ? "bg-success" : pct <= 90 ? "bg-warning" : "bg-danger";
			return { pct, color, label: `${matriculas} / ${capacidad}` };
		}
		return { pct: 0, color: "bg-secondary", label: String(matriculas) };
	}

	function renderCardGrupo(g) {
		const bar = barInfo(g.totalMatriculas ?? 0, g.capacidadMaxima ?? 45);

		// Badge de estado del grupo
		const estadoBadge = g.estado === "ABIERTO"
			? `<span class="badge text-bg-success">Abierto</span>`
			: `<span class="badge text-bg-secondary">Cerrado</span>`;

		// Badge de cupo
		const cupoBadgeMap = {
			LLENO:      `<span class="badge text-bg-danger ms-1">LLENO</span>`,
			CASI_LLENO: `<span class="badge text-bg-warning text-dark ms-1">CASI LLENO</span>`,
			DISPONIBLE: `<span class="badge text-bg-success ms-1">DISPONIBLE</span>`,
		};
		const cupoBadge = cupoBadgeMap[g.estadoCupo] || "";

		const respsHtml = (g.responsables || []).length
			? (g.responsables || []).map(r => {
				const rolBadge = r.rol === "PRINCIPAL"
					? `<span class="badge text-bg-primary" style="font-size:.65rem;">Principal</span>`
					: `<span class="badge text-bg-light border text-muted" style="font-size:.65rem;">Soporte</span>`;
				const inactivo = r.activo === 0 ? ` <span class="text-muted">(inactivo)</span>` : "";
				return `<div class="grp-resp-row">
          <i class="bi bi-person${r.rol === "PRINCIPAL" ? "-fill text-primary" : " text-muted"}"></i>
          <span>${escapeHtml(r.nombres)} ${escapeHtml(r.apellidos)}${inactivo}</span>
          ${rolBadge}
        </div>`;
			}).join("")
			: `<div class="text-muted fst-italic">Sin responsables</div>`;

		// Color de pendientes: rojo si hay pendientes pero el grupo está cerrado/lleno
		const pendientes = g.totalPendientes ?? 0;
		const pendientesColor = (pendientes > 0 && (g.cuposDisponibles ?? 0) === 0)
			? "#dc3545"
			: pendientes > 0 ? "#0d6efd" : "#6c757d";

		return `
    <div class="col-12 col-md-6 col-xl-4">
      <div class="card grp-card-grupo h-100 shadow-sm">
        <div class="card-header d-flex justify-content-between align-items-center">
          <span class="fw-bold">${escapeHtml(g.codigoGrupo)}</span>
          <div class="d-flex align-items-center gap-1">${estadoBadge}${cupoBadge}</div>
        </div>
        <div class="card-body">
          ${g.nombreGrupo ? `<p class="text-muted small mb-2">${escapeHtml(g.nombreGrupo)}</p>` : ""}

          <!-- Pendientes: métrica operativa principal -->
          <div class="d-flex justify-content-between align-items-center mb-2">
            <span class="text-muted" style="font-size:.8rem;">Pendientes</span>
            <strong style="font-size:1.35rem; color:${pendientesColor};">${pendientes}</strong>
          </div>

          <!-- Barra de cupo por matrículas vigentes -->
          <div class="d-flex justify-content-between mb-1" style="font-size:.8rem;">
            <span class="text-muted">Matrículas</span>
            <strong>${escapeHtml(bar.label)}</strong>
          </div>
          <div class="progress mb-1" style="height:7px; border-radius:4px;" title="Matrículas vigentes / Capacidad máxima">
            <div class="progress-bar ${bar.color}" style="width:${bar.pct}%; transition:width .4s;"></div>
          </div>
          <!-- Cupos disponibles -->
          <div class="text-end mb-3" style="font-size:.75rem; color: ${(g.cuposDisponibles ?? 0) === 0 ? '#dc3545' : '#198754'};">
            ${(g.cuposDisponibles ?? 0) > 0 ? `${g.cuposDisponibles} cupo${g.cuposDisponibles !== 1 ? "s" : ""} disponible${g.cuposDisponibles !== 1 ? "s" : ""}` : "Sin cupos disponibles"}
          </div>

          <!-- Contadores secundarios: Aprobados / Rechazados / Histórico -->
          <div class="d-flex gap-3 mb-3 justify-content-center" style="font-size:.72rem; color:#6c757d;">
            <span title="Registros aprobados"><i class="bi bi-check-circle me-1 text-success"></i>${g.totalAprobados ?? 0} aprobados</span>
            <span title="Registros rechazados"><i class="bi bi-x-circle me-1 text-danger"></i>${g.totalRechazados ?? 0} rechazados</span>
            <span title="Total histórico de registros"><i class="bi bi-archive me-1"></i>${g.totalHistorico ?? 0} histórico</span>
          </div>

          <div class="grp-responsables-list">${respsHtml}</div>
        </div>
        <div class="card-footer d-flex gap-2">
          <button class="btn btn-sm btn-outline-secondary flex-grow-1"
                  data-action="edit" data-id="${g.idGrupo}">
            <i class="bi bi-pencil me-1"></i>Editar
          </button>
          <button class="btn btn-sm btn-outline-primary flex-grow-1"
                  data-action="resp" data-id="${g.idGrupo}">
            <i class="bi bi-people me-1"></i>Responsables
          </button>
        </div>
      </div>
    </div>`;
	}

	function renderSecciones(grupos) {
		const cont = $("grpSections");
		const empty = $("grpEmptyState");
		if (!cont) return;

		if (!grupos || !grupos.length) {
			cont.innerHTML = "";
			empty?.classList.remove("d-none");
			return;
		}
		empty?.classList.add("d-none");

		const secciones = groupBySec(grupos);
		cont.innerHTML = secciones.map(sec => {
			const n = sec.grupos.length;
			const label = `${escapeHtml(sec.cursoNombre)}`;
			const nombreSec = `${escapeHtml(sec.cursoNombre)} — ${escapeHtml(sec.campaniaNombre)}`;
			const cards = sec.grupos.map(g => renderCardGrupo(g)).join("");

			return `
      <div class="grp-seccion mb-4">
        <div class="grp-seccion-header d-flex align-items-center justify-content-between flex-wrap gap-2 mb-3">
          <div class="d-flex align-items-center gap-2 flex-wrap">
            <i class="bi bi-book-fill" style="color:#182C5C;"></i>
            <span class="fw-bold">${label}</span>
            <span class="badge text-bg-secondary">${escapeHtml(sec.campaniaNombre)}</span>
            <span class="badge text-bg-light border text-muted">${n} grupo${n !== 1 ? "s" : ""}</span>
          </div>
          <div class="d-flex gap-2 flex-wrap">
            <button class="btn btn-sm btn-outline-primary"
                    data-rebalanceo="SEGURO"
                    data-idcc="${sec.idCursoCampania}"
                    data-nombre="${escapeHtml(nombreSec)}"
                    title="Solo mueve registros PRE_REGISTRADO sin seguimiento iniciado y sin matrícula">
              <i class="bi bi-arrow-repeat me-1"></i>Rebalanceo seguro
            </button>
            <button class="btn btn-sm btn-outline-danger"
                    data-rebalanceo="FORZADO"
                    data-idcc="${sec.idCursoCampania}"
                    data-nombre="${escapeHtml(nombreSec)}"
                    title="Mueve todos los PRE_REGISTRADO sin matrícula, incluso con seguimiento iniciado">
              <i class="bi bi-shuffle me-1"></i>Rebalanceo forzado
            </button>
          </div>
        </div>
        <div class="row g-3">${cards}</div>
      </div>`;
		}).join("");
	}

	// ====== REBALANCEO ======

	let _pendingForzado = null;

	function pedirConfirmacionForzado(idCursoCampania, nombre) {
		_pendingForzado = { idCursoCampania, nombre };
		const el = $("grpForzadoNombre");
		if (el) el.textContent = nombre;
		bootstrap.Modal.getOrCreateInstance($("grpModalConfirmarForzado"))?.show();
	}

	async function ejecutarRebalanceo(idCursoCampania, tipo) {
		setLoading(true);
		try {
			const resp = await fetchJson("/api/admin/grupos/rebalanceo", {
				method: "POST",
				body: JSON.stringify({ idCursoCampania: Number(idCursoCampania), tipo }),
			});
			const moved = resp?.moved ?? 0;
			const msg = resp?.mensaje || (moved > 0
				? `Se redistribuyeron ${moved} pendiente${moved !== 1 ? "s" : ""} entre grupos con cupo.`
				: "Sin cambios: la distribución ya es óptima o no hay pendientes movibles.");
			showGrupoToast(moved > 0 ? "success" : "info", msg);
			await loadList();
		} catch (e) {
			showGrupoToast("danger", "Error en rebalanceo: " + e.message);
		} finally {
			setLoading(false);
		}
	}

	// ====== MODAL GRUPO ======

	function respRowTemplate(admins, data = {}) {
		const admOpts = admins.map(a =>
			`<option value="${a.idUsuario}" ${data.idUsuario == a.idUsuario ? "selected" : ""}>
        ${escapeHtml(a.nombres)} ${escapeHtml(a.apellidos)}
      </option>`
		).join("");

		return `
    <tr>
      <td>
        <select class="form-select form-select-sm" data-field="idUsuario">
          <option value="">Selecciona…</option>
          ${admOpts}
        </select>
      </td>
      <td>
        <select class="form-select form-select-sm" data-field="rol">
          <option value="PRINCIPAL" ${data.rol === "PRINCIPAL" ? "selected" : ""}>Principal</option>
          <option value="SOPORTE"   ${data.rol === "SOPORTE"   ? "selected" : ""}>Soporte</option>
        </select>
      </td>
      <td>
        <select class="form-select form-select-sm" data-field="activo">
          <option value="1" ${data.activo !== 0 ? "selected" : ""}>Sí</option>
          <option value="0" ${data.activo === 0 ? "selected" : ""}>No</option>
        </select>
      </td>
      <td class="text-center">
        <button type="button" class="btn btn-sm btn-outline-danger" data-action="delResp">
          <i class="bi bi-trash3"></i>
        </button>
      </td>
    </tr>`;
	}

	function readResponsablesFromModal() {
		const rows = $("grpRespTbody")?.querySelectorAll("tr:not(#grpRespEmpty)") || [];
		return [...rows].map(tr => ({
			idUsuario: parseInt(tr.querySelector("[data-field='idUsuario']")?.value),
			rol:       tr.querySelector("[data-field='rol']")?.value,
			activo:    parseInt(tr.querySelector("[data-field='activo']")?.value),
		}));
	}

	function openGrupoModal(grupo = null) {
		const isEdit = !!grupo;
		const title = $("grpModalTitle");
		if (title) title.innerHTML = `<i class="bi bi-people me-2"></i>${isEdit ? "Editar grupo" : "Nuevo grupo"}`;

		$("grp_idGrupo").value = grupo?.idGrupo || "";
		$("grp_codigo").value  = grupo?.codigoGrupo || "";
		$("grp_nombre").value  = grupo?.nombreGrupo || "";
		$("grp_estado").value  = grupo?.estado || "ABIERTO";
		$("grp_capacidad").value = grupo?.capacidadMaxima ?? 45;

		// Campaña
		poblarCampaniasModal();
		if (grupo?.idCampania) {
			$("grp_ccCampania").value = grupo.idCampania;
			poblarCursosModal(grupo.idCampania);
			$("grp_ccCurso").value = grupo.idCursoCampania;
		} else {
			$("grp_ccCurso").innerHTML = `<option value="">Primero selecciona campaña</option>`;
			$("grp_ccCurso").disabled = true;
		}

		// Responsables
		const tbody = $("grpRespTbody");
		tbody.innerHTML = `
      <tr id="grpRespEmpty">
        <td colspan="4" class="text-muted text-center small">Sin responsables asignados.</td>
      </tr>`;

		if (grupo?.responsables?.length) {
			for (const r of grupo.responsables) {
				$("grpRespEmpty")?.remove();
				tbody.insertAdjacentHTML("beforeend", respRowTemplate(state.admins, r));
			}
		}

		$("grpRespAlert")?.classList.add("d-none");
		bootstrap.Modal.getOrCreateInstance($("modalGrupo"))?.show();
	}

	async function guardarGrupo() {
		const idGrupo      = $("grp_idGrupo")?.value || "";
		const idCampania   = $("grp_ccCampania")?.value;
		const idCursoCamp  = $("grp_ccCurso")?.value;
		const codigo       = $("grp_codigo")?.value?.trim();
		const nombre       = $("grp_nombre")?.value?.trim();
		const estado       = $("grp_estado")?.value;
		const capacidad    = parseInt($("grp_capacidad")?.value) || 45;

		if (!idCursoCamp) return showGrupoToast("warning", "Selecciona un curso.");
		if (!codigo)      return showGrupoToast("warning", "El código es obligatorio.");
		if (capacidad < 1) return showGrupoToast("warning", "La capacidad máxima debe ser al menos 1.");

		const body = {
			idCursoCampania: parseInt(idCursoCamp),
			codigoGrupo:     codigo,
			nombreGrupo:     nombre || null,
			estado,
			capacidadMaxima: capacidad,
		};

		// Responsables
		const resps = readResponsablesFromModal();
		const hasPrincipal = resps.some(r => r.rol === "PRINCIPAL" && r.activo === 1);
		if (resps.length && !hasPrincipal) {
			$("grpRespAlert")?.classList.remove("d-none");
			return;
		}
		$("grpRespAlert")?.classList.add("d-none");

		try {
			const url    = idGrupo ? `/api/admin/grupos/${idGrupo}` : "/api/admin/grupos";
			const method = idGrupo ? "PUT" : "POST";
			await fetchJson(url, { method, body: JSON.stringify(body) });

			// Si hay responsables y es edición, guardarlos
			if (idGrupo && resps.length) {
				await fetchJson(`/api/admin/grupos/${idGrupo}/responsables`, {
					method: "PUT",
					body: JSON.stringify({ responsables: resps }),
				});
			}

			bootstrap.Modal.getOrCreateInstance($("modalGrupo"))?.hide();
			showGrupoToast("success", idGrupo ? "Grupo actualizado." : "Grupo creado.");
			await loadList();
		} catch (e) {
			showGrupoToast("danger", e.message || "Error al guardar.");
		}
	}

	async function guardarResponsables(idGrupo) {
		const resps = readResponsablesFromModal();
		const hasPrincipal = resps.some(r => r.rol === "PRINCIPAL" && r.activo === 1);
		if (!hasPrincipal) {
			$("grpRespAlert")?.classList.remove("d-none");
			return;
		}
		$("grpRespAlert")?.classList.add("d-none");
		try {
			await fetchJson(`/api/admin/grupos/${idGrupo}/responsables`, {
				method: "PUT",
				body: JSON.stringify({ responsables: resps }),
			});
			bootstrap.Modal.getOrCreateInstance($("modalGrupo"))?.hide();
			showGrupoToast("success", "Responsables actualizados.");
			await loadList();
		} catch (e) {
			showGrupoToast("danger", e.message || "Error al guardar responsables.");
		}
	}

	// ====== BIND HANDLERS ======

	function bindListHandlers() {
		// Filtros
		$("grpFilterCampania")?.addEventListener("change", renderFiltered);
		$("grpFilterEstado")?.addEventListener("change", renderFiltered);
		$("grpSearchInput")?.addEventListener("input", renderFiltered);
		$("btnGrpRefresh")?.addEventListener("click", loadList);
		$("btnGrpNuevo")?.addEventListener("click", () => openGrupoModal());

		// Event delegation sobre secciones (editar, resp, rebalanceo)
		$("grpSections")?.addEventListener("click", async e => {
			// Rebalanceo
			const reb = e.target.closest("[data-rebalanceo]");
			if (reb) {
				const tipo  = reb.dataset.rebalanceo;
				const idcc  = parseInt(reb.dataset.idcc);
				const nombre = reb.dataset.nombre;
				if (tipo === "FORZADO") pedirConfirmacionForzado(idcc, nombre);
				else ejecutarRebalanceo(idcc, "SEGURO");
				return;
			}

			// Editar grupo
			const editBtn = e.target.closest("[data-action='edit']");
			if (editBtn) {
				const id = parseInt(editBtn.dataset.id);
				const g = state.data.find(x => x.idGrupo === id);
				if (g) openGrupoModal(g);
				return;
			}

			// Asignar responsables (abre modal en modo responsables)
			const respBtn = e.target.closest("[data-action='resp']");
			if (respBtn) {
				const id = parseInt(respBtn.dataset.id);
				const g = state.data.find(x => x.idGrupo === id);
				if (g) {
					openGrupoModal(g);
					// Cambiar título para indicar modo responsables
					const title = $("grpModalTitle");
					if (title) title.innerHTML = `<i class="bi bi-people me-2"></i>Responsables — ${escapeHtml(g.codigoGrupo)}`;
				}
			}
		});

		// Confirmar rebalanceo forzado
		$("grpBtnConfirmarForzado")?.addEventListener("click", () => {
			bootstrap.Modal.getOrCreateInstance($("grpModalConfirmarForzado"))?.hide();
			if (_pendingForzado) {
				ejecutarRebalanceo(_pendingForzado.idCursoCampania, "FORZADO");
				_pendingForzado = null;
			}
		});
	}

	function bindModalHandlers() {
		// Campaña → poblar cursos
		$("grp_ccCampania")?.addEventListener("change", e => {
			const id = e.target.value;
			const sel = $("grp_ccCurso");
			if (!id) {
				sel.innerHTML = `<option value="">Primero selecciona campaña</option>`;
				sel.disabled = true;
				return;
			}
			poblarCursosModal(id);
			sel.disabled = false;
		});

		// Agregar fila de responsable
		$("btnGrpAddResp")?.addEventListener("click", () => {
			const empty = $("grpRespEmpty");
			empty?.remove();
			$("grpRespTbody")?.insertAdjacentHTML("beforeend", respRowTemplate(state.admins));
		});

		// Eliminar fila de responsable (delegado en tbody)
		$("grpRespTbody")?.addEventListener("click", e => {
			const btn = e.target.closest("[data-action='delResp']");
			if (!btn) return;
			btn.closest("tr")?.remove();
			if (!$("grpRespTbody")?.querySelectorAll("tr:not(#grpRespEmpty)").length) {
				$("grpRespTbody")?.insertAdjacentHTML("beforeend", `
          <tr id="grpRespEmpty">
            <td colspan="4" class="text-muted text-center small">Sin responsables asignados.</td>
          </tr>`);
			}
		});

		// Guardar
		$("btnGrpGuardar")?.addEventListener("click", () => {
			const idGrupo = $("grp_idGrupo")?.value;
			if (idGrupo) {
				// En edición: guardamos grupo + responsables juntos
				guardarGrupo();
			} else {
				guardarGrupo();
			}
		});
	}

	// ====== INIT ======
	window.AdminGrupos = (() => {
		let inited = false;

		function init() {
			if (inited) return;
			inited = true;
			loadMetaOnce().then(() => loadList());
			bindListHandlers();
			bindModalHandlers();
		}

		function refresh() {
			loadList();
		}

		return { init, refresh };
	})();
})();
