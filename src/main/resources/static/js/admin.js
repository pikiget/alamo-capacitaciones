(() => {
	// ========================================== STATE ==========================================
	// Registros
	let registrosData = [];
	let registrosFiltrados = [];
	let currentPage = 1;
	const rowsPerPage = 45;

	// Docs (Registros)
	let docsClienteActual = null; // idPersona
	let docsNombreActual = "";
	let tiposDocumentoCache = null;

	// Usuarios
	let usuariosData = [];
	let usuariosFiltrados = [];
	let userPage = 1;
	const userRowsPerPage = 45;

	// Docs (Usuarios)
	let docsPersonaActual = null; // idPersona
	let docsNombrePersonaActual = "";
	let tiposDocumentoCacheUsers = null;

	// Seguimiento/Matricula
	let pendingSeguimientoPayload = null;

	let cargosCache = null;

	// ====== UBIGEO STATE ======
	let ubgDepartamentos = null;
	let ubgProvinciasAll = null;     // para resolver depId por provincia
	let ubgProvinciasDep = new Map();
	let ubgDistritosProv = new Map();

	// ====== TAB STATE + DIRTY FLAGS ======
	let _activeTab = "REG"; // default
	const _dirty = {
		REG: false,
		USR: false,
		REP: false,
		IMP: false,

		DOC: false,   // ✅ NUEVO
		GRP: false,   // ✅ NUEVO: Grupos
		GDOC: false,  // ✅ Gestión documental
		MAT: false,
		EMPR: false, // ✅ Empresas
		SCORM: false,
		COM: false,  // ✅ Comunicaciones
		TAREAS_ALAMO: false,
	};

	// util: saber tab activo
	function getActiveTab() { return _activeTab; }
	function setDirty(tab, on = true) { _dirty[tab] = !!on; }
	function isDirty(tab) { return !!_dirty[tab]; }
	function clearDirty(tab) { _dirty[tab] = false; }

	// util: modal seguimiento abierto?
	function getOpenSeguimientoId() {
		const modalEl = $("modalSeguimiento");
		if (!modalEl) return null;
		const isOpen = modalEl.classList.contains("show"); // bootstrap agrega "show"
		if (!isOpen) return null;
		const id = parseInt($("seg_idRegistro")?.value || "0");
		return id || null;
	}



	// Helpers para CHECKLIST

	// ====== BULK SELECTION STATE ======
	const bulkSelected = new Set(); // guarda idRegistro seleccionados

	function bulkUpdateUI() {
		const bar = $("bulkBar");
		const count = $("bulkCount");
		const allPage = $("chkSelectAllPage");

		const n = bulkSelected.size;

		const count2 = document.getElementById("bulkCount2");
		if (count2) count2.textContent = String(n);

		if (bar) bar.style.display = n > 0 ? "" : "none";
		if (count) count.textContent = `${n} seleccionados`;

		// setea checkbox "select all page" según la página actual
		if (allPage) {
			const pageIds = getCurrentPageRegistroIds();
			const allOnPage = pageIds.length > 0 && pageIds.every(id => bulkSelected.has(String(id)));
			allPage.checked = allOnPage;
			allPage.indeterminate = !allOnPage && pageIds.some(id => bulkSelected.has(String(id)));
		}
	}

	function getCurrentPageRegistroIds() {
		const start = (currentPage - 1) * rowsPerPage;
		const end = start + rowsPerPage;
		const pageData = (registrosFiltrados || []).slice(start, end);
		return pageData.map(r => r?.[0]).filter(Boolean);
	}

	function bulkClear() {
		bulkSelected.clear();
		bulkUpdateUI();
		// refresca checks visibles
		renderTablaRegistros();
	}

	function bulkSelectFiltered() {
		// OJO: selecciona TODOS los filtrados actuales (pueden ser muchos)
		(registrosFiltrados || []).forEach(r => {
			const id = r?.[0];
			if (id) bulkSelected.add(String(id));
		});
		bulkUpdateUI();
		renderTablaRegistros();
	}


	// Fetch ACCION MASIVA CHECKLIST

	async function bulkPost(url, payload) {
		const resp = await fetch(url, {
			method: "POST",
			headers: { "Content-Type": "application/json" },
			body: JSON.stringify(payload)
		});
		if (!resp.ok) {
			const msg = await resp.text().catch(() => "");
			throw new Error(msg || "Error en acción masiva");
		}
		return resp.json().catch(() => ({}));
	}

	function getBulkIds() {
		return Array.from(bulkSelected).map(v => parseInt(v, 10)).filter(n => Number.isFinite(n) && n > 0);
	}



	// PARA estado DOCS
	function badgeDocs(estadoGlobal, docsCompletos) {
		const s = String(estadoGlobal || "").toUpperCase();
		const map = {
			"OK": "text-bg-success",
			"EN_REVISION": "text-bg-primary",
			"FALTA_DOC": "text-bg-warning",
			"RECHAZADO": "text-bg-danger",
			"INCONSISTENTE": "text-bg-dark",
			"VENCIDA": "text-bg-warning" // o "text-bg-secondary" si prefieres más neutro
		};
		const cls = map[s] || "text-bg-secondary";
		const extra = (Number(docsCompletos) === 1) ? " ✓" : "";
		return `<span class="badge ${cls}">${s}${extra}</span>`;
	}

	// ========================================== SSE ==========================================
	let _sse;
	let _sseRetryT = 0;

	function initAdminSse() {
		if (_sse) return;

		const connect = () => {
			try {
				_sse = new EventSource("/api/admin/sse");

				_sse.addEventListener("hello", () => {
					// conectado OK
				});

				const onAny = (ev) => {
					let data = null;
					try { data = JSON.parse(ev.data); } catch { data = ev.data; }

					const tab = getActiveTab();

					// 1) Define qué tabs quedan "dirty" según evento
					switch (ev.type) {
						case "import.staging":
							// normalmente no necesitas refrescar nada todavía
							// marca lo que se verá afectado luego
							setDirty("REG", true);
							setDirty("USR", true);
							setDirty("REP", true);
							break;

						case "import.procesado":
							setDirty("REG", true);
							setDirty("USR", true);
							setDirty("REP", true);
							break;

						case "seguimiento.changed":
							setDirty("REG", true);  // se ve semáforo/etapa/último evento
							// si el modal de seguimiento está abierto, lo refrescamos puntual
							break;

						case "usuario.changed":
							setDirty("USR", true);
							setDirty("REG", true); // porque syncRegistrosFromUsuario depende de datos
							break;

						case "documento.changed":
							setDirty("USR", true); // indicador docs/boleta
							setDirty("REG", true); // si afecta boleta/aportante/estado
							setDirty("DOC", true);
							break;

						case "grupo.changed":
							setDirty("GRP", true);
							setDirty("REG", true); // porque afecta listado registros (id_grupo)
							break;

						case "empresa.changed":
							setDirty("EMPR", true);
							break;
					}

					// 2) Refresca SOLO el tab activo (si está marcado dirty)
					if (isDirty(tab)) scheduleTabRefresh(tab);

					// 3) Extra: si hay modal seguimiento abierto y el evento lo amerita
					if (ev.type === "seguimiento.changed") {
						const openId = getOpenSeguimientoId();
						if (openId) {
							// refresco puntual sin tocar todo el tab
							refrescarSeguimientoModal(openId);
						}
					}

					// 4) Extra opcional: si el SSE trae idRegistro/idUsuario podrías hacer sync fino,
					// pero por ahora lo dejamos simple (refresh del tab activo)
				};

				_sse.addEventListener("import.staging", onAny);
				_sse.addEventListener("import.procesado", onAny);
				_sse.addEventListener("seguimiento.changed", onAny);
				_sse.addEventListener("usuario.changed", onAny);
				_sse.addEventListener("documento.changed", onAny);
				_sse.addEventListener("grupo.changed", onAny);

				_sse.onerror = () => {
					try { _sse.close(); } catch { }
					_sse = null;

					// backoff simple
					window.clearTimeout(_sseRetryT);
					_sseRetryT = window.setTimeout(connect, 2000);
				};
			} catch (e) {
				_sse = null;
				window.clearTimeout(_sseRetryT);
				_sseRetryT = window.setTimeout(connect, 3000);
			}
		};

		connect();
	}

	let _tabRefreshT = 0;
	let _tabRefreshRunning = false;
	let _tabRefreshPending = false;

	function scheduleTabRefresh(tab) {
		window.clearTimeout(_tabRefreshT);
		_tabRefreshT = window.setTimeout(() => runTabRefresh(tab), 250);
	}

	async function runTabRefresh(tab) {
		if (_tabRefreshRunning) { _tabRefreshPending = true; return; }
		_tabRefreshRunning = true;
		_tabRefreshPending = false;

		try {
			if (tab === "REG") {
				if (typeof cargarRegistros === "function") await cargarRegistros();
			} else if (tab === "USR") {
				if (typeof cargarUsuariosResumen === "function") await cargarUsuariosResumen();
			} else if (tab === "REP") {
				if (typeof loadReportMeta === "function") await loadReportMeta();
			} else if (tab === "IMP") {
			} else if (tab === "DOC") {
				window.AdminDocs?.refresh?.();
			} else if (tab === "GRP") {
				window.AdminGrupos?.refresh?.();
			} else if (tab === "GDOC") {
				window.AdminGestionDocumental?.refresh?.();
			} else if (tab === "EMPR") {
				window.AdminEmpresas?.refresh?.();
			} else if (tab === "MAT") {
				window.AdminMatriculas?.refresh?.();
			} else if (tab === "SCORM") {
				window.AdminScorm?.refresh?.();
			} else if (tab === "COM") {
				window.AdminComunicaciones?.refresh?.();
			}

			clearDirty(tab);
		} catch (e) {
			console.warn("Tab refresh error:", e);
		} finally {
			_tabRefreshRunning = false;
			if (_tabRefreshPending) scheduleTabRefresh(getActiveTab());
		}
	}


	// ========================================== HELPERS ==========================================

	const $ = (id) => document.getElementById(id);

	function escapeHtml(str) {
		return String(str ?? "")
			.replaceAll("&", "&amp;")
			.replaceAll("<", "&lt;")
			.replaceAll(">", "&gt;")
			.replaceAll('"', "&quot;")
			.replaceAll("'", "&#039;");
	}
	function escapeAttr(str) {
		return escapeHtml(str).replaceAll("\n", " ").replaceAll("\r", " ");
	}

	function formatDateTime(val) {
		if (!val) return "";
		const s = String(val).replace("T", " ");
		return s.length >= 16 ? s.substring(0, 16) : s;
	}

	async function fetchJson(url, opts = {}) {
		const resp = await fetch(url, {
			headers: { Accept: "application/json", ...(opts.headers || {}) },
			...opts,
		});
		if (!resp.ok) {
			const txt = await resp.text().catch(() => "");
			throw new Error(txt || `HTTP ${resp.status}`);
		}
		return resp.json();
	}

	// FUNCION PARA CARGAR CARGO
	async function asegurarCargos() {
		if (cargosCache) return cargosCache;

		cargosCache = await fetchJson("/api/admin/usuarios/cargos");

		const sel = $("usr_id_cargo");
		if (sel) {
			sel.innerHTML = `<option value="">—</option>` + cargosCache.map(c =>
				`<option value="${c.idCargo}">${escapeHtml(c.descripcion || "")}</option>`
			).join("");
		}

		return cargosCache;
	}

	// FUNCIONAS DE UBIGEO
	async function asegurarUbigeoBase() {
		if (!ubgDepartamentos) {
			ubgDepartamentos = await fetchJson("/api/ubigeo/departamentos");
			poblarSelectDepartamentos(ubgDepartamentos);
		}
		if (!ubgProvinciasAll) {
			ubgProvinciasAll = await fetchJson("/api/ubigeo/provincias"); // trae idDepartamento
		}
	}

	function poblarSelectDepartamentos(deps) {
		const sel = $("usr_id_departamento");
		if (!sel) return;
		sel.innerHTML = `<option value="">—</option>` + deps.map(d =>
			`<option value="${d.idDepartamento}">${escapeHtml(d.nombre)}</option>`
		).join("");
	}

	async function cargarProvinciasPorDepartamento(depId) {
		const selProv = $("usr_id_provincia");
		const selDist = $("usr_id_distrito");
		if (!selProv) return;

		selProv.innerHTML = `<option value="">—</option>`;
		if (selDist) selDist.innerHTML = `<option value="">—</option>`;
		if (!depId) return;

		try {
			let list = ubgProvinciasDep.get(depId);
			if (!list) {
				list = await fetchJson(`/api/ubigeo/departamentos/${depId}/provincias`);
				ubgProvinciasDep.set(depId, list);
			}

			selProv.innerHTML = `<option value="">—</option>` + list.map(p =>
				`<option value="${p.idProvincia}">${escapeHtml(p.nombre || "")}</option>`
			).join("");
		} catch (e) {
			console.error("cargarProvinciasPorDepartamento:", e);
			selProv.innerHTML = `<option value="">(Error cargando)</option>`;
		}
	}

	async function cargarDistritosPorProvincia(provId) {
		const sel = $("usr_id_distrito");
		if (!sel) return;

		sel.innerHTML = `<option value="">—</option>`;
		if (!provId) return;

		try {
			let list = ubgDistritosProv.get(provId);
			if (!list) {
				list = await fetchJson(`/api/ubigeo/provincias/${provId}/distritos`);
				ubgDistritosProv.set(provId, list);
			}

			sel.innerHTML = `<option value="">—</option>` + list.map(d =>
				`<option value="${d.idDistrito}">${escapeHtml(d.nombre || "")}</option>`
			).join("");
		} catch (e) {
			console.error("cargarDistritosPorProvincia:", e);
			sel.innerHTML = `<option value="">(Error cargando)</option>`;
		}
	}

	function show(el, on = true) {
		if (!el) return;
		el.classList.toggle("d-none", !on);
	}

	function toastAlert(msg) {
		alert(msg);
	}

	// ====== Helpers para hacer REACTIVO el panel ======
	function syncRegistrosFromUsuario(updatedUser) {
		if (!updatedUser) return;

		const fullName = `${updatedUser.nombres || ""} ${updatedUser.apellidos || ""}`.trim();
		let changed = false;

		for (const reg of (registrosData || [])) {
			// reg[2]=id_usuario | reg[1]=id_persona | reg[6]=dni
			const match =
				(updatedUser.idUsuario != null && String(reg[2]) === String(updatedUser.idUsuario)) ||
				(updatedUser.idPersona != null && String(reg[1]) === String(updatedUser.idPersona)) ||
				(updatedUser.dni && String(reg[6]) === String(updatedUser.dni));

			if (!match) continue;

			if (fullName && reg[3] !== fullName) { reg[3] = fullName; changed = true; }
			if (updatedUser.correo != null && reg[4] !== updatedUser.correo) { reg[4] = updatedUser.correo; changed = true; }
			if (updatedUser.telefono != null && reg[5] !== updatedUser.telefono) { reg[5] = updatedUser.telefono; changed = true; }
		}

		if (changed) {
			poblarCombosRegistros();
			aplicarFiltrosRegistros();
		}
	}

	function syncEstadoRegistro(idRegistro, nuevoEstado) {
		if (!idRegistro || !nuevoEstado) return;

		let changed = false;
		for (const reg of (registrosData || [])) {
			if (String(reg[0]) === String(idRegistro)) {
				if (reg[7] !== nuevoEstado) { reg[7] = nuevoEstado; changed = true; }
				break;
			}
		}
		if (changed) aplicarFiltrosRegistros();
	}

	function syncSeguimientoRegistro(idRegistro, patch = {}) {
		if (!idRegistro) return;
		let changed = false;

		for (const reg of (registrosData || [])) {
			if (String(reg[0]) !== String(idRegistro)) continue;

			if (patch.semaforo !== undefined && reg[11] !== patch.semaforo) { reg[11] = patch.semaforo; changed = true; }
			if (patch.etapa !== undefined && reg[12] !== patch.etapa) { reg[12] = patch.etapa; changed = true; }
			if (patch.ultimoEventoTipo !== undefined && reg[13] !== patch.ultimoEventoTipo) { reg[13] = patch.ultimoEventoTipo; changed = true; }
			if (patch.ultimoContactoDt !== undefined && reg[14] !== patch.ultimoContactoDt) { reg[14] = patch.ultimoContactoDt; changed = true; }
			if (patch.esAportante !== undefined) {
				reg[17] = patch.esAportante; changed = true;   // guarda boolean o lo que uses

			}
			break;
		}

		if (changed) aplicarFiltrosRegistros();
	}

	// ====== Cosulta existencia de matricula ======

	async function existeMatriculaPorRegistro(idRegistro) {
		const resp = await fetch(`/api/matricula/exists/${idRegistro}`);
		if (!resp.ok) throw new Error("No se pudo validar existencia de matrícula");
		const data = await resp.json();
		return data.exists === true;
	}

	// ====== Abrir modal de matricula ======

	function abrirModalMatricula() {
		$("mat_codigo").value = "";
		$("mat_inicio").value = "";
		$("mat_termino").value = "";
		new bootstrap.Modal($("modalMatricula")).show();
		$("mat_codigo")?.focus();
	}

	// ====== Helpers para filtros REGISTROS ======
	function normalizeStr(v) {
		return String(v ?? "").trim();
	}

	function uniqueSorted(values) {
		return Array.from(new Set(values.filter((v) => v && v.trim()))).sort((a, b) =>
			a.localeCompare(b, "es", { sensitivity: "base" })
		);
	}




	function getRegFilterState() {
		return {
			term: ($("searchInput")?.value || "").toLowerCase().trim(),
			fEstado: ($("regFilterEstado")?.value || "").trim(),
			fCurso: ($("regFilterCurso")?.value || "").trim(),
			fCamp: ($("regFilterCampania")?.value || "").trim(),
			fEtapa: ($("regFilterEtapa")?.value || "").trim(),
			fSem: ($("regFilterSemaforo")?.value || "").trim(),
			fAportante: ($("regFilterAportante")?.value || "").trim(),
			fLinkZoom: ($("regFilterLinkZoom")?.value || "").trim(),
			fIngresoZoom: ($("regFilterIngresoZoom")?.value || "").trim(),
			fCondLlam: ($("regFilterCondicionLlamada")?.value || "").trim(),
			fDocsGlobal: ($("regFilterDocsGlobal")?.value || "").trim(),
			fDocsDet: ($("regFilterDocsDetallado")?.value || "").trim(),
			fDep: ($("regFilterDep")?.value || "").trim(),
			fProv: ($("regFilterProv")?.value || "").trim(),
			fDist: ($("regFilterDist")?.value || "").trim(),
			fDeclara: ($("regFilterDeclaraAportante")?.value || "").trim(),
			fEstBol: ($("regFilterEstadoBoleta")?.value || "").trim(),
			fRevBol: ($("regFilterBoletaRevision")?.value || "").trim(),
			fDpiPrevio: ($("regFilterDpiPrevio")?.value || "").trim(),
			fAnio: ($("regFilterAnio")?.value || "").trim(),
			fFechaDesde: ($("regFilterFechaDesde")?.value || "").trim(),
			fFechaHasta: ($("regFilterFechaHasta")?.value || "").trim(),
			fGrupo: ($("regFilterGrupo")?.value || "").trim(),
			fResponsable: ($("regFilterResponsable")?.value || "").trim(),
		};
	}

	/**
	 * Retorna rows filtradas por un subconjunto de filtros.
	 * options.exclude: Set con ids de filtros a ignorar (ej: "curso", "campania")
	 */
	function getRowsBaseParaCombos(options = {}) {
		const st = getRegFilterState();
		const exclude = options.exclude || new Set();

		return (registrosData || []).filter((reg) => {
			const usuario = (reg[3] || "").toLowerCase();
			const correo = (reg[4] || "").toLowerCase();
			const telefono = (reg[5] || "").toLowerCase();
			const dni = (reg[6] || "").toLowerCase();

			const estado = String(reg[7] || "").trim();
			const curso = String(reg[8] || "").trim();
			const campania = String(reg[9] || "").trim();

			const semaforo = String(reg[11] || "").trim();
			const etapa = String(reg[12] || "").trim();
			const condicionLlamada = String(reg[15] || "").trim();

			const aportanteNorm =
				(reg[17] === true || reg[17] === 1 || String(reg[17]).toUpperCase() === "SI")
					? "SI" : (reg[17] === false || reg[17] === 0 || String(reg[17]).toUpperCase() === "NO") ? "NO" : "";

			const linkZoom = (reg[18] === 1 || reg[18] === true) ? "SI" : (reg[18] === 0 || reg[18] === false) ? "NO" : "";
			const ingresoZoom = (reg[19] === 1 || reg[19] === true) ? "SI" : (reg[19] === 0 || reg[19] === false) ? "NO" : "";

			const declaraRaw = reg[20];
			const declaraNorm =
				(declaraRaw === 1 || declaraRaw === true) ? "SI" :
					(declaraRaw === 0 || declaraRaw === false) ? "NO" : "NULL";

			const estBolRaw = String(reg[21] ?? "").trim().toUpperCase();
			const estBolNorm = estBolRaw ? estBolRaw : "NULL";
			const revBolNorm = String(reg[23] ?? "NO_EXISTE").trim().toUpperCase();

			const docsGlobal = String(reg[31] || "").trim();
			const docsDet = String(reg[30] || "").trim();

			const depId = String(reg[34] || "").trim();
			const provId = String(reg[32] || "").trim();
			const distId = String(reg[36] || "").trim();

			const dpiCount = Number(reg[38] || 0);
			const dpiFlag = (reg[39] === 1 || reg[39] === true || dpiCount > 0);
			const dpiNorm = dpiFlag ? "SI" : "NO";
			const procedencia = String(reg[45] || "INDETERMINADO").trim().toUpperCase();

			// [40] id_campania_raw; [41] id_grupo_raw; [44] grupo_responsables
			const anioFromCamp = String(reg[9] || "").split(" - ").pop().trim();
			const idGrupoRaw = String(reg[41] ?? "").trim();
			const grupoRespRaw = String(reg[44] || "");

			// ===== match search
			const matchQ =
				!st.term ||
				usuario.includes(st.term) ||
				correo.includes(st.term) ||
				telefono.includes(st.term) ||
				dni.includes(st.term) ||
				curso.toLowerCase().includes(st.term) ||
				campania.toLowerCase().includes(st.term);

			// ===== filtros "prioritarios" (si no están excluidos)
			const matchEstado = !st.fEstado || estado === st.fEstado;
			const matchEtapa = !st.fEtapa || etapa === st.fEtapa;
			const matchSem = !st.fSem || semaforo === st.fSem;
			const matchApo = !st.fAportante || aportanteNorm === st.fAportante;

			const matchLinkZoom = !st.fLinkZoom || linkZoom === st.fLinkZoom;
			const matchIngresoZoom = !st.fIngresoZoom || ingresoZoom === st.fIngresoZoom;
			const matchCondLlam = !st.fCondLlam || condicionLlamada === st.fCondLlam;

			const matchDocsGlobal = !st.fDocsGlobal || docsGlobal === st.fDocsGlobal;
			const matchDocsDet = !st.fDocsDet || docsDet === st.fDocsDet;

			const matchDeclara = !st.fDeclara || declaraNorm === st.fDeclara;
			const matchEstBol = !st.fEstBol || estBolNorm === st.fEstBol;

			const matchRevBol = !st.fRevBol || revBolNorm === st.fRevBol;

			const matchDep = !st.fDep || depId === st.fDep;
			const matchProv = !st.fProv || provId === st.fProv;
			const matchDist = !st.fDist || distId === st.fDist;

			const matchDpiPrevio = !st.fDpiPrevio || dpiNorm === st.fDpiPrevio;

			const matchAnio = exclude.has("anio") ? true : (!st.fAnio || anioFromCamp === st.fAnio);

			// ===== filtros "pesados" (curso/campania) opcionalmente excluidos
			const matchCurso = exclude.has("curso") ? true : (!st.fCurso || curso === st.fCurso);
			const matchCamp = exclude.has("campania") ? true : (!st.fCamp || campania === st.fCamp);

			// ===== grupo y responsable (participan en el universo de combos dinámicos)
			const matchGrupo = !st.fGrupo || idGrupoRaw === st.fGrupo;
			const matchResponsable = !st.fResponsable ||
				grupoRespRaw.split("|").some(s => s.split(":")[0].trim() === st.fResponsable);

			return matchQ && matchEstado && matchEtapa && matchSem && matchApo &&
				matchLinkZoom && matchIngresoZoom && matchCondLlam &&
				matchDocsGlobal && matchDocsDet &&
				matchDeclara && matchEstBol && matchRevBol &&
				matchDep && matchProv && matchDist && matchDpiPrevio &&
				matchAnio && matchCurso && matchCamp &&
				matchGrupo && matchResponsable;
		});
	}

	/**
	 * Pobla Curso y Campaña basados en "base filtrada".
	 * - Curso: ignora su propio filtro (para no auto-recortarse)
	 * - Campaña: depende de Curso (y también ignora su propio filtro)
	 */
	function poblarCursoCampaniaDinamico() {
		const selCurso = $("regFilterCurso");
		const selCamp = $("regFilterCampania");
		if (!selCurso || !selCamp) return;

		// Poblar años primero (usa todos los registros, sin depender de curso/campaña)
		poblarAnios();

		const prevCurso = selCurso.value || "";
		const prevCamp = selCamp.value || "";

		// 1) CURSO: ignora SOLO su propio filtro, pero RESPETA campaña seleccionada
		const baseCurso = getRowsBaseParaCombos({ exclude: new Set(["curso"]) });
		const cursos = uniqueSorted(baseCurso.map(r => normalizeStr(r[8])));

		selCurso.innerHTML =
			`<option value="">Curso: Todos</option>` +
			cursos.map(c => `<option value="${escapeHtml(c)}">${escapeHtml(c)}</option>`).join("");

		// reponer o limpiar
		if (prevCurso && cursos.includes(prevCurso)) selCurso.value = prevCurso;
		else selCurso.value = "";

		// 2) CAMPAÑA: ordenada por id_campania (reg[40]) para orden natural (Enero, Febrero…)
		const baseCamp = getRowsBaseParaCombos({ exclude: new Set(["campania"]) });
		// Construir mapa id_campania_raw → texto normalizado, luego ordenar por id numérico
		const campMap = new Map();
		for (const r of baseCamp) {
			const idRaw = Number(r[40] ?? 0);
			const texto = normalizeStr(r[9]);
			if (texto && !campMap.has(idRaw)) campMap.set(idRaw, texto);
		}
		const campanias = [...campMap.entries()]
			.sort((a, b) => a[0] - b[0])
			.map(([, texto]) => texto);

		selCamp.innerHTML =
			`<option value="">Campaña: Todas</option>` +
			campanias.map(c => `<option value="${escapeHtml(c)}">${escapeHtml(c)}</option>`).join("");

		if (prevCamp && campanias.includes(prevCamp)) selCamp.value = prevCamp;
		else selCamp.value = "";
	}


	/** Puebla el select de Ano con los anos unicos de las campanas cargadas. */
	function poblarAnios() {
		const selAnio = $("regFilterAnio");
		if (!selAnio) return;
		const prevAnio = selAnio.value || "";
		const years = [...new Set(
			(registrosData || [])
				.map(r => String(r[9] || "").split(" - ").pop().trim())
				.filter(y => /^\d{4}$/.test(y))
		)].sort();
		selAnio.innerHTML = `<option value="">Año: Todos</option>` +
			years.map(y => `<option value="${escapeHtml(y)}">${escapeHtml(y)}</option>`).join("");
		if (prevAnio && years.includes(prevAnio)) selAnio.value = prevAnio;
	}

	/**
	 * Puebla el select de Grupo con los grupos de la campana seleccionada.
	 * reg[41]=id_grupo_raw, reg[42]=grupo_codigo, reg[43]=grupo_nombre,
	 * reg[44]=grupo_responsables ("id:Nombre|id2:Nombre2").
	 */
	function poblarGruposCampania() {
		const selGrupo = $("regFilterGrupo");
		if (!selGrupo) return;
		const fCamp = ($("regFilterCampania")?.value || "").trim();
		const prevGrupo = selGrupo.value || "";
		if (!fCamp) {
			selGrupo.innerHTML = `<option value="">Grupo: (selecciona campaña)</option>`;
			selGrupo.disabled = true;
			return;
		}
		const grupoMap = new Map();
		for (const r of (registrosData || [])) {
			if (normalizeStr(r[9]) !== fCamp) continue;
			const idGrupo = String(r[41] ?? "").trim();
			if (!idGrupo || idGrupo === "0" || idGrupo === "null") continue;
			if (grupoMap.has(idGrupo)) continue;
			const cod = String(r[42] || "").trim();
			const nom = String(r[43] || "").trim();
			const respRaw = String(r[44] || "").split("|")[0] || "";
			const colonIdx = respRaw.indexOf(":");
			const respNombre = colonIdx >= 0 ? respRaw.substring(colonIdx + 1).trim() : "";
			grupoMap.set(idGrupo, { cod, nom, respNombre });
		}
		if (grupoMap.size === 0) {
			selGrupo.innerHTML = `<option value="">Sin grupos asignados</option>`;
			selGrupo.disabled = true;
			return;
		}
		selGrupo.disabled = false;
		selGrupo.innerHTML = `<option value="">Grupo: Todos</option>` +
			[...grupoMap.entries()]
				.sort((a, b) => Number(a[0]) - Number(b[0]))
				.map(([id, g]) => {
					const label = [g.cod, g.nom, g.respNombre ? `(${g.respNombre})` : ""].filter(Boolean).join(" · ");
					return `<option value="${escapeHtml(id)}">${escapeHtml(label)}</option>`;
				}).join("");
		if (prevGrupo && grupoMap.has(prevGrupo)) selGrupo.value = prevGrupo;
		else selGrupo.value = "";
	}

	/**
	 * Puebla el select de Responsable. reg[44] = "id:Nombre|id2:Nombre2"
	 */
	function poblarResponsables() {
		const selResp = $("regFilterResponsable");
		if (!selResp) return;
		const prevResp = selResp.value || "";
		const respMap = new Map();
		for (const r of (registrosData || [])) {
			const resps = String(r[44] || "").split("|");
			for (const rsp of resps) {
				const ci = rsp.indexOf(":");
				if (ci < 0) continue;
				const id = rsp.substring(0, ci).trim();
				const nom = rsp.substring(ci + 1).trim();
				if (id && nom && !respMap.has(id)) respMap.set(id, nom);
			}
		}
		selResp.innerHTML = `<option value="">Responsable: Todos</option>` +
			[...respMap.entries()]
				.sort((a, b) => a[1].localeCompare(b[1], "es", { sensitivity: "base" }))
				.map(([id, nom]) => `<option value="${escapeHtml(id)}">${escapeHtml(nom)}</option>`).join("");
		if (prevResp && respMap.has(prevResp)) selResp.value = prevResp;
	}
	function poblarCombosRegistros() {
		const selCurso = $("regFilterCurso");
		const selCamp = $("regFilterCampania");
		const selEtapa = $("regFilterEtapa");
		const selCond = $("regFilterCondicionLlamada"); // nuevo

		const selDocsDet = $("regFilterDocsDetallado"); // opcional

		const selDep = $("regFilterDep");
		const selProv = $("regFilterProv");
		const selDist = $("regFilterDist");

		if (!selCurso || !selCamp) return;

		// reg[8]=curso, reg[9]=campania, reg[12]=etapa

		const cursos = uniqueSorted((registrosData || []).map((r) => normalizeStr(r[8])));
		const campanias = uniqueSorted((registrosData || []).map((r) => normalizeStr(r[9])));

		const etapas = uniqueSorted((registrosData || []).map((r) => normalizeStr(r[12])));
		const condiciones = uniqueSorted((registrosData || []).map((r) => normalizeStr(r[15])));

		const docsDetallados = uniqueSorted((registrosData || []).map((r) => normalizeStr(r[30])));
		const prevDocsDet = selDocsDet ? selDocsDet.value : "";

		// preservar selección actual (si existe)
		const prevCurso = selCurso.value;
		const prevCamp = selCamp.value;
		const prevEtapa = selEtapa ? selEtapa.value : "";
		const prevCond = selCond ? selCond.value : "";


		if (selEtapa) {
			selEtapa.innerHTML =
				`<option value="">Etapa: Todas</option>` +
				etapas.map((e) => `<option value="${escapeHtml(e)}">${escapeHtml(e)}</option>`).join("");
		}

		if (selCond) {
			selCond.innerHTML =
				`<option value="">Condición llamada: Todas</option>` +
				condiciones.map((x) => `<option value="${escapeHtml(x)}">${escapeHtml(x)}</option>`).join("");
			if (prevCond) selCond.value = prevCond;
		}

		if (selDocsDet) {
			selDocsDet.innerHTML =
				`<option value="">Detalle: Todos</option>` +
				docsDetallados.map((x) => `<option value="${escapeHtml(x)}">${escapeHtml(x)}</option>`).join("");
			if (prevDocsDet) selDocsDet.value = prevDocsDet;
		}

		// re-seleccionar si aún existe
		if (prevCurso) selCurso.value = prevCurso;
		if (prevCamp) selCamp.value = prevCamp;
		if (selEtapa && prevEtapa) selEtapa.value = prevEtapa;

		poblarResponsables(); // actualiza dropdown de responsables

		// =========================
		// ✅ UBIGEO: poblar dep/prov/dist desde registrosData
		// =========================
		if (selDep && selProv && selDist) {
			const prevDep = selDep.value || "";
			const prevProv = selProv.value || "";
			const prevDist = selDist.value || "";

			// rows actuales
			const rows = (registrosData || []);

			// armar listas con IDs + nombres
			const deps = [];
			const provs = [];
			const dists = [];

			for (const r of rows) {
				const depId = Number(r[34] || 0);
				const depNom = normalizeStr(r[35]);
				const provId = Number(r[32] || 0);
				const provNom = normalizeStr(r[33]);
				const distId = Number(r[36] || 0);
				const distNom = normalizeStr(r[37]);

				if (depId && depNom) deps.push(`${depId}||${depNom}`);
				if (provId && provNom) provs.push(`${provId}||${provNom}||${depId}`);
				if (distId && distNom) dists.push(`${distId}||${distNom}||${provId}`);
			}

			function uniqueByKey(list, keyFn) {
				const map = new Map();
				for (const x of list) {
					const k = keyFn(x);
					if (!map.has(k)) map.set(k, x);
				}
				return Array.from(map.values());
			}

			const depsU = uniqueByKey(deps, x => x.split("||")[0])
				.map(x => {
					const [id, nom] = x.split("||");
					return { id, nom };
				})
				.sort((a, b) => a.nom.localeCompare(b.nom, "es", { sensitivity: "base" }));

			const provsU = uniqueByKey(provs, x => x.split("||")[0])
				.map(x => {
					const [id, nom, depId] = x.split("||");
					return { id, nom, depId };
				})
				.sort((a, b) => a.nom.localeCompare(b.nom, "es", { sensitivity: "base" }));

			const distsU = uniqueByKey(dists, x => x.split("||")[0])
				.map(x => {
					const [id, nom, provId] = x.split("||");
					return { id, nom, provId };
				})
				.sort((a, b) => a.nom.localeCompare(b.nom, "es", { sensitivity: "base" }));

			// deps
			selDep.innerHTML =
				`<option value="">Departamento: Todos</option>` +
				depsU.map(d => `<option value="${escapeHtml(d.id)}">${escapeHtml(d.nom)}</option>`).join("");

			// helper: provs por dep
			const renderProvs = (depIdSel) => {
				const list = !depIdSel ? provsU : provsU.filter(p => String(p.depId) === String(depIdSel));
				selProv.innerHTML =
					`<option value="">Provincia: Todas</option>` +
					list.map(p => `<option value="${escapeHtml(p.id)}">${escapeHtml(p.nom)}</option>`).join("");

				// si la prov previa ya no existe en el subset -> se limpia
				if (prevProv && list.some(p => String(p.id) === String(prevProv))) selProv.value = prevProv;
				else selProv.value = "";
			};

			// helper: dists por prov
			const renderDists = (provIdSel) => {
				const list = !provIdSel ? distsU : distsU.filter(d => String(d.provId) === String(provIdSel));
				selDist.innerHTML =
					`<option value="">Distrito: Todos</option>` +
					list.map(d => `<option value="${escapeHtml(d.id)}">${escapeHtml(d.nom)}</option>`).join("");

				if (prevDist && list.some(d => String(d.id) === String(prevDist))) selDist.value = prevDist;
				else selDist.value = "";
			};

			// restaurar dep, luego cascada
			if (prevDep && depsU.some(d => String(d.id) === String(prevDep))) selDep.value = prevDep;
			else selDep.value = "";

			renderProvs(selDep.value || "");
			// si había prov previa, renderProvs ya la repone; si no, quedará "" y renderDists mostrará todos
			renderDists(selProv.value || "");
		}

	}


	function updateRegActiveChips() {
		const chips = $("regActiveChips");
		if (!chips) return;

		const items = [
			{ id: "regFilterEstado", label: "Estado" },
			{ id: "regFilterEtapa", label: "Etapa" },
			{ id: "regFilterAportante", label: "Aportante" },
			{ id: "regFilterSemaforo", label: "Semáforo" },
			{ id: "regFilterCurso", label: "Curso" },
			{ id: "regFilterCampania", label: "Campaña" },
			{ id: "regFilterLinkZoom", label: "Link Zoom" },
			{ id: "regFilterIngresoZoom", label: "Ingreso Zoom" },
			{ id: "regFilterCondicionLlamada", label: "Cond. llamada" },
			{ id: "regFilterDocsGlobal", label: "Docs" },
			{ id: "regFilterDocsDetallado", label: "Docs det." },
			{ id: "regFilterDep", label: "Dep" },
			{ id: "regFilterProv", label: "Prov" },
			{ id: "regFilterDist", label: "Dist" },
			{ id: "regFilterDeclaraAportante", label: "Declaró" },
			{ id: "regFilterEstadoBoleta", label: "Boleta" },
			{ id: "regFilterBoletaRevision", label: "Rev. boleta" },
			{ id: "regFilterDpiPrevio", label: "DPI previo" },
			{ id: "regFilterAnio", label: "Año" },
			{ id: "regFilterGrupo", label: "Grupo" },
			{ id: "regFilterResponsable", label: "Responsable" },
			{ id: "regFilterProcedencia", label: "Procedencia" },
		];

		chips.innerHTML = "";

		for (const it of items) {
			const el = $(it.id);
			if (!el) continue;
			const val = (el.value || "").trim();
			if (!val) continue;

			const text = el.options?.[el.selectedIndex]?.textContent || val;

			const node = document.createElement("div");
			node.className = "chip";
			node.innerHTML = `
	      <span><b>${it.label}:</b> ${escapeHtml(text)}</span>
	      <button type="button" aria-label="Quitar">✕</button>
	    `;

			node.querySelector("button").addEventListener("click", () => {
				el.value = "";
				aplicarFiltrosRegistros();
			});

			chips.appendChild(node);
		}

		// Chips para inputs de fecha (type="date")
		const dateItems = [
			{ id: "regFilterFechaDesde", label: "Fecha desde" },
			{ id: "regFilterFechaHasta", label: "Fecha hasta" },
		];
		for (const it of dateItems) {
			const el = $(it.id);
			if (!el) continue;
			const val = (el.value || "").trim();
			if (!val) continue;

			const node = document.createElement("div");
			node.className = "chip";
			node.innerHTML = `
	      <span><b>${it.label}:</b> ${escapeHtml(val)}</span>
	      <button type="button" aria-label="Quitar">✕</button>
	    `;

			node.querySelector("button").addEventListener("click", () => {
				el.value = "";
				aplicarFiltrosRegistros();
				updateRegActiveChips();
			});

			chips.appendChild(node);
		}
	}

	// ====== RENDER PARA SEMAFORO, ACTUALMENTE EN DESUSO ======
	function renderSemaforoBadge(semaforo) {
		const s = String(semaforo || "").toUpperCase();
		if (s === "ROJO") return `<span class="badge bg-danger">ROJO</span>`;
		if (s === "AMARILLO") return `<span class="badge bg-warning text-dark">AMARILLO</span>`;
		if (s === "VERDE") return `<span class="badge bg-success">VERDE</span>`;
		return `<span class="badge bg-secondary">—</span>`;
	}

	function buildSeguimientoCell(reg) {
		const semaforo = reg?.[11];
		const etapa = reg?.[12];
		const ultimoEvento = reg?.[13];
		const ultimoContacto = reg?.[14];
		const fecha = ultimoContacto ? formatDateTime(ultimoContacto) : "";

		return `
			<div class="d-flex flex-column align-items-center text-center">
				<div class="d-flex justify-content-center align-items-center gap-2 flex-wrap">
					<span class="badge bg-light text-dark">${escapeHtml(etapa || "—")}</span>
				</div>
				<div class="small text-muted mt-1">
					${escapeHtml(ultimoEvento || "—")}
					${fecha ? ` · ${escapeHtml(fecha)}` : ""}
				</div>
			</div>
		`;
	}

	function badgeProcedencia(v) {
		const val = String(v || "INDETERMINADO").trim().toUpperCase();
		const map = {
			FB: ["#1877F2", "#fff", "FB"],
			IG: ["#E1306C", "#fff", "IG"],
			WHATSAPP: ["#25D366", "#fff", "WS"],
			BASE_EXCON: ["#0d6efd", "#fff", "EXCON"],
			SINDICATO: ["#ffc107", "#000", "SINDIC."],
			PLATAFORMA: ["#6f42c1", "#fff", "PLATAFORMA"],
			INDETERMINADO: ["#dee2e6", "#6c757d", "—"],
		};
		const [bg, color, label] = map[val] || ["#dee2e6", "#6c757d", val];
		return `<span class="badge" style="background:${bg};color:${color};">${escapeHtml(label)}</span>`;
	}


	// ========================================== Helpers para EVENTOS ==========================================

	function badgeCategoria(cat) {
		const c = String(cat || "SISTEMA").toUpperCase();
		const map = {
			CONTACTO: "bg-primary",
			PROCESO: "bg-info text-dark",
			DOCUMENTO: "bg-secondary",
			ZOOM: "bg-dark",
			ASISTENCIA: "bg-success",
			ACADEMICO: "bg-warning text-dark",
			SISTEMA: "bg-light text-dark",
		};
		const cls = map[c] || "bg-light text-dark";
		return `<span class="badge ${cls}">${escapeHtml(c)}</span>`;
	}

	function badgeResultado(res) {
		const r = String(res || "N_A").toUpperCase();
		const map = {
			ENVIADO: "bg-primary",
			RESPONDIO: "bg-success",
			NO_RESPONDIO: "bg-secondary",
			FALLO: "bg-danger",
			CONFIRMADO: "bg-success",
			N_A: "bg-light text-dark",
		};
		const cls = map[r] || "bg-light text-dark";
		return `<span class="badge ${cls}">${escapeHtml(r.replaceAll("_", " "))}</span>`;
	}

	function iconCanal(canal) {
		const c = String(canal || "").toUpperCase();
		const map = {
			WSP: "bi-whatsapp",
			SMS: "bi-chat-dots",
			CORREO: "bi-envelope",
			LLAMADA: "bi-telephone",
			PRESENCIAL: "bi-people",
			SISTEMA: "bi-cpu",
			OTRO: "bi-asterisk",
		};
		return map[c] || "bi-dot";
	}

	function renderEventosHtml(list) {
		if (!Array.isArray(list) || list.length === 0) {
			return `<p class="text-muted mb-0">Aún no hay eventos registrados.</p>`;
		}

		return list
			.map((ev) => {
				const fecha = formatDateTime(ev.fechaEvento);
				const cat = badgeCategoria(ev.categoria);
				const res = badgeResultado(ev.resultado);
				const canal = String(ev.canal || "SISTEMA").toUpperCase();
				const dir = String(ev.direccion || "N_A").toUpperCase().replace("N_A", "N/A");

				const adminLabel = ev.adminUsername || ev.adminNombre;
				const admin = adminLabel ? `<div class="small text-muted">Por: ${escapeHtml(adminLabel)}</div>` : "";

				const detalle = ev.detalle ? `<div class="small mt-1">${escapeHtml(ev.detalle)}</div>` : "";

				return `
					<div class="border rounded p-2 mb-2">
						<div class="d-flex justify-content-between align-items-start gap-2">
							<div>
								<div class="fw-semibold">${escapeHtml(ev.tipoEvento || "EVENTO")}</div>
								<div class="small text-muted">
									<i class="bi ${iconCanal(canal)} me-1"></i>${escapeHtml(canal)} · ${escapeHtml(dir)} · ${fecha || ""}
								</div>
								${admin}
								${detalle}
							</div>
							<div class="d-flex flex-column gap-1 align-items-end">
								${cat}
								${res}
							</div>
						</div>
					</div>
				`;
			})
			.join("");
	}

	async function cargarEventosSeguimiento(idRegistro) {
		const cont = $("seg_eventos");
		if (!cont || !idRegistro) return;

		cont.innerHTML = `
			<div class="d-flex flex-column align-items-center py-2">
				<div class="spinner-border spinner-border-sm mb-2" role="status"></div>
				<small class="text-muted">Cargando historial...</small>
			</div>
		`;

		try {
			const list = await fetchJson(`/api/seguimiento/${idRegistro}/eventos`);
			cont.innerHTML = renderEventosHtml(list);
			cont.scrollIntoView({ block: "nearest" });
		} catch (err) {
			console.error("Error cargando eventos:", err);
			cont.innerHTML = `<p class="text-danger mb-0">No se pudieron cargar los eventos.</p>`;
		}
	}

	// ====================================== NAV (SIDEBAR) ==========================================

	function setActiveTab(tab) {
		const contReg = $("contenedorRegistros");
		const contUsr = $("contenedorUsuarios");
		const contRep = $("contenedorReportes");  // Agregado el contenedor de reportes
		const contImp = $("contenedorImport");
		const contAsi = $("contenedorAsistencia");	// Contenedor para asistencia
		const contDocs = $("contenedorDocs");
		const contGrp = $("contenedorGrupos");
		const contDsh = $("contenedorDash");
		const contCert = $("contenedorCertificacion");
		const contGDoc = $("contenedorGestionDocumental");
		const contMat = $("contenedorMatriculas");
		const contEmpr = $("contenedorEmpresas");
		const contScorm = $("contenedorScorm");
		const contCom   = $("contenedorComunicaciones");
		const contTareasAlamo = $("contenedorTareasAlamo");

		const btnReg = $("btnRegistros");
		const btnUsr = $("btnUsuarios");
		const btnRep = $("btnReportes");  // Botón para "Reportes"
		const btnImp = $("btnImport");
		const btnAsi = $("btnAsistencia"); // Boton Asistencia
		const btnDocs = $("btnDocs");
		const btnGrp = $("btnGrupos");
		const btnDsh = $("btnDash");
		const btnCert = $("btnCertificacion");
		const btnGDoc = $("btnGestionDocumental");
		const btnMat = $("btnMatriculas");
		const btnEmpr = $("btnEmpresas");
		const btnScorm = $("btnScorm");
		const btnCom   = $("btnComunicaciones");
		const btnTareasAlamo = $("btnTareasAlamo");

		const btnRegM = $("btnRegistrosMobile");
		const btnUsrM = $("btnUsuariosMobile");
		const btnRepM = $("btnReportesMobile");
		const btnImpM = $("btnImportMobile");
		const btnAsiM = $("btnAsistenciaMobile"); // Moviles
		const btnDocsM = $("btnDocsMobile");
		const btnGrpM = $("btnGruposMobile");
		const btnDshM = $("btnDashMobile");
		const btnCertM = $("btnCertificacionMobile");
		const btnGDocM = $("btnGestionDocumentalMobile");
		const btnMatM = $("btnMatriculasMobile");
		const btnEmprM = $("btnEmpresasMobile");
		const btnScormM = $("btnScormMobile");
		const btnComM   = $("btnComunicacionesMobile");
		const btnTareasAlamoM = $("btnTareasAlamoMobile");

		if (!contReg || !contUsr || !contRep || !contImp || !contAsi || !contDocs || !contGrp || !contDsh || !contCert || !contGDoc || !contMat) return;

		const isReg = tab === "REG";
		const isUsr = tab === "USR";
		const isRep = tab === "REP";  // Determinar si es el tab de reportes
		const isImp = tab === "IMP";
		const isAsi = tab === "ASI";  // Asistencia
		const isDocs = tab === "DOC";
		const isGrp = tab === "GRP";
		const isDsh = tab === "DSH";
		const isCert = tab === "CERT";
		const isGDoc = tab === "GDOC";
		const isMat = tab === "MAT";
		const isEmpr = tab === "EMPR";
		const isScorm = tab === "SCORM";
		const isCom   = tab === "COM";
		const isTareasAlamo = tab === "TAREAS_ALAMO";

		show(contReg, isReg);
		show(contUsr, isUsr);
		show(contRep, isRep);  // Mostrar el contenedor de reportes
		show(contImp, isImp);
		show(contAsi, isAsi);
		show(contDocs, isDocs);
		show(contGrp, isGrp);
		show(contDsh, isDsh);
		show(contCert, isCert);
		show(contGDoc, isGDoc);
		show(contMat, isMat);
		show(contEmpr, isEmpr);
		show(contScorm, isScorm);
		show(contCom,   isCom);
		show(contTareasAlamo, isTareasAlamo);

		const setActive = (el, on) => el && el.classList.toggle("admin-navitem--active", !!on);

		setActive(btnReg, isReg);
		setActive(btnUsr, isUsr);
		setActive(btnRep, isRep);  // Activar el botón de "Reportes"
		setActive(btnImp, isImp);
		setActive(btnAsi, isAsi);
		setActive(btnDocs, isDocs);
		setActive(btnGrp, isGrp);
		setActive(btnDsh, isDsh);
		setActive(btnCert, isCert);
		setActive(btnGDoc, isGDoc);
		setActive(btnMat, isMat);
		setActive(btnEmpr, isEmpr);
		setActive(btnScorm, isScorm);

		setActive(btnRegM, isReg);
		setActive(btnUsrM, isUsr);
		setActive(btnRepM, isRep);  // Activar el botón móvil de "Reportes"
		setActive(btnImpM, isImp);
		setActive(btnAsiM, isAsi);
		setActive(btnDocsM, isDocs);
		setActive(btnGrpM, isGrp);
		setActive(btnDshM, isDsh);
		setActive(btnCertM, isCert);
		setActive(btnGDocM, isGDoc);
		setActive(btnMatM, isMat);
		setActive(btnEmprM, isEmpr);
		setActive(btnScormM, isScorm);
		setActive(btnCom,    isCom);
		setActive(btnComM,   isCom);
		setActive(btnTareasAlamo,  isTareasAlamo);
		setActive(btnTareasAlamoM, isTareasAlamo);

		if (isRep) {
			// Solo carga si aún no cargaste o si está dirty
			if (isDirty("REP")) scheduleTabRefresh("REP");
		}

		// ✅ Si el tab es "IMP", inicializa import (una sola vez)
		if (isImp) {
			window.AdminImport?.init?.();
		}

		_activeTab = tab;

		// Si entro a un tab que estaba pendiente, refresca automáticamente
		if (isDirty(tab)) {
			scheduleTabRefresh(tab);
		}

		if (isDocs) {
			window.AdminDocs?.init?.();      // init una sola vez
			if (isDirty("DOC")) scheduleTabRefresh("DOC");
		}

		if (isGrp) {
			window.AdminGrupos?.init?.();   // init una sola vez
			if (isDirty("GRP")) scheduleTabRefresh("GRP");
		}

		if (isGDoc) {
			window.AdminGestionDocumental?.init?.();   // init una sola vez
			if (isDirty("GDOC")) scheduleTabRefresh("GDOC");
		}

		if (isMat) {
			window.AdminMatriculas?.init?.();
			if (isDirty("MAT")) scheduleTabRefresh("MAT");
		}

		if (isEmpr) {
			window.AdminEmpresas?.init?.();
			if (isDirty("EMPR")) scheduleTabRefresh("EMPR");
		}

		if (isScorm) {
			window.AdminScorm?.init?.();
			if (isDirty("SCORM")) scheduleTabRefresh("SCORM");
		}

		if (isCom) {
			window.AdminComunicaciones?.init?.();
			if (isDirty("COM")) scheduleTabRefresh("COM");
		}

		if (isTareasAlamo) {
			window.AdminTareasAlamo?.init?.();
		}

	}

	// ========================================== REGISTROS ==========================================
	async function cargarRegistros() {
		const loader = $("loader");
		show(loader, true);

		try {
			const data = await fetchJson("/api/registro/clientes");
			registrosData = Array.isArray(data) ? data : [];

			poblarCombosRegistros();         // para etapa/condición/docsdet/ubigeo
			poblarCursoCampaniaDinamico();   // ✅ para curso/campaña dinámicos
			currentPage = 1;
			aplicarFiltrosRegistros();

		} catch (err) {
			console.error("Error cargando registros:", err);
			const emptyState = $("emptyState");
			if (emptyState) {
				emptyState.textContent = "Ocurrió un error al cargar los registros.";
				show(emptyState, true);
			}
		} finally {
			show(loader, false);
		}
	}

	function getBadgeEstadoRegistro(estado) {
		if (!estado) return '<span class="badge bg-secondary badge-estado">SIN ESTADO</span>';

		let clase = "bg-secondary";
		let texto = estado;

		switch (estado) {
			case "PRE_REGISTRADO":
				clase = "bg-warning text-dark";
				texto = "PRE-REGISTRADO";
				break;
			case "APROBADO":
				clase = "bg-success";
				texto = "APROBADO";
				break;
			case "RECHAZADO":
				clase = "bg-danger";
				texto = "RECHAZADO";
				break;
		}

		return `<span class="badge ${clase} badge-estado">${escapeHtml(texto)}</span>`;
	}

	/**
	 * Filtro combinado: búsqueda + estado + curso + campaña + etapa + semáforo
	 */
	function aplicarFiltrosRegistros() {
		const term = ($("searchInput")?.value || "").toLowerCase().trim();
		const fEstado = ($("regFilterEstado")?.value || "").trim();
		const fCurso = ($("regFilterCurso")?.value || "").trim();
		const fCamp = ($("regFilterCampania")?.value || "").trim();
		const fEtapa = ($("regFilterEtapa")?.value || "").trim();
		const fSem = ($("regFilterSemaforo")?.value || "").trim();
		const fAportante = ($("regFilterAportante")?.value || "").trim(); // Nuevo filtro
		const fLinkZoom = ($("regFilterLinkZoom")?.value || "").trim();       // nuevo
		const fIngresoZoom = ($("regFilterIngresoZoom")?.value || "").trim(); // nuevo
		const fCondLlam = ($("regFilterCondicionLlamada")?.value || "").trim();// nuevo
		const fDocsGlobal = ($("regFilterDocsGlobal")?.value || "").trim();
		const fDocsDet = ($("regFilterDocsDetallado")?.value || "").trim(); // opcional
		const fDep = ($("regFilterDep")?.value || "").trim();
		const fProv = ($("regFilterProv")?.value || "").trim();
		const fDist = ($("regFilterDist")?.value || "").trim();
		const fDeclara = ($("regFilterDeclaraAportante")?.value || "").trim();
		const fEstBol = ($("regFilterEstadoBoleta")?.value || "").trim();
		const fRevBol = ($("regFilterBoletaRevision")?.value || "").trim();
		const fDpiPrevio = ($("regFilterDpiPrevio")?.value || "").trim();
		const fAnio = ($("regFilterAnio")?.value || "").trim();
		const fFechaDesde = ($("regFilterFechaDesde")?.value || "").trim();
		const fFechaHasta = ($("regFilterFechaHasta")?.value || "").trim();
		const fGrupo = ($("regFilterGrupo")?.value || "").trim();
		const fResponsable = ($("regFilterResponsable")?.value || "").trim();
		const fProcedencia = ($("regFilterProcedencia")?.value || "").trim();

		registrosFiltrados = (registrosData || []).filter((reg) => {
			const usuario = (reg[3] || "").toLowerCase();
			const correo = (reg[4] || "").toLowerCase();
			const telefono = (reg[5] || "").toLowerCase();
			const dni = (reg[6] || "").toLowerCase();

			const estado = String(reg[7] || "").trim();
			const curso = String(reg[8] || "").trim();
			const campania = String(reg[9] || "").trim();

			const semaforo = String(reg[11] || "").trim();
			const etapa = String(reg[12] || "").trim();

			const condicionLlamada = String(reg[15] || "").trim();

			const aportanteNorm =
				(reg[17] === true || reg[17] === 1 || String(reg[17]).toUpperCase() === "SI")
					? "SI" : (reg[17] === false || reg[17] === 0 || String(reg[17]).toUpperCase() === "NO") ? "NO" : "";

			// estos llegan como 0/1 (tinyint) o null por LEFT JOIN
			const linkZoom = (reg[18] === 1 || reg[18] === true) ? "SI" : (reg[18] === 0 || reg[18] === false) ? "NO" : "";
			const ingresoZoom = (reg[19] === 1 || reg[19] === true) ? "SI" : (reg[19] === 0 || reg[19] === false) ? "NO" : "";

			// [20] declara_aportante (tinyint o null)
			const declaraRaw = reg[20]; // 1/0/null
			const declaraNorm =
				(declaraRaw === 1 || declaraRaw === true) ? "SI" :
					(declaraRaw === 0 || declaraRaw === false) ? "NO" : "NULL";

			// [21] estado_boleta (string o null/empty)
			const estBolRaw = String(reg[21] ?? "").trim().toUpperCase();
			const estBolNorm = estBolRaw ? estBolRaw : "NULL"; // NULL = sin definir

			// [23] boleta_revision (APROBADO/RECHAZADO/SUBIDO/NO_EXISTE)
			const revBolNorm = String(reg[23] ?? "NO_EXISTE").trim().toUpperCase();

			const docsGlobal = String(reg[31] || "").trim();      // OK/EN_REVISION/...
			const docsDet = String(reg[30] || "").trim();         // FALTA_DNI/...

			const depId = String(reg[34] || "").trim();   // id_departamento
			const provId = String(reg[32] || "").trim();  // id_provincia
			const distId = String(reg[36] || "").trim();  // id_distrito

			const dpiCount = Number(reg[38] || 0);
			const dpiFlag = (reg[39] === 1 || reg[39] === true || dpiCount > 0);
			const dpiNorm = dpiFlag ? "SI" : "NO";

			// [40] id_campania_raw; [41] id_grupo_raw; [44] grupo_responsables; [45] procedencia
			const anioFromCamp = String(reg[9] || "").split(" - ").pop().trim();
			const fechaRegistro = String(reg[10] || "").substring(0, 10);
			const idGrupoRaw = String(reg[41] ?? "").trim();
			const grupoRespRaw = String(reg[44] || "");
			const procedencia = String(reg[45] || "INDETERMINADO").trim().toUpperCase();

			const matchQ =
				!term ||
				usuario.includes(term) ||
				correo.includes(term) ||
				telefono.includes(term) ||
				dni.includes(term) ||
				curso.toLowerCase().includes(term) ||
				campania.toLowerCase().includes(term);

			const matchEstado = !fEstado || estado === fEstado;
			const matchCurso = !fCurso || curso === fCurso;
			const matchCamp = !fCamp || campania === fCamp;
			const matchEtapa = !fEtapa || etapa === fEtapa;
			const matchSem = !fSem || semaforo === fSem;
			const matchAportante = !fAportante || aportanteNorm === fAportante; // Condición de filtro para aportante
			const matchLinkZoom = !fLinkZoom || linkZoom === fLinkZoom;
			const matchIngresoZoom = !fIngresoZoom || ingresoZoom === fIngresoZoom;
			const matchCondLlam = !fCondLlam || condicionLlamada === fCondLlam;

			const matchDocsGlobal = !fDocsGlobal || docsGlobal === fDocsGlobal;
			const matchDocsDet = !fDocsDet || docsDet === fDocsDet;

			const matchDep = !fDep || depId === fDep;
			const matchProv = !fProv || provId === fProv;
			const matchDist = !fDist || distId === fDist;

			const matchDeclara = !fDeclara || declaraNorm === fDeclara;

			const matchEstBol = !fEstBol || estBolNorm === fEstBol;

			const matchRevBol = !fRevBol || revBolNorm === fRevBol;

			const matchDpiPrevio = !fDpiPrevio || dpiNorm === fDpiPrevio;

			const matchAnio = !fAnio || anioFromCamp === fAnio;
			const matchFechaDesde = !fFechaDesde || fechaRegistro >= fFechaDesde;
			const matchFechaHasta = !fFechaHasta || fechaRegistro <= fFechaHasta;
			const matchGrupo = !fGrupo || idGrupoRaw === fGrupo;
			const matchResponsable = !fResponsable ||
				grupoRespRaw.split("|").some(s => s.split(":")[0].trim() === fResponsable);
			const matchProcedencia = !fProcedencia || procedencia === fProcedencia;

			return matchQ && matchEstado && matchCurso && matchCamp && matchEtapa && matchSem && matchAportante
				&& matchLinkZoom && matchIngresoZoom && matchCondLlam && matchDocsGlobal && matchDocsDet
				&& matchDeclara && matchEstBol && matchRevBol && matchDep && matchProv && matchDist && matchDpiPrevio
				&& matchAnio && matchFechaDesde && matchFechaHasta && matchGrupo && matchResponsable && matchProcedencia;
		});

		currentPage = 1;
		renderTablaRegistros();

		updateRegActiveChips();
	}

	function limpiarFiltrosRegistros() {
		const s = $("searchInput");
		const e = $("regFilterEstado");
		const c = $("regFilterCurso");
		const ca = $("regFilterCampania");
		const et = $("regFilterEtapa");
		const se = $("regFilterSemaforo");
		const ap = $("regFilterAportante");
		const lz = $("regFilterLinkZoom");
		const iz = $("regFilterIngresoZoom");
		const cl = $("regFilterCondicionLlamada");
		const dg = $("regFilterDocsGlobal");
		const dd = $("regFilterDocsDetallado");
		const dp = $("regFilterDpiPrevio");

		$("regFilterDep") && ($("regFilterDep").value = "");
		$("regFilterProv") && ($("regFilterProv").value = "");
		$("regFilterDist") && ($("regFilterDist").value = "");
		$("regFilterDeclaraAportante") && ($("regFilterDeclaraAportante").value = "");
		$("regFilterEstadoBoleta") && ($("regFilterEstadoBoleta").value = "");
		$("regFilterBoletaRevision") && ($("regFilterBoletaRevision").value = "");
		$("regFilterAnio") && ($("regFilterAnio").value = "");
		$("regFilterFechaDesde") && ($("regFilterFechaDesde").value = "");
		$("regFilterFechaHasta") && ($("regFilterFechaHasta").value = "");
		$("regFilterResponsable") && ($("regFilterResponsable").value = "");
		$("regFilterProcedencia") && ($("regFilterProcedencia").value = "");
		if ($("regFilterGrupo")) {
			$("regFilterGrupo").value = "";
			$("regFilterGrupo").disabled = true;
			$("regFilterGrupo").innerHTML = `<option value="">Grupo: (selecciona campaña)</option>`;
		}

		if (s) s.value = "";
		if (e) e.value = "";
		if (c) c.value = "";
		if (ca) ca.value = "";
		if (et) et.value = "";
		if (se) se.value = "";
		if (ap) ap.value = "";

		if (lz) lz.value = "";
		if (iz) iz.value = "";
		if (cl) cl.value = "";

		if (dg) dg.value = "";
		if (dd) dd.value = "";
		if (dp) dp.value = "";

		aplicarFiltrosRegistros();
		poblarCombosRegistros();
		poblarCursoCampaniaDinamico(); // ✅ reset dinámico correcto
		updateRegActiveChips();
	}

	function updateRegRowsInfo(totalFiltrados, totalGeneral) {
		const info = $("regRowsInfo");
		if (!info) return;

		if (!totalFiltrados) {
			info.textContent = (totalGeneral != null)
				? `0 resultados (de ${totalGeneral} registros)`
				: `0 resultados`;
			return;
		}

		const start = (currentPage - 1) * rowsPerPage + 1;
		const end = Math.min(currentPage * rowsPerPage, totalFiltrados);

		// Si quieres mostrar también el total general (sin filtros)
		if (totalGeneral != null && totalGeneral !== totalFiltrados) {
			info.textContent = `Mostrando ${start}–${end} de ${totalFiltrados} (filtrados de ${totalGeneral})`;
		} else {
			info.textContent = `Mostrando ${start}–${end} de ${totalFiltrados}`;
		}
	}

	function renderTablaRegistros() {
		const tbody = $("tbody-registros");
		const emptyState = $("emptyState");
		if (!tbody) return;

		tbody.innerHTML = "";

		const totalFiltrados = registrosFiltrados?.length || 0;
		const totalGeneral = registrosData?.length || 0;

		if (totalFiltrados === 0) {
			show(emptyState, true);
			renderPaginacionRegistros(0);
			updateRegRowsInfo(0, totalGeneral);
			return;
		}

		show(emptyState, false);

		const start = (currentPage - 1) * rowsPerPage;
		const end = start + rowsPerPage;
		const pageData = registrosFiltrados.slice(start, end);

		pageData.forEach((reg, idx) => {

			const rowNumber = start + idx + 1;

			const idRegistro = reg[0];
			const idPersona = reg[1];

			const usuario = reg[3];
			const correo = reg[4];
			const telefono = reg[5];
			const dni = reg[6];


			// ✅ FIX: checkbox seleccionado (antes no existía isChecked)
			const isChecked = bulkSelected.has(String(idRegistro));


			const esAportanteTxt =
				(reg[17] === true || reg[17] === 1 || String(reg[17]).toUpperCase() === "SI") ? "SI" :
					(reg[17] === false || reg[17] === 0 || String(reg[17]).toUpperCase() === "NO") ? "NO" : "—";

			const aportanteBadge =
				esAportanteTxt === "SI" ? `<span class="badge text-bg-success">SI</span>` :
					esAportanteTxt === "NO" ? `<span class="badge text-bg-secondary">NO</span>` :
						`<span class="text-muted">—</span>`;

			const estado = reg[7];
			const curso = reg[8];
			const campania = reg[9];
			const fechaReg = reg[10];
			const semaforo = reg[11];

			const badgeHTML = getBadgeEstadoRegistro(estado);
			const fechaTxt = fechaReg ? String(fechaReg).replace("T", " ").substring(0, 16) : "";

			const segHtml = buildSeguimientoCell(reg);
			const semClass = semaforo ? `row-semaforo-${String(semaforo).toLowerCase()}` : "";

			const dpiCount = Number(reg[38] || 0);
			const dpiFlag = (reg[39] === 1 || reg[39] === true || dpiCount > 0);

			const dpiBadge =
				dpiFlag
					? `<span class="badge text-bg-danger" title="Tiene ${dpiCount} DPI previos">DPI (${dpiCount})</span>`
					: `<span class="text-muted">—</span>`;

			const fila = `
				<tr class="${semClass}">
				
					<td>
					  <input class="form-check-input chk-row"
					         type="checkbox"
					         data-idregistro="${escapeAttr(idRegistro)}"
					         ${isChecked ? "checked" : ""}>
					</td>
				
					<td class="text-muted fw-semibold">${rowNumber}</td>
				
					<td>${escapeHtml(fechaTxt || "")}</td>
					
					<td>${escapeHtml(dni || "")}</td>
					<td>${escapeHtml(telefono || "")}</td>
					<td>${escapeHtml(correo || "")}</td>
					
					<td>${aportanteBadge}</td>
					
			
					<td title="${escapeAttr(reg[30] || "")}">
					  ${badgeDocs(reg[31], reg[29])}
					</td>	
											
					
					<td>${badgeHTML}</td>
					<td>${escapeHtml(curso || "")}</td>
					<td>${escapeHtml(campania || "")}</td>
					<td>${badgeProcedencia(reg[45])}</td>
					
					<td>${segHtml}</td>

					<td>${dpiBadge}</td>
					
					<td class="text-end">
						<button
						    class="btn btn-sm btn-outline-primary btn-seguimiento"
						    data-idregistro="${escapeAttr(idRegistro)}"
							data-idusuario="${escapeAttr(reg[2])}"
							data-idpersona="${escapeAttr(reg[1])}"
						    data-nombres="${escapeAttr(usuario || "")}"
						    data-apellidos=""
						    data-correo="${escapeAttr(correo || "")}"
						    data-dni="${escapeAttr(dni || "")}"
						    data-telefono="${escapeAttr(telefono || "")}"
							title="Seguimiento">
						    <i class="bi bi-clipboard-check"></i>
						</button>
						<button
							class="btn btn-sm btn-outline-secondary btn-docs"
							data-idcliente="${escapeAttr(idPersona)}"
							data-nombres="${escapeAttr(usuario || "")}"
							data-appaterno=""
							data-apmaterno=""
							title="Documentos">
							<i class="bi bi-folder2-open"></i>
						</button>
					</td>

				</tr>
			`;
			tbody.insertAdjacentHTML("beforeend", fila);
		});

		bulkUpdateUI();
		updateRegRowsInfo(registrosFiltrados.length, registrosData.length);
		renderPaginacionRegistros(registrosFiltrados.length);
	}

	function renderPaginacionRegistros(totalRows) {
		const pag = $("paginacion");
		if (!pag) return;

		pag.innerHTML = "";

		const totalPages = Math.ceil(totalRows / rowsPerPage) || 1;
		const maxVisible = 2;

		pag.insertAdjacentHTML(
			"beforeend",
			`
				<li class="page-item ${currentPage === 1 ? "disabled" : ""}">
					<button class="page-link" type="button" onclick="goToPage(${currentPage - 1})">«</button>
				</li>
			`
		);

		addPage(1);
		if (currentPage > maxVisible + 2) addDots();

		const start = Math.max(2, currentPage - maxVisible);
		const end = Math.min(totalPages - 1, currentPage + maxVisible);
		for (let i = start; i <= end; i++) addPage(i);

		if (currentPage < totalPages - maxVisible - 1) addDots();
		if (totalPages > 1) addPage(totalPages);

		pag.insertAdjacentHTML(
			"beforeend",
			`
				<li class="page-item ${currentPage === totalPages ? "disabled" : ""}">
					<button class="page-link" type="button" onclick="goToPage(${currentPage + 1})">»</button>
				</li>
			`
		);

		function addPage(page) {
			pag.insertAdjacentHTML(
				"beforeend",
				`
					<li class="page-item ${page === currentPage ? "active" : ""}">
						<button class="page-link" type="button" onclick="goToPage(${page})">${page}</button>
					</li>
				`
			);
		}
		function addDots() {
			pag.insertAdjacentHTML(
				"beforeend",
				`
					<li class="page-item disabled">
						<span class="page-link">...</span>
					</li>
				`
			);
		}
	}

	window.goToPage = function(page) {
		const totalPages = Math.ceil((registrosFiltrados?.length || 0) / rowsPerPage) || 1;
		if (page < 1 || page > totalPages) return;
		currentPage = page;
		renderTablaRegistros();
	};


	// ========================================== SEGUIMIENTO MODAL ==========================================
	function limpiarFormularioSeguimiento() {
		const camposTexto = [
			"seg_fecha_llamada",
			"seg_condicion_llamada",
			"seg_procedencia",
			"seg_corte_campania",
			"seg_condicion_final",
			"seg_observacion",
		];

		camposTexto.forEach((id) => {
			const el = $(id);
			if (el) el.value = "";
		});

		const camposCheck = [
			"seg_mensaje_enviado",
			"seg_mensaje_respondio",
			"seg_link_zoom_enviado",
			"seg_ingreso_zoom",
			"seg_salvado_zoom",
		];

		camposCheck.forEach((id) => {
			const el = $(id);
			if (el) el.checked = false;
		});

		// nuevos
		$("seg_semaforo") && ($("seg_semaforo").value = "");
		$("seg_etapa_badge") && ($("seg_etapa_badge").textContent = "—");

		$("seg_estado_boleta") && ($("seg_estado_boleta").value = "");
		$("seg_es_aportante") && ($("seg_es_aportante").value = "");

	}

	function resetDocsEnSeguimientoOnChange() {
		const collapseEl = $("segDocsCollapse");
		const body = $("segDocsBody");
		if (!collapseEl || !body) return;

		const wasOpen = collapseEl.classList.contains("show");
		const c = bootstrap.Collapse.getOrCreateInstance(collapseEl, { toggle: false });
		c.hide();

		body.innerHTML = `
	    <div class="text-muted small">
	      <i class="bi bi-info-circle me-1"></i>
	      Abre “Documentos” para ver los archivos de este cliente.
	    </div>
	  `;

		if (wasOpen) {
			setTimeout(async () => {
				c.show();
				await recargarDocsEnSeguimiento();
			}, 50);
		}
	}

	async function abrirSeguimientoDesdeBtn(btnSeg) {
		const modalSegEl = $("modalSeguimiento");
		if (!modalSegEl) return;

		const idRegistro = btnSeg.dataset.idregistro;
		const nombres = btnSeg.dataset.nombres || "";
		const apellidos = btnSeg.dataset.apellidos || "";
		const correo = btnSeg.dataset.correo || "";

		// Agregar la asignación de DNI y Teléfono
		const dni = btnSeg.dataset.dni || "";
		const telefono = btnSeg.dataset.telefono || "";

		window.__seg_idUsuarioActual = btnSeg.dataset.idusuario || null;
		window.__seg_idPersonaActual = btnSeg.dataset.idpersona || null;

		resetDocsEnSeguimientoOnChange();

		$("seg_dni").value = dni;  // Mostrar DNI
		$("seg_telefono").value = telefono;  // Mostrar Teléfono

		$("seg_idRegistro").value = idRegistro || "";
		$("seg_cliente").value = `${nombres} ${apellidos}`.trim();
		$("seg_correo").value = correo;

		limpiarFormularioSeguimiento();

		new bootstrap.Modal(modalSegEl).show();

		// ── Inicializar bandeja de correo para este registro ──
		if (typeof BandejaCorreo !== "undefined") {
			BandejaCorreo.init(idRegistro);
		}

		async function cargarDpiPrevioEnModal(idRegistro) {
			const wrap = $("seg_dpi_prev_wrap");
			const txt = $("seg_dpi_prev_text");
			if (!wrap || !txt) return;

			// reset
			wrap.classList.add("d-none");
			txt.textContent = "—";

			try {
				const data = await fetchJson(`/api/seguimiento/${idRegistro}/dpi-previo`);

				if (!data?.tieneDpiPrevio) return;

				const u = data.ultimo || {};
				const partes = [];

				if (data.cantidadDpi != null) partes.push(`DPI previos: ${data.cantidadDpi}`);
				if (u.codigoCampania || u.anio) partes.push(`Campaña: ${(u.codigoCampania || "—")} ${u.anio ? `(${u.anio})` : ""}`);
				if (u.curso) partes.push(`Curso: ${u.curso}`);
				if (u.porcentajeInasistencia != null) partes.push(`Inasistencia: ${u.porcentajeInasistencia}%`);
				if (u.inicioDpi || u.terminoDpi) partes.push(`Periodo: ${u.inicioDpi || "—"} a ${u.terminoDpi || "—"}`);
				if (u.motivo) partes.push(`Motivo: ${u.motivo}`);

				txt.textContent = partes.join(" · ");
				wrap.classList.remove("d-none");

			} catch (e) {
				console.warn("No se pudo cargar dpi previo:", e);
			}
		}

		try {
			const resp = await fetch(`/api/seguimiento/${idRegistro}`);

			if (resp.status !== 404) {
				if (!resp.ok) throw new Error("Error al cargar seguimiento");
				const data = await resp.json();

				const fechaInput = $("seg_fecha_llamada");
				if (data.fechaLlamada && fechaInput) {
					fechaInput.value = String(data.fechaLlamada).substring(0, 16);
				}

				$("seg_condicion_llamada").value = data.condicionLlamada || "";
				$("seg_procedencia").value = data.procedencia || "INDETERMINADO";

				$("seg_mensaje_enviado").checked = !!data.mensajeEnviado;
				$("seg_mensaje_respondio").checked = !!data.mensajeRespondio;
				$("seg_link_zoom_enviado").checked = !!data.linkZoomEnviado;
				$("seg_ingreso_zoom").checked = !!data.ingresoZoom;
				$("seg_salvado_zoom").checked = !!data.salvadoZoom;

				$("seg_corte_campania").value = data.corteCampania || "";
				$("seg_condicion_final").value = data.condicionFinal || "";
				$("seg_observacion").value = data.observacion || "";

				// ✅ nuevos
				const selSem = $("seg_semaforo");
				if (selSem) selSem.value = data.semaforo || "";

				const etapaBadge = $("seg_etapa_badge");
				if (etapaBadge) etapaBadge.textContent = data.etapa || "—";

				// ✅ estado_boleta
				const selBoleta = $("seg_estado_boleta");
				if (selBoleta) selBoleta.value = data.estadoBoleta || "";

				// ✅ es_aportante (viene del GET)
				const selAport = $("seg_es_aportante");
				if (selAport) selAport.value = (data.esAportante === true) ? "SI" : (data.esAportante === false ? "NO" : "");

			}

			await cargarEventosSeguimiento(idRegistro);
			await cargarHistorialCorreos(idRegistro);
			$("seg_observacion")?.focus();

			await cargarDpiPrevioEnModal(parseInt(idRegistro || "0"));

		} catch (err) {
			console.error("Error cargando seguimiento:", err);
		}
	}

	function renderLlamadasHtml(list) {
		if (!Array.isArray(list) || list.length === 0)
			return `<p class="text-muted mb-0">Aún no hay llamadas registradas.</p>`;

		return list.map(r => {
			const fecha = formatDateTime(r.fechaEvento);
			const por = r.adminUsername || r.adminNombre || "-";
			const res = badgeResultado(r.resultado);
			return `
		      <div class="border rounded p-2 mb-2 bg-white">
		        <div class="d-flex justify-content-between align-items-start gap-2">
		          <div>
		            <div class="fw-semibold">Llamada #${r.intento}</div>
		            <div class="small text-muted">
		              <i class="bi bi-telephone me-1"></i>${fecha || ""} · Por: ${escapeHtml(por)}
		            </div>
		            ${r.detalle ? `<div class="small mt-1">${escapeHtml(r.detalle)}</div>` : ""}
		          </div>
		          <div>${res}</div>
		        </div>
		      </div>
		    `;
		}).join("");
	}

	function renderMensajesHtml(list) {
		if (!Array.isArray(list) || list.length === 0)
			return `<p class="text-muted mb-0">Aún no hay mensajes registrados.</p>`;

		return list.map(m => {
			const fecha = formatDateTime(m.fechaEvento);
			const por = m.adminUsername || m.adminNombre || "-";
			const ref = m.refPlantilla ? escapeHtml(m.refPlantilla) : "-";
			const canal = String(m.canal || "WSP").toUpperCase();

			const current = (m.estadoActual || "").toUpperCase();

			return `
		      <div class="border rounded p-2 mb-2 bg-white">
		        <div class="d-flex justify-content-between align-items-start gap-2">
		          <div>
		            <div class="fw-semibold">Mensaje #${m.intento} <span class="text-muted fw-normal">(${escapeHtml(canal)})</span></div>
		            <div class="small text-muted">
		              <i class="bi bi-whatsapp me-1"></i>${fecha || ""} · Por: ${escapeHtml(por)} · Ref: ${ref}
		            </div>
		            ${m.detalle ? `<div class="small mt-1">${escapeHtml(m.detalle)}</div>` : ""}
		          </div>

		          <div class="d-flex flex-column align-items-end gap-2" style="min-width: 180px;">
		            ${estadoMensajeLabel(current)}
		            <div class="input-group input-group-sm">
		              <select class="form-select" data-msg-intento="${m.intento}">
		                <option value="">SIN ESTADO</option>
		                <option value="NO_RESPONDIO" ${current === "NO_RESPONDIO" ? "selected" : ""}>NO RESPONDIÓ</option>
		                <option value="RESPONDIO" ${current === "RESPONDIO" ? "selected" : ""}>RESPONDIÓ</option>
		              </select>
		              <button class="btn btn-outline-primary" type="button" data-btn-set-estado="${m.intento}">
		                OK
		              </button>
		            </div>
		          </div>
		        </div>
		      </div>
		    `;
		}).join("");
	}

	function estadoMensajeLabel(estado) {
		const s = String(estado || "").toUpperCase();
		if (!s) return `<span class="badge bg-light text-dark">SIN ESTADO</span>`;
		return badgeResultado(s);
	}

	async function cargarHistorialLlamadas(idRegistro) {
		const cont = $("seg_llamadas_list");
		if (!cont || !idRegistro) return;

		cont.innerHTML = `<div class="text-muted small">Cargando llamadas...</div>`;
		try {
			const list = await fetchJson(`/api/seguimiento/${idRegistro}/llamadas`);
			cont.innerHTML = renderLlamadasHtml(list);
		} catch (e) {
			console.error(e);
			cont.innerHTML = `<p class="text-danger mb-0">No se pudieron cargar las llamadas.</p>`;
		}
	}

	async function cargarHistorialMensajes(idRegistro) {
		const cont = $("seg_mensajes_list");
		if (!cont || !idRegistro) return;

		cont.innerHTML = `<div class="text-muted small">Cargando mensajes...</div>`;
		try {
			const list = await fetchJson(`/api/seguimiento/${idRegistro}/mensajes`);
			cont.innerHTML = renderMensajesHtml(list);

			// bind botones OK
			cont.querySelectorAll("[data-btn-set-estado]").forEach(btn => {
				btn.addEventListener("click", async () => {
					const intento = parseInt(btn.getAttribute("data-btn-set-estado") || "0");
					const sel = cont.querySelector(`select[data-msg-intento="${intento}"]`);
					const resultado = sel?.value || "";
					const nota = $("seg_evento_nota")?.value || "";
					if (!resultado) return toastAlert("Selecciona un estado.");

					await setEstadoMensaje(idRegistro, intento, resultado, nota);
				});
			});

		} catch (e) {
			console.error(e);
			cont.innerHTML = `<p class="text-danger mb-0">No se pudieron cargar los mensajes.</p>`;
		}
	}




	// ========================================== CORREOS (Seguimiento) ==========================================

	function badgeCorreoEstado(estado) {
		const s = String(estado || "").toUpperCase();
		if (!s) return `<span class="badge bg-light text-dark">SIN ESTADO</span>`;
		if (s === "ENVIADO") return `<span class="badge bg-success">ENVIADO</span>`;
		if (s === "ENVIANDO") return `<span class="badge bg-primary">ENVIANDO</span>`;
		if (s === "ERROR") return `<span class="badge bg-danger">ERROR</span>`;
		if (s === "PENDIENTE") return `<span class="badge bg-secondary">PENDIENTE</span>`;
		return `<span class="badge bg-dark">${escapeHtml(s)}</span>`;
	}

	function renderCorreosHtml(list) {
		if (!Array.isArray(list) || list.length === 0) {
			return `<p class="text-muted mb-0">Aún no hay correos registrados.</p>`;
		}

		return list.map(c => {
			const fecha = formatDateTime(c.dateCreate);
			const envio = formatDateTime(c.dateEnvio);
			const ult = formatDateTime(c.dateUltimoIntento);

			const estado = String(c.estado || "").toUpperCase();
			const err = c.error ? `<div class="small text-danger mt-1">${escapeHtml(c.error)}</div>` : "";

			return `
	      <div class="border rounded p-2 mb-2 bg-white">
	        <div class="d-flex justify-content-between align-items-start gap-2">
	          <div>
	            <div class="fw-semibold">
	              Correo #${c.idCorreo}
	              <span class="text-muted fw-normal">· ${escapeHtml(c.correo || "")}</span>
	            </div>
	            <div class="small text-muted">
	              ${fecha ? `Creado: ${fecha}` : ""}
	              ${envio ? ` · Enviado: ${envio}` : ""}
	              ${ult ? ` · Últ. intento: ${ult}` : ""}
	              ${c.intentos != null ? ` · Intentos: ${c.intentos}` : ""}
	            </div>

	            ${c.asunto ? `<div class="small mt-1"><b>Asunto:</b> ${escapeHtml(c.asunto)}</div>` : ""}
	            ${c.ref ? `<div class="small"><b>Ref:</b> ${escapeHtml(c.ref)}</div>` : ""}

	            ${err}
	          </div>

	          <div class="d-flex flex-column align-items-end gap-2" style="min-width: 160px;">
	            ${badgeCorreoEstado(estado)}
	            <button
	              class="btn btn-sm btn-outline-secondary"
	              type="button"
	              data-btn-reintentar-correo="${c.idCorreo}"
	              ${estado === "ENVIANDO" ? "disabled" : ""}>
	              Reintentar
	            </button>
	          </div>
	        </div>
	      </div>
	    `;
		}).join("");
	}

	async function cargarHistorialCorreos(idRegistro) {
		const cont = $("seg_correos_list");
		if (!cont || !idRegistro) return;

		cont.innerHTML = `<div class="text-muted small">Cargando correos...</div>`;

		try {
			const list = await fetchJson(`/api/seguimiento/correos/${idRegistro}`);
			cont.innerHTML = renderCorreosHtml(list);

			// bind reintentar
			cont.querySelectorAll("[data-btn-reintentar-correo]").forEach(btn => {
				btn.addEventListener("click", async () => {
					const idCorreo = parseInt(btn.getAttribute("data-btn-reintentar-correo") || "0", 10);
					if (!idCorreo) return;

					btn.disabled = true;
					try {
						await reintentarCorreo(idRegistro, idCorreo);
					} finally {
						btn.disabled = false;
					}
				});
			});

		} catch (e) {
			console.error(e);
			cont.innerHTML = `<p class="text-danger mb-0">No se pudieron cargar los correos.</p>`;
		}
	}

	async function cargarHistorialSms(idRegistro) {
		const cont = $("seg_sms_list");
		if (!cont || !idRegistro) return;
		cont.innerHTML = `<div class="text-muted small">Cargando SMS…</div>`;
		try {
			const list = await fetchJson(`/api/seguimiento/sms/${idRegistro}`);
			cont.innerHTML = renderSmsHtml(list);
		} catch (e) {
			console.error(e);
			cont.innerHTML = `<p class="text-danger mb-0">No se pudo cargar el historial de SMS.</p>`;
		}
	}

	function renderSmsHtml(list) {
		if (!Array.isArray(list) || !list.length)
			return `<p class="text-muted mb-0 small">Aún no hay SMS enviados.</p>`;

		const badgeEstado = (estado) => {
			const map = {
				PENDIENTE: "text-bg-secondary",
				ENVIADO: "text-bg-primary",
				CONFIRMADO: "text-bg-success",
				ERROR: "text-bg-danger",
			};
			return `<span class="badge ${map[estado] || "text-bg-light"}">${estado}</span>`;
		};

		return list.map(s => `
		<div class="border rounded p-2 mb-2 bg-white">
			<div class="d-flex justify-content-between align-items-start gap-2">
				<div>
					<div class="fw-semibold small">SMS · <span class="text-muted fw-normal">${escapeHtml(s.plantilla || "")}</span></div>
					<div class="small text-muted">
						${formatDateTime?.(s.dateCreate) || (s.dateCreate || "")} · ${escapeHtml(s.numero || "")}
						${s.dateConfirmado ? ` · Confirmado: ${formatDateTime?.(s.dateConfirmado) || s.dateConfirmado}` : ""}
					</div>
					${s.mensaje ? `<div class="small mt-1 fst-italic text-truncate" style="max-width:300px;">"${escapeHtml(s.mensaje)}"</div>` : ""}
					${s.error ? `<div class="small text-danger mt-1">${escapeHtml(s.error)}</div>` : ""}
				</div>
				<div class="flex-shrink-0">${badgeEstado(s.estado)}</div>
			</div>
		</div>`).join("");
	}

	/*	FUNCION EN DESUSO
	async function enviarCorreoSeguimiento(idRegistro, payload, files) {
		const fd = new FormData();
		fd.append("idRegistro", idRegistro);
		if (payload.ref) fd.append("ref", payload.ref);
		if (payload.asunto) fd.append("asunto", payload.asunto);
		fd.append("cuerpo", payload.cuerpo);
		if (payload.nota) fd.append("nota", payload.nota);
		if (files) {
			for (const file of files) fd.append("files", file);
		}
		const resp = await fetch("/api/seguimiento/correos/enviar", {
			method: "POST",
			body: fd
		});
		if (!resp.ok) {
			const txt = await resp.text().catch(() => "");
			throw new Error(txt || "Error enviando correo");
		}
		return resp.json().catch(() => ({}));
	}
	*/
	
	
	async function reintentarCorreo(idRegistro, idCorreo) {
		try {
			const resp = await fetch(`/api/seguimiento/correos/${idCorreo}/reintentar`, { method: "POST" });
			if (!resp.ok) throw new Error("Error reintentar correo");

			const data = await resp.json().catch(() => ({}));
			toastAlert(`Reintento ejecutado: ${data.estado || "OK"}`);

			// refresca UI
			await Promise.all([
				cargarHistorialCorreos(idRegistro),
				cargarEventosSeguimiento(idRegistro),
				refrescarSeguimientoModal(idRegistro),
			]);

		} catch (e) {
			console.error(e);
			toastAlert("No se pudo reintentar el correo");
		}
	}
	



	// helper: reusa tu GET actual
	async function refrescarSeguimientoModal(idRegistro) {
		try {
			const resp = await fetch(`/api/seguimiento/${idRegistro}`);
			if (!resp.ok) return;

			const data = await resp.json();

			// Actualiza campos “último estado”
			const fechaInput = $("seg_fecha_llamada");
			if (data.fechaLlamada && fechaInput) fechaInput.value = String(data.fechaLlamada).substring(0, 16);

			$("seg_condicion_llamada").value = data.condicionLlamada || "";
			$("seg_observacion").value = data.observacion || "";

			// etapa / semáforo también si quieres
			$("seg_semaforo").value = data.semaforo || "";
			$("seg_etapa_badge").textContent = data.etapa || "—";

			// ✅ refrescar checks (estado real backend)
			$("seg_mensaje_enviado").checked = !!data.mensajeEnviado;
			$("seg_mensaje_respondio").checked = !!data.mensajeRespondio;
			$("seg_link_zoom_enviado").checked = !!data.linkZoomEnviado;
			$("seg_ingreso_zoom").checked = !!data.ingresoZoom;
			$("seg_salvado_zoom").checked = !!data.salvadoZoom;

			// opcional: boleta/aportante también
			$("seg_estado_boleta") && ($("seg_estado_boleta").value = data.estadoBoleta || "");
			const selAport = $("seg_es_aportante");
			if (selAport) selAport.value = (data.esAportante === true) ? "SI" : (data.esAportante === false ? "NO" : "");


			// ✅ empuja cambios al listado (sin recargar página)
			syncSeguimientoRegistro(idRegistro, {
				etapa: data.etapa || "",
				semaforo: data.semaforo || "",
				ultimoEventoTipo: data.ultimoEventoTipo,
				ultimoContactoDt: data.ultimoContactoDt,
				esAportante: data.esAportante   // nuevo
			});


			// ✅ ahora sí: refrescos relacionados al modal (1 sola vez)
			await Promise.all([
				cargarHistorialLlamadas(idRegistro),
				cargarHistorialMensajes(idRegistro),
				cargarHistorialCorreos(idRegistro),
				cargarEventosSeguimiento(idRegistro),
			]);


		} catch (e) {
			console.error("refrescarSeguimientoModal:", e);
		}
	}

	async function setEstadoMensaje(idRegistro, intento, resultado, detalle) {
		try {
			const resp = await fetch(`/api/seguimiento/${idRegistro}/mensajes/${intento}/resultado`, {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({ resultado, detalle })
			});
			if (!resp.ok) throw new Error("Error set estado mensaje");

			toastAlert("Estado de mensaje actualizado");

			// ✅ una sola llamada mensajes + modal snapshot + eventos
			await refrescarSeguimientoModal(idRegistro);

			// limpia nota si deseas
			$("seg_evento_nota").value = "";

		} catch (e) {
			console.error(e);
			toastAlert("No se pudo actualizar el estado del mensaje");
		}
	}
	async function registrarLlamada() {
		const idRegistro = parseInt($("seg_idRegistro")?.value || "0");
		const resultado = $("seg_llamada_resultado")?.value || "";
		const nota = $("seg_evento_nota")?.value || "";
		const fecha = $("seg_fecha_llamada")?.value || null; // usamos el mismo datetime-local

		if (!idRegistro) return;
		if (!resultado) return toastAlert("Selecciona el resultado de la llamada.");

		try {
			const resp = await fetch("/api/seguimiento/evento/llamada", {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({
					idRegistro,
					fechaLlamadaDt: fecha,
					resultado,
					observacion: nota
				})
			});
			if (!resp.ok) throw new Error("Error registrando llamada");

			toastAlert("Llamada registrada");

			// ✅ una sola llamada mensajes + modal snapshot + eventos
			await refrescarSeguimientoModal(idRegistro);

			$("seg_evento_nota").value = "";
			$("seg_llamada_resultado").value = "";


		} catch (e) {
			console.error(e);
			toastAlert("No se pudo registrar la llamada");
		}
	}

	async function registrarMensaje() {
		const idRegistro = parseInt($("seg_idRegistro")?.value || "0");
		const ref = $("seg_msg_ref")?.value || "";
		const nota = $("seg_evento_nota")?.value || "";

		if (!idRegistro) return;
		if (!ref) return toastAlert("Selecciona la plantilla/ref del mensaje.");

		try {
			const resp = await fetch("/api/seguimiento/evento/mensaje", {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({ idRegistro, ref, canal: "WSP", observacion: nota })
			});
			if (!resp.ok) throw new Error("Error registrando mensaje");

			toastAlert("Mensaje registrado");

			$("seg_evento_nota").value = "";
			$("seg_msg_ref").value = "";

			// ✅ una sola llamada mensajes + modal snapshot + eventos
			await refrescarSeguimientoModal(idRegistro);

		} catch (e) {
			console.error(e);
			toastAlert("No se pudo registrar el mensaje");
		}
	}

	async function enviarSmsIndividual() {
		const idRegistro = parseInt($("seg_idRegistro")?.value || "0");
		if (!idRegistro) return;
		const plantilla = $("seg_sms_plantilla")?.value || "";
		const mensaje = ($("seg_sms_mensaje")?.value || "").trim();
		if (!plantilla) return toastAlert("Selecciona una plantilla.");
		if (!mensaje) return toastAlert("El mensaje no puede estar vacío.");

		const btn = $("btnEnviarSms");
		if (btn) btn.disabled = true;
		try {
			await fetchJson("/api/seguimiento/sms/enviar", {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({ idRegistro, plantilla, mensaje, imagen: "" }),
			});
			toastAlert("SMS enviado correctamente.");
			if ($("seg_sms_mensaje")) $("seg_sms_mensaje").value = "";
			await Promise.all([
				cargarHistorialSms(idRegistro),
				cargarEventosSeguimiento?.(idRegistro),
			]);
		} catch (e) {
			console.error(e);
			toastAlert("Error al enviar SMS: " + (e.message || ""));
		} finally {
			if (btn) btn.disabled = false;
		}
	}

	async function registrarCorreo() {
		const idRegistro = parseInt($("seg_idRegistro")?.value || "0");
		if (!idRegistro) return;

		const tipoProceso = $("seg_correo_tipo_proceso")?.value || "";
		const asunto      = $("seg_correo_asunto")?.value || "";
		const cuerpo      = $("seg_correo_cuerpo")?.value || "";
		const ref         = $("seg_correo_ref")?.value || "";
		const nota        = $("seg_evento_nota")?.value || "";
		const filesInput  = $("seg_correo_files");
		const files       = filesInput?.files?.length ? Array.from(filesInput.files) : null;

		if (!cuerpo.trim()) return toastAlert("El cuerpo del correo no puede estar vacío.");
		if (!tipoProceso)   return toastAlert("Selecciona un tipo de proceso antes de enviar.");

		const btn = $("btnRegistrarCorreo");
		if (btn) btn.disabled = true;

		try {
			// ── Nuevo flujo: crea chat de bandeja + registra en bitácora ──────────
			const fd = new FormData();
			fd.append("idRegistro",  idRegistro);
			fd.append("tipoProceso", tipoProceso);
			fd.append("asunto",      asunto.trim() || "Sin asunto");
			fd.append("cuerpo",      cuerpo.trim());
			if (files) files.forEach(f => fd.append("files", f));

			const resp = await fetch("/api/admin/chat-correo/enviar", { method: "POST", body: fd });
			if (!resp.ok) {
				const txt = await resp.text().catch(() => "");
				throw new Error(txt || "Error enviando correo");
			}

			const data = await resp.json().catch(() => ({}));
			if (data.estadoEnvio === "ERROR") {
				toastAlert("Correo registrado, pero no se pudo enviar: " + (data.errorEnvio || "Error de conexión con SendGrid"));
			} else {
				toastAlert("Correo enviado. Conversación creada en 'Contacto con el trabajador'.");
			}

			// limpia campos
			$("seg_correo_asunto")        && ($("seg_correo_asunto").value = "");
			$("seg_correo_cuerpo")        && ($("seg_correo_cuerpo").value = "");
			$("seg_correo_tipo_proceso")  && ($("seg_correo_tipo_proceso").value = "");
			$("seg_correo_ref")           && ($("seg_correo_ref").value = "");
			$("seg_evento_nota")          && ($("seg_evento_nota").value = "");
			if (filesInput) filesInput.value = "";
			$("seg_correo_tipo_hint") && ($("seg_correo_tipo_hint").style.display = "none");

			// refresca historial + eventos + bandeja
			await Promise.all([
				cargarHistorialCorreos(idRegistro),
				cargarEventosSeguimiento(idRegistro),
				refrescarSeguimientoModal(idRegistro),
			]);
			if (typeof BandejaCorreo !== "undefined") BandejaCorreo.recargarChats();

		} catch (e) {
			console.error(e);
			toastAlert("No se pudo enviar el correo: " + (e.message || ""));
		} finally {
			if (btn) btn.disabled = false;
		}
	}

	// Muestra hint cuando se selecciona tipo de proceso
	document.addEventListener("change", function(e) {
		if (e.target && e.target.id === "seg_correo_tipo_proceso") {
			const hint = $("seg_correo_tipo_hint");
			if (hint) hint.style.display = e.target.value ? "" : "none";
		}
	});

	async function guardarSeguimiento() {
		const btnGuardar = $("btnGuardarSeguimiento");
		if (btnGuardar) btnGuardar.disabled = true;

		const idRegistro = parseInt($("seg_idRegistro").value || "0");
		const condicionFinal = $("seg_condicion_final").value || "";

		const payload = {
			idRegistro,
			fechaLlamada: $("seg_fecha_llamada")?.value || null,
			condicionLlamada: $("seg_condicion_llamada")?.value || null,
			procedencia: $("seg_procedencia")?.value || "INDETERMINADO",
			mensajeEnviado: $("seg_mensaje_enviado")?.checked ?? false,
			mensajeRespondio: $("seg_mensaje_respondio")?.checked ?? false,
			linkZoomEnviado: $("seg_link_zoom_enviado")?.checked ?? false,
			ingresoZoom: $("seg_ingreso_zoom")?.checked ?? false,
			salvadoZoom: $("seg_salvado_zoom")?.checked ?? false,
			corteCampania: $("seg_corte_campania").value || "",
			condicionFinal: condicionFinal,
			observacion: $("seg_observacion").value || "",
			semaforo: $("seg_semaforo")?.value || null,
			estadoBoleta: $("seg_estado_boleta")?.value || null,
			matricula: null
		};

		try {

			// 1) guardar es_aportante
			const aportVal = $("seg_es_aportante")?.value || "";
			if (aportVal === "SI" || aportVal === "NO") {
				const respA = await fetch("/api/persona/aportante", {
					method: "PUT",
					headers: { "Content-Type": "application/json" },
					body: JSON.stringify({
						idRegistro,
						esAportante: (aportVal === "SI")
					})
				});
				if (!respA.ok) throw new Error("Error al guardar 'es_aportante'");
			}

			// 2) si quiere matricular: pre-chequeo + modal si hace falta
			const quiereMatricular = (condicionFinal || "").trim().toUpperCase() === "MATRICULADO";
			if (quiereMatricular) {
				const existe = await existeMatriculaPorRegistro(idRegistro);
				if (!existe) {
					pendingSeguimientoPayload = payload;
					pendingIdRegistro = idRegistro;
					abrirModalMatricula();
					return; // 👈 NO guarda nada hasta que confirme
				}
			}

			// 3) guardar normal (sin modal)
			await ejecutarGuardadoSeguimiento(payload);

		} catch (err) {
			console.error(err);
			toastAlert("Ocurrió un error al guardar el seguimiento");
		} finally {
			if (btnGuardar) btnGuardar.disabled = false;
		}
	}

	async function ejecutarGuardadoSeguimiento(payload) {
		const idRegistro = payload.idRegistro;

		const resp = await fetch("/api/seguimiento", {
			method: "POST",
			headers: { "Content-Type": "application/json" },
			body: JSON.stringify(payload),
		});

		// si backend devuelve 400 por falta de código
		if (resp.status === 400) {
			const msg = await resp.json().catch(() => null);
			toastAlert(msg?.message || "Validación: falta código de matrícula.");
			return;
		}

		if (!resp.ok) throw new Error("Error al guardar seguimiento");

		const r = await resp.json().catch(() => null);
		toastAlert("Seguimiento guardado correctamente");

		await cargarEventosSeguimiento(idRegistro);
		$("seg_observacion")?.focus();

		if (r?.idRegistro && r?.estadoRegistro) {
			syncEstadoRegistro(r.idRegistro, r.estadoRegistro);
		}

		await refrescarSeguimientoModal(idRegistro);
	}

	// ========================================== BOLETA DATO (MODAL) ==========================================
	let _boletaDatoModal = null;

	function bd$(id) { return document.getElementById(id); }

	function bdHideAlerts() {
		const w = bd$("bd_alertWarn");
		const e = bd$("bd_alertError");
		const o = bd$("bd_alertOk");
		if (w) w.classList.add("d-none");
		if (e) e.classList.add("d-none");
		if (o) o.classList.add("d-none");
		if (w) w.textContent = "";
		if (e) e.textContent = "";
		if (o) o.textContent = "";
	}

	function bdShow(id, msg) {
		const el = bd$(id);
		if (!el) return;
		el.textContent = String(msg || "");
		el.classList.remove("d-none");
	}

	function bdSetBadge(estado) {
		const b = bd$("bd_estadoBadge");
		if (!b) return;

		const s = String(estado || "").toUpperCase();
		b.textContent = s || "—";

		b.classList.remove("bg-secondary", "bg-warning", "text-dark", "bg-success");

		if (s === "COMPLETO") {
			b.classList.add("bg-success");
		} else if (s === "INCOMPLETO") {
			b.classList.add("bg-warning", "text-dark");
		} else {
			b.classList.add("bg-secondary");
		}
	}

	function bdFillForm(data) {
		bd$("bd_empresa_nombre").value = data.empresaNombre || "";

		bd$("bd_empresa_nombre_comercial").value = data.empresaNombreComercial || "";
		bd$("bd_empresa_estado").value = data.empresaEstado || "";
		bd$("bd_empresa_condicion").value = data.empresaCondicion || "";
		bd$("bd_empresa_departamento").value = data.empresaDepartamento || "";
		bd$("bd_empresa_provincia").value = data.empresaProvincia || "";
		bd$("bd_empresa_distrito").value = data.empresaDistrito || "";
		bd$("bd_empresa_ubigeo").value = data.empresaUbigeo || "";

		bd$("bd_empresa_telefono").value = data.empresaTelefono || "";
		bd$("bd_empresa_correo").value = data.empresaCorreo || "";
		bd$("bd_empresa_representante_legal").value = data.empresaRepresentanteLegal || "";

		bd$("bd_empresa_ruc").value = data.empresaRuc || "";
		bd$("bd_empresa_direccion").value = data.empresaDireccion || "";

		bd$("bd_boleta_fecha").value = data.boletaFecha || "";
		bd$("bd_boleta_periodo_inicio").value = data.boletaPeriodoInicio || "";
		bd$("bd_boleta_periodo_fin").value = data.boletaPeriodoFin || "";

		bd$("bd_monto_aporte_cona").value = (data.montoAporteCona != null) ? String(data.montoAporteCona) : "";
		bd$("bd_trabajador_cargo").value = data.trabajadorCargo || "";

		bd$("bd_observacion").value = data.observacion || "";

		// meta
		bdSetBadge(data.estadoDatos || "INCOMPLETO");

		const origenTxt = bd$("bd_origen_txt");
		if (origenTxt) origenTxt.textContent = data.origenCarga || "MANUAL";

		const wrap = bd$("bd_confianza_wrap");
		const conf = bd$("bd_confianza_txt");
		const hasConf = (data.iaConfianza != null && data.iaConfianza !== "");
		if (wrap) wrap.style.display = hasConf ? "" : "none";
		if (conf) conf.textContent = hasConf ? String(data.iaConfianza) : "—";

		const lu = bd$("bd_lastUpdate");
		if (lu) {
			const du = data.dateUpdate || "";
			const dc = data.dateCreate || "";
			lu.textContent = du ? `Actualizado: ${du}` : (dc ? `Creado: ${dc}` : "—");
		}
	}

	function bdCollectPayload() {
		const rucRaw = bd$("bd_empresa_ruc").value || "";
		const ruc = rucRaw.replaceAll(/\D/g, "");

		return {
			empresaNombre: (bd$("bd_empresa_nombre").value || "").trim() || null,

			empresaNombreComercial: (bd$("bd_empresa_nombre_comercial").value || "").trim() || null,
			empresaEstado: (bd$("bd_empresa_estado").value || "").trim() || null,
			empresaCondicion: (bd$("bd_empresa_condicion").value || "").trim() || null,
			empresaDepartamento: (bd$("bd_empresa_departamento").value || "").trim() || null,
			empresaProvincia: (bd$("bd_empresa_provincia").value || "").trim() || null,
			empresaDistrito: (bd$("bd_empresa_distrito").value || "").trim() || null,
			empresaUbigeo: (bd$("bd_empresa_ubigeo").value || "").trim() || null,

			empresaTelefono: (bd$("bd_empresa_telefono").value || "").trim() || null,
			empresaCorreo: (bd$("bd_empresa_correo").value || "").trim() || null,
			empresaRepresentanteLegal: (bd$("bd_empresa_representante_legal").value || "").trim() || null,

			empresaRuc: (ruc || "").trim() || null,
			empresaDireccion: (bd$("bd_empresa_direccion").value || "").trim() || null,

			boletaFecha: (bd$("bd_boleta_fecha").value || "").trim() || null,
			boletaPeriodoInicio: (bd$("bd_boleta_periodo_inicio").value || "").trim() || null,
			boletaPeriodoFin: (bd$("bd_boleta_periodo_fin").value || "").trim() || null,

			montoAporteCona: (() => {
				const v = (bd$("bd_monto_aporte_cona").value || "").trim();
				if (!v) return null;
				const n = Number(v);
				return Number.isFinite(n) ? n : null;
			})(),

			trabajadorCargo: (bd$("bd_trabajador_cargo").value || "").trim() || null,
			observacion: (bd$("bd_observacion").value || "").trim() || null,
		};
	}

	function bdValidateLocal(payload) {
		if (payload.empresaRuc && !/^\d{11}$/.test(payload.empresaRuc)) {
			return { ok: false, msg: "RUC inválido: debe tener 11 dígitos." };
		}

		if (payload.boletaPeriodoInicio && payload.boletaPeriodoFin) {
			if (payload.boletaPeriodoInicio > payload.boletaPeriodoFin) {
				return { ok: false, msg: "El periodo es inválido: la fecha de inicio no puede ser mayor que la fecha fin." };
			}
		}

		return { ok: true };
	}

	function updateMiniBadgeInDocs(idDoc, estadoDatos) {
		// Actualiza el badge mini en la lista de docs (si existe en el DOM)
		const el = document.querySelector(`.badge[data-boletabadge="1"][data-iddoc="${CSS.escape(String(idDoc))}"]`);
		if (!el) return;

		const s = String(estadoDatos || "").toUpperCase();
		el.textContent = s || "—";
		el.classList.remove("d-none", "text-bg-secondary", "text-bg-warning", "text-bg-success", "text-dark");

		if (s === "COMPLETO") el.classList.add("text-bg-success");
		else if (s === "INCOMPLETO") el.classList.add("text-bg-warning", "text-dark");
		else el.classList.add("text-bg-secondary");
	}

	async function abrirModalBoletaDato({ idDocumento, idPersona, cliente, onSaved }) {
		const modalEl = bd$("modalBoletaDato");
		if (!modalEl) return alert("No existe el modalBoletaDato en admin.html");

		_boletaDatoModal = bootstrap.Modal.getOrCreateInstance(modalEl);

		bdHideAlerts();

		// set hidden refs
		bd$("bd_idDocumento").value = String(idDocumento || "");
		bd$("bd_idPersona").value = String(idPersona || "");

		// meta header
		const idTxt = bd$("bd_idDocumento_txt");
		if (idTxt) idTxt.textContent = String(idDocumento || "—");

		const cTxt = bd$("bd_cliente_txt");
		if (cTxt) cTxt.textContent = String(cliente || "—");

		_boletaDatoModal.show();

		// Cargar datos (GET)
		try {
			bdSetBadge("—");
			const data = await fetchJson(`/admin/documentos/boleta/${idDocumento}/datos`);
			bdFillForm(data);

			// También actualiza mini-badge si ya existe row
			updateMiniBadgeInDocs(idDocumento, data.estadoDatos);
		} catch (err) {
			console.error(err);
			bdShow("bd_alertError", "No se pudieron cargar los datos de boleta: " + (err?.message || "error"));
		}

		// Wire botones (evita duplicar listeners)
		wireBoletaDatoModalEvents({ onSaved });
	}

	let _bdWired = false;

	function wireBoletaDatoModalEvents({ onSaved }) {
		if (_bdWired) return;
		_bdWired = true;

		bd$("bd_btnRefrescar")?.addEventListener("click", async () => {
			const idDoc = bd$("bd_idDocumento").value;
			if (!idDoc) return;
			bdHideAlerts();
			try {
				const data = await fetchJson(`/admin/documentos/boleta/${idDoc}/datos`);
				bdFillForm(data);
				updateMiniBadgeInDocs(idDoc, data.estadoDatos);
				bdShow("bd_alertOk", "Datos recargados.");
				setTimeout(() => bdHideAlerts(), 1200);
			} catch (err) {
				console.error(err);
				bdShow("bd_alertError", "Error al refrescar: " + (err?.message || "error"));
			}
		});

		bd$("bd_btnLimpiar")?.addEventListener("click", () => {
			bdHideAlerts();
			bdFillForm({
				estadoDatos: "INCOMPLETO",
				origenCarga: "MANUAL",
				iaConfianza: null,
				empresaNombre: "",

				empresaNombreComercial: "",
				empresaEstado: "",
				empresaCondicion: "",
				empresaDepartamento: "",
				empresaProvincia: "",
				empresaDistrito: "",
				empresaUbigeo: "",

				empresaTelefono: "",
				empresaCorreo: "",
				empresaRepresentanteLegal: "",

				empresaRuc: "",
				empresaDireccion: "",
				boletaFecha: "",
				boletaPeriodoInicio: "",
				boletaPeriodoFin: "",
				montoAporteCona: null,
				trabajadorCargo: "",
				observacion: "",
				dateCreate: null,
				dateUpdate: null
			});
			bdShow("bd_alertWarn", "Formulario limpiado (aún no se guardó).");
		});

		bd$("bd_btnGuardar")?.addEventListener("click", async () => {
			bdHideAlerts();

			const idDoc = bd$("bd_idDocumento").value;
			if (!idDoc) return bdShow("bd_alertError", "No se encontró idDocumento.");

			const payload = bdCollectPayload();

			// validación local
			const v = bdValidateLocal(payload);
			if (!v.ok) return bdShow("bd_alertError", v.msg);

			// warning si está muy vacío
			const isEmpty =
				!payload.empresaNombre &&
				!payload.empresaRuc &&
				!payload.empresaDireccion &&
				!payload.boletaFecha &&
				!payload.boletaPeriodoInicio &&
				!payload.boletaPeriodoFin &&
				(payload.montoAporteCona == null) &&
				!payload.trabajadorCargo;

			if (isEmpty) {
				bdShow("bd_alertWarn", "No hay datos para guardar. Completa al menos un campo.");
				return;
			}

			if (payload.empresaCorreo) {
				const emailOk = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(payload.empresaCorreo);
				if (!emailOk) {
					return { ok: false, msg: "Correo inválido." };
				}
			}

			const btn = bd$("bd_btnGuardar");
			if (btn) btn.disabled = true;

			try {
				const resp = await fetchJson(`/admin/documentos/boleta/${idDoc}/datos`, {
					method: "POST",
					headers: { "Content-Type": "application/json", Accept: "application/json" },
					body: JSON.stringify(payload),
				});

				const data = resp?.data || null;
				if (data) {
					bdFillForm(data);
					updateMiniBadgeInDocs(idDoc, data.estadoDatos);
				}

				bdShow("bd_alertOk", "Datos de boleta guardados correctamente.");

				// refresca la lista de docs (para que se re-renderice si quieres)
				// y además, si estás en seguimiento, esto también termina refrescando aportante/estado boleta.
				if (typeof onSaved === "function") {
					await onSaved();
				}

			} catch (err) {
				console.error(err);
				bdShow("bd_alertError", "Error al guardar: " + (err?.message || "revisa consola"));
			} finally {
				if (btn) btn.disabled = false;
			}
		});

		// Normaliza RUC mientras escriben (opcional)
		bd$("bd_btnRegistrarEmpresa")?.addEventListener("click", async () => {
			bdHideAlerts();
			const idDoc = bd$("bd_idDocumento").value;
			if (!idDoc) return bdShow("bd_alertError", "No se encontró idDocumento.");

			const btn = bd$("bd_btnRegistrarEmpresa");
			const originalHtml = btn ? btn.innerHTML : "";
			if (btn) { btn.disabled = true; btn.innerHTML = '<span class="spinner-border spinner-border-sm me-1" role="status"></span> Procesando...'; }

			try {
				const check = await fetchJson(`/api/admin/empresas/boleta/${idDoc}/check`);

				if (check.tieneEmpresaExistente) {
					await fetchJson(`/api/admin/empresas/boleta/${idDoc}/actualizar`, { method: "POST" });
					const nombre = check.empresaExistente?.empresaNombre || check.ruc || "—";
					bdShow("bd_alertOk", `Empresa actualizada correctamente: ${nombre}`);
				} else if (check.puedeCrear) {
					await fetchJson(`/api/admin/empresas/boleta/${idDoc}/crear`, { method: "POST" });
					bdShow("bd_alertOk", "Empresa registrada correctamente en el directorio.");
				} else {
					bdShow("bd_alertWarn", "No se puede registrar la empresa: RUC inválido o menos de 2 campos de empresa completados. Guarda primero los datos con el botón «Guardar datos».");
				}
			} catch (err) {
				console.error(err);
				const msg = (err?.message || "error");
				const userMsg = msg.includes("409") || msg.toLowerCase().includes("ya existe")
					? "Ya existe una empresa con este RUC en el directorio."
					: "Error al registrar empresa: " + msg;
				bdShow("bd_alertError", userMsg);
			} finally {
				if (btn) { btn.disabled = false; btn.innerHTML = originalHtml; }
			}
		});

		bd$("bd_empresa_ruc")?.addEventListener("input", (e) => {
			const raw = e.target.value || "";
			const clean = raw.replaceAll(/\D/g, "").slice(0, 11);
			if (clean !== raw) e.target.value = clean;
		});


		bd$("bd_btnConsultarRuc")?.addEventListener("click", async () => {
			bdHideAlerts();

			const ruc = (bd$("bd_empresa_ruc")?.value || "").replaceAll(/\D/g, "");
			if (!/^\d{11}$/.test(ruc)) {
				return bdShow("bd_alertError", "Ingresa un RUC válido de 11 dígitos.");
			}

			const btn = bd$("bd_btnConsultarRuc");
			if (btn) btn.disabled = true;

			try {
				const data = await fetchJson(`/admin/documentos/boleta/consultar-ruc/${ruc}`);

				let filled = false;

				if (!bd$("bd_empresa_nombre").value && data.razonSocial) {
					bd$("bd_empresa_nombre").value = data.razonSocial;
					filled = true;
				}

				if (!bd$("bd_empresa_direccion").value && data.direccion) {
					bd$("bd_empresa_direccion").value = data.direccion;
					filled = true;
				}


				bd$("bd_empresa_nombre_comercial").value = data.nombreComercial || "";
				bd$("bd_empresa_estado").value = data.estado || "";
				bd$("bd_empresa_condicion").value = data.condicion || "";
				bd$("bd_empresa_departamento").value = data.departamento || "";
				bd$("bd_empresa_provincia").value = data.provincia || "";
				bd$("bd_empresa_distrito").value = data.distrito || "";
				bd$("bd_empresa_ubigeo").value = data.ubigeo || "";


				if (!bd$("bd_observacion").value && filled) {
					bd$("bd_observacion").value = "Datos de empresa enriquecidos por API RUC.";
				}

				if (filled) {
					bdShow("bd_alertOk", "Consulta RUC realizada. Se completaron los campos vacíos.");
				} else {
					bdShow("bd_alertWarn", "La consulta RUC no completó nuevos datos porque los campos ya tenían información.");
				}

			} catch (err) {
				console.error(err);
				bdShow("bd_alertError", "Error al consultar RUC: " + (err?.message || "error"));
			} finally {
				if (btn) btn.disabled = false;
			}
		});


	}

	// ========================================== DOCS (REGISTROS) ==========================================

	async function handleDocsContainerClick(e, { prefix, refreshFn, getPersonaId }) {
		// Preview
		const btnVer = e.target.closest(".btn-ver-doc");
		if (btnVer) {
			const idDoc = btnVer.dataset.iddoc;
			const fname = btnVer.dataset.fname || "";
			const tipo = btnVer.dataset.tipo || "";
			const fecha = btnVer.dataset.fecha || "";
			abrirPreviewModal({ idDoc, fileName: fname, tipo, fechaSubida: fecha });
			return;
		}


		// Datos boleta
		const btnBoletaDato = e.target.closest(".btn-boleta-dato");
		if (btnBoletaDato) {
			const idDoc = btnBoletaDato.dataset.iddoc;
			const idPersona = btnBoletaDato.dataset.idpersona || (getPersonaId?.() || null);
			const cliente = btnBoletaDato.dataset.cliente || "";
			await abrirModalBoletaDato({ idDocumento: idDoc, idPersona, cliente, onSaved: refreshFn });
			return;
		}


		// Subir
		const btnSubir = e.target.closest(`#${prefix}btnSubirDoc`);
		if (btnSubir) {
			await subirDocAdminGeneric(
				{
					prefix,
					getIdPersona: getPersonaId,
					refreshFn,
				},
				btnSubir
			);
			return;
		}

		// Aprobar/Rechazar (boleta, DNI, CARNET)
		const btnAprobar = e.target.closest(".btn-aprobar-doc");
		if (btnAprobar) {
			btnAprobar.disabled = true;
			await aprobarDocGenerico(btnAprobar.dataset.iddoc, refreshFn);
			btnAprobar.disabled = false;
			return;
		}

		const btnRechazar = e.target.closest(".btn-rechazar-doc");
		if (btnRechazar) {
			btnRechazar.disabled = true;
			await rechazarDocGenerico(btnRechazar.dataset.iddoc, refreshFn);
			btnRechazar.disabled = false;
			return;
		}

		// Cambio 1: Cambiar tipo
		const btnCambiarTipo = e.target.closest(".btn-cambiar-tipo-doc");
		if (btnCambiarTipo) {
			const idDoc = btnCambiarTipo.dataset.iddoc;
			const formEl = document.getElementById(`ct-form-${idDoc}`);
			if (formEl) formEl.classList.toggle("d-none");
			return;
		}

		const btnCancelarCambio = e.target.closest(".btn-cancelar-cambio-tipo");
		if (btnCancelarCambio) {
			const idDoc = btnCancelarCambio.dataset.iddoc;
			const formEl = document.getElementById(`ct-form-${idDoc}`);
			if (formEl) formEl.classList.add("d-none");
			return;
		}

		const btnConfirmarCambio = e.target.closest(".btn-confirmar-cambio-tipo");
		if (btnConfirmarCambio) {
			const idDoc = btnConfirmarCambio.dataset.iddoc;
			const selEl = document.getElementById(`ct-select-${idDoc}`);
			const nuevoTipoId = selEl?.value;
			if (!nuevoTipoId) return;
			btnConfirmarCambio.disabled = true;
			await cambiarTipoDocGenerico(idDoc, parseInt(nuevoTipoId), refreshFn);
			btnConfirmarCambio.disabled = false;
			return;
		}

		// Cambio 2: Eliminar documento
		const btnEliminar = e.target.closest(".btn-eliminar-doc");
		if (btnEliminar) {
			const idDoc = btnEliminar.dataset.iddoc;
			const obsExistente = btnEliminar.dataset.obs || "";
			btnEliminar.disabled = true;
			await eliminarDocGenerico(idDoc, obsExistente, refreshFn);
			btnEliminar.disabled = false;
			return;
		}
	}

	function isPdfName(name = "") {
		return String(name).toLowerCase().endsWith(".pdf");
	}

	function abrirPreviewModal({ idDoc, fileName, tipo, fechaSubida }) {
		const modalEl = $("modalPreviewDocumento");
		const body = $("prevDocBody");
		const meta = $("prevDocMeta");
		const btnDl = $("prevDocDownload");
		const btnOpen = $("prevDocOpen");
		if (!modalEl || !body) return;

		const verUrl = `/admin/documentos/ver/${idDoc}`;
		const dlUrl = `/admin/documentos/descargar/${idDoc}`;

		if (meta) {
			const parts = [];
			if (tipo) parts.push(tipo);
			if (fileName) parts.push(fileName);
			if (fechaSubida) parts.push("Subido: " + fechaSubida);
			meta.textContent = parts.join(" · ") || "—";
		}

		if (btnDl) btnDl.href = dlUrl;
		if (btnOpen) btnOpen.href = verUrl;

		// render
		body.innerHTML = "";

		if (isPdfName(fileName || "")) {
			body.innerHTML = `<iframe src="${verUrl}" style="width:100%;height:100%;border:0;background:#fff" title="Vista previa PDF"></iframe>`;
		} else if (isImageName(fileName || "")) {
			body.innerHTML = `
		      <div class="w-100 h-100 d-flex align-items-center justify-content-center">
		        <img src="${verUrl}" alt="Vista previa" style="max-width:100%;max-height:100%;object-fit:contain;">
		      </div>
		    `;
		} else {
			body.innerHTML = `
		      <div class="w-100 h-100 d-flex align-items-center justify-content-center text-white text-center p-4">
		        <div>
		          <div class="mb-2"><i class="bi bi-file-earmark-text" style="font-size:2rem;"></i></div>
		          <div>No hay vista previa para este formato.</div>
		          <div class="small opacity-75">Puedes descargarlo o abrirlo en otra pestaña.</div>
		        </div>
		      </div>
		   	`;
		}

		bootstrap.Modal.getOrCreateInstance(modalEl).show();
	}

	function parseYmdFromFecha(fechaSubida) {
		// tu fechaSubida viene como string, a veces "2026-01-31 10:15" o ISO.
		const s = String(fechaSubida || "").trim();
		if (!s) return null;
		// toma los primeros 10 caracteres si parecen yyyy-mm-dd
		const ymd = s.substring(0, 10);
		return /^\d{4}-\d{2}-\d{2}$/.test(ymd) ? ymd : null;
	}

	function aplicarFiltrosDocs(prefix) {
		const selTipo = $(`${prefix}docsFilterTipo`);
		const desdeEl = $(`${prefix}docsDesde`);
		const hastaEl = $(`${prefix}docsHasta`);
		const list = $(`${prefix}docsList`);
		if (!list) return;

		const tipo = (selTipo?.value || "").trim().toUpperCase();
		const desde = (desdeEl?.value || "").trim(); // yyyy-mm-dd
		const hasta = (hastaEl?.value || "").trim();

		const rows = list.querySelectorAll(".doc-row");
		rows.forEach(r => {
			const t = String(r.dataset.tipo || "").toUpperCase();
			const ymd = parseYmdFromFecha(r.dataset.fecha || "");

			let ok = true;

			if (tipo && t !== tipo) ok = false;

			if (ok && (desde || hasta)) {
				if (!ymd) ok = false;
				if (ok && desde && ymd < desde) ok = false;
				if (ok && hasta && ymd > hasta) ok = false;
			}

			r.style.display = ok ? "" : "none";
		});
	}

	function wireDocsFilters(prefix) {
		$(`${prefix}docsFilterTipo`)?.addEventListener("change", () => aplicarFiltrosDocs(prefix));
		$(`${prefix}docsDesde`)?.addEventListener("change", () => aplicarFiltrosDocs(prefix));
		$(`${prefix}docsHasta`)?.addEventListener("change", () => aplicarFiltrosDocs(prefix));

		$(`${prefix}docsClear`)?.addEventListener("click", () => {
			const a = $(`${prefix}docsFilterTipo`);
			const d = $(`${prefix}docsDesde`);
			const h = $(`${prefix}docsHasta`);
			if (a) a.value = "";
			if (d) d.value = "";
			if (h) h.value = "";
			aplicarFiltrosDocs(prefix);
		});
	}

	function isImageName(name = "") {
		const s = String(name).toLowerCase();
		return s.endsWith(".jpg") || s.endsWith(".jpeg") || s.endsWith(".png") || s.endsWith(".webp") || s.endsWith(".gif");
	}

	function ensureDocsPreviewStyles() {
		const id = "admin-docs-preview-styles";
		if (document.getElementById(id)) return;
		const st = document.createElement("style");
		st.id = id;
		st.textContent = `
	    .docs-split { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
	    .docs-preview {
	      border: 1px solid rgba(0,0,0,.12);
	      border-radius: 10px;
	      background: #fff;
	      min-height: 420px;
	      overflow: hidden;
	      display:flex;
	      align-items:center;
	      justify-content:center;
	    }
	    .docs-preview iframe { width: 100%; height: 520px; border: 0; }
	    .docs-preview img { max-width: 100%; max-height: 520px; object-fit: contain; display:block; }
	    .docs-list .doc-row { border-bottom: 1px solid rgba(0,0,0,.08); padding: 10px 0; }
	    .docs-list .doc-row:last-child { border-bottom: none; }
		
		.docs-list { max-height: 380px; overflow:auto; padding-right: 6px; }
		.docs-filters { display:flex; gap:8px; flex-wrap:wrap; align-items:end; margin-bottom:10px; }
		.docs-filters .form-control, .docs-filters .form-select { max-width: 240px; }
		.text-truncate-1 { max-width: 420px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; display:block; }

		
	  `;
		document.head.appendChild(st);
	}

	function renderUploaderBlock({ tipos = [], nombre = "", prefix = "" }) {
		const options = (tipos || [])
			.map(t => `
	      <option value="${escapeHtml(String(t.idTipoDocumento ?? t.id ?? ""))}">
	        ${escapeHtml(String(t.descripcion ?? t.nombre ?? ""))}
	      </option>
	    `).join("");

		return `
	    <div class="border rounded p-3 mb-3">
	      <div class="d-flex justify-content-between align-items-start gap-2">
	        <div>
	          <strong>Subir documento como admin</strong><br>
	          <small class="text-muted">Se subirá para: ${escapeHtml(nombre || "")}</small>
	        </div>
	      </div>

	      <div class="row g-2 mt-2">
	        <div class="col-md-6">
	          <select class="form-select form-select-sm" id="${prefix}tipoDocumentoSelect">
	            <option value="">-- Selecciona tipo --</option>
	            ${options}
	          </select>
	        </div>
	        <div class="col-md-6">
	          <input class="form-control form-control-sm" type="file" id="${prefix}fileInput" accept=".pdf,image/*">
	        </div>
	        <div class="col-12 d-flex gap-2 align-items-center mt-1">
	          <button class="btn btn-sm btn-primary" id="${prefix}btnSubirDoc">
	            <i class="bi bi-upload"></i> Subir
	          </button>
	          <div id="${prefix}uploadMsg" class="small text-muted"></div>
	        </div>
	      </div>
	    </div>
	  `;
	}

	function renderDocsUI({ docs = [], tipos = [], nombre = "", prefix = "", previewId = "", listId = "" }) {
		ensureDocsPreviewStyles();

		const uploader = renderUploaderBlock({ tipos, nombre, prefix });

		const filtrosHtml = `
	    <div class="docs-filters">
	      <div>
	        <label class="form-label form-label-sm mb-1">Tipo</label>
	        <select class="form-select form-select-sm" id="${prefix}docsFilterTipo">
	          <option value="">Todos</option>
	          ${(tipos || []).map(t =>
			`<option value="${escapeAttr(t.descripcion || "")}">${escapeHtml(t.descripcion || "")}</option>`
		).join("")}
	        </select>
	      </div>

	      <div>
	        <label class="form-label form-label-sm mb-1">Desde</label>
	        <input type="date" class="form-control form-control-sm" id="${prefix}docsDesde">
	      </div>

	      <div>
	        <label class="form-label form-label-sm mb-1">Hasta</label>
	        <input type="date" class="form-control form-control-sm" id="${prefix}docsHasta">
	      </div>

	      <div class="ms-auto">
	        <button class="btn btn-sm btn-outline-secondary" type="button" id="${prefix}docsClear">
	          <i class="bi bi-eraser me-1"></i> Limpiar
	        </button>
	      </div>
	    </div>
	  `;

		const listRows = (docs || []).map((doc) => {
			const estado = String(doc.estadoRevision || "SUBIDO").toUpperCase();
			const esEliminado = estado === "ELIMINADO" || !!doc.esEliminado;
			const badge =
				estado === "APROBADO" ? "bg-success" :
					estado === "RECHAZADO" ? "bg-danger" :
						estado === "ELIMINADO" ? "bg-secondary" :
							"bg-warning text-dark";

			const vence = doc.fechaVencimiento ? ` · Vence: ${escapeHtml(doc.fechaVencimiento)}` : "";
			const obs = doc.observacion
				? `<div class="text-muted"><small>Obs: ${escapeHtml(doc.observacion)}</small></div>`
				: "";

			// Docs eliminados: mostrar solo info histórica, sin acciones operativas
			if (esEliminado) {
				const fileName = doc.nombreArchivo || "";
				return `
      <div class="doc-row doc-row-eliminado"
           data-tipo="${escapeAttr(doc.tipo || "")}"
           data-fecha="${escapeAttr(doc.fechaSubida || "")}"
           style="opacity:.6;background:#f9f9f9;border-left:3px solid #aaa;padding-left:8px;">
        <div class="d-flex justify-content-between align-items-start gap-2">
          <div class="pe-2">
            <strong>${escapeHtml(doc.tipo || "—")}</strong>
            <span class="badge bg-secondary ms-2">ELIMINADO</span><br>
            <small class="text-muted">${escapeHtml(fileName)} · Subido el ${escapeHtml(doc.fechaSubida || "")}</small>
            ${obs}
          </div>
          <div class="text-muted small fst-italic pt-1">Archivo eliminado</div>
        </div>
      </div>`;
			}

			const tipoId = doc.idTipoDocumento;
			const esRevisable = doc.esBoleta || tipoId === 2 || tipoId === 4 || tipoId === 6 || tipoId === 7;
			const accionesBoleta = esRevisable ? `
				  <div class="mt-2 d-flex flex-wrap gap-2 align-items-center">
				    <button class="btn btn-sm btn-success btn-aprobar-doc" data-iddoc="${doc.idDocumento}">Aprobar</button>
				    <button class="btn btn-sm btn-danger btn-rechazar-doc" data-iddoc="${doc.idDocumento}">Rechazar</button>
				    ${doc.esBoleta ? `
				    <button
				      type="button"
				      class="btn btn-sm btn-outline-primary btn-boleta-dato"
				      data-iddoc="${doc.idDocumento}"
				      data-idpersona="${escapeAttr(String(window.__seg_idPersonaActual || docsClienteActual || docsPersonaActual || ""))}"
				      data-cliente="${escapeAttr(nombre || "")}">
				      <i class="bi bi-receipt-cutoff me-1"></i> Datos boleta
				    </button>
				    <span class="badge text-bg-secondary d-none"
				          data-boletabadge="1"
				          data-iddoc="${doc.idDocumento}">
				      —
				    </span>
				    ` : ""}
				  </div>
			` : "";

			const tipoOptions = (tipos || []).map(tp =>
				`<option value="${escapeAttr(String(tp.idTipoDocumento ?? ""))}" ${tp.idTipoDocumento === tipoId ? "selected" : ""}>${escapeHtml(tp.descripcion ?? "")}</option>`
			).join("");

			const accionesAdmin = `
				<div class="mt-2 d-flex flex-wrap gap-1 align-items-center">
				  <button class="btn btn-sm btn-outline-warning btn-cambiar-tipo-doc"
				    data-iddoc="${doc.idDocumento}" title="Cambiar tipo de documento">
				    <i class="bi bi-tags me-1"></i> Cambiar tipo
				  </button>
				  <button class="btn btn-sm btn-outline-danger btn-eliminar-doc"
				    data-iddoc="${doc.idDocumento}"
				    data-obs="${escapeAttr(doc.observacion || "")}"
				    title="Eliminar documento (físico + lógico)">
				    <i class="bi bi-trash3 me-1"></i> Eliminar
				  </button>
				</div>
				<div class="cambiar-tipo-inline d-none mt-2" id="ct-form-${doc.idDocumento}">
				  <div class="d-flex gap-2 align-items-center flex-wrap">
				    <select class="form-select form-select-sm" style="max-width:220px;" id="ct-select-${doc.idDocumento}">
				      ${tipoOptions}
				    </select>
				    <button class="btn btn-sm btn-primary btn-confirmar-cambio-tipo" data-iddoc="${doc.idDocumento}">Guardar</button>
				    <button class="btn btn-sm btn-secondary btn-cancelar-cambio-tipo" data-iddoc="${doc.idDocumento}">Cancelar</button>
				  </div>
				</div>
			`;

			const fileName = doc.nombreArchivo || "";
			const canPreview = isPdfName(fileName) || isImageName(fileName);

			return `
	      <div class="doc-row"
	           data-tipo="${escapeAttr(doc.tipo || "")}"
	           data-fecha="${escapeAttr(doc.fechaSubida || "")}">
	        <div class="d-flex justify-content-between align-items-start gap-2">
	          <div class="pe-2" style="flex:1;">
	            <strong>${escapeHtml(doc.tipo || "—")}</strong>
	            <span class="badge ${badge} ms-2">${escapeHtml(estado)}</span><br>
	            <small class="text-muted">
	              ${escapeHtml(fileName)} · Subido el ${escapeHtml(doc.fechaSubida || "")}${vence}
	            </small>
	            ${obs}
	            ${accionesBoleta}
	            ${accionesAdmin}
	          </div>

	          <div class="d-flex flex-column gap-2">
	            ${canPreview ? `
	              <button class="btn btn-sm btn-outline-secondary btn-ver-doc"
	                data-iddoc="${doc.idDocumento}"
	                data-fname="${escapeAttr(fileName)}"
	                data-tipo="${escapeAttr(doc.tipo || "")}"
	                data-fecha="${escapeAttr(doc.fechaSubida || "")}">
	                <i class="bi bi-eye me-1"></i> Ver
	              </button>
	            ` : `
	              <button class="btn btn-sm btn-outline-secondary" disabled title="Sin vista previa para este formato">
	                <i class="bi bi-eye-slash me-1"></i> Ver
	              </button>
	            `}

	            <a class="btn btn-sm btn-outline-primary" href="/admin/documentos/descargar/${doc.idDocumento}" target="_blank" rel="noopener">
	              <i class="bi bi-download me-1"></i> Descargar
	            </a>
	          </div>
	        </div>
	      </div>
	    `;
		}).join("");

		const listHtml = (docs && docs.length)
			? listRows
			: `<p class="text-muted mb-0">Este cliente aún no tiene documentos cargados.</p>`;

		return `
	    ${uploader}
	    ${filtrosHtml}
		<div class="docs-list" id="${listId}">
		  ${listHtml}
		</div>
	  `;
	}

	function setPreview(previewEl, { idDoc, fileName }) {
		if (!previewEl) return;

		const url = `/admin/documentos/ver/${idDoc}`;
		const safeName = String(fileName || "");

		// reset
		previewEl.innerHTML = `
	    <div class="d-flex flex-column align-items-center py-3">
	      <div class="spinner-border spinner-border-sm mb-2" role="status"></div>
	      <small class="text-muted">Cargando vista previa...</small>
	    </div>
	  `;

		if (isPdfName(safeName)) {
			previewEl.innerHTML = `<iframe src="${url}" title="Vista previa PDF"></iframe>`;
			return;
		}

		if (isImageName(safeName)) {
			previewEl.innerHTML = `<img src="${url}" alt="Vista previa" />`;
			return;
		}

		previewEl.innerHTML = `
	    <div class="text-muted small text-center px-3">
	      No hay vista previa para este formato. Descárgalo para verlo.
	    </div>
	  `;
	}

	async function recargarDocsModalRegistros() {
		const modalDocsBody = $("modalDocsAdminBody");
		if (!docsClienteActual || !modalDocsBody) return;

		modalDocsBody.innerHTML = `
		    <div class="d-flex flex-column align-items-center py-3">
		      <div class="spinner-border spinner-border-sm mb-2" role="status"></div>
		      <small>Cargando documentos de ${escapeHtml(docsNombreActual)}...</small>
		    </div>
		`;

		try {
			const data = await fetchJson(`/api/documentos/cliente/${docsClienteActual}`);

			modalDocsBody.innerHTML = renderDocsUI({
				docs: Array.isArray(data) ? data : [],
				tipos: tiposDocumentoCache || [],
				nombre: docsNombreActual || "",
				prefix: "reg_",
				listId: "reg_docsList",
				previewId: "reg_docsPreview",
			});

			wireDocsFilters("reg_"); // o "usr_" / "seg_"

		} catch (err) {
			console.error(err);
			modalDocsBody.innerHTML = `<p class="text-danger mb-0">No se pudieron cargar los documentos.</p>`;
		}
	}

	async function asegurarTiposDocumentoRegistros() {
		if (tiposDocumentoCache) return;
		try {
			const list = await fetchJson("/api/tipos-documento");
			tiposDocumentoCache = Array.isArray(list) ? list : [];
		} catch (err) {
			console.error("No se pudieron cargar tipos de documento:", err);
			tiposDocumentoCache = [];
		}
	}

	async function asegurarTiposDocumentoUsuario() {
		if (tiposDocumentoCacheUsers) return;
		try {
			const list = await fetchJson("/api/tipos-documento");
			tiposDocumentoCacheUsers = Array.isArray(list) ? list : [];
		} catch (err) {
			console.error("No se pudieron cargar tipos de documento:", err);
			tiposDocumentoCacheUsers = [];
		}
	}

	// Render dentro del seguimiento
	async function recargarDocsEnSeguimiento() {
		const body = $("segDocsBody");
		const idPersona = window.__seg_idPersonaActual;
		const nombre = $("seg_cliente")?.value || "";

		if (!body || !idPersona) return;

		body.innerHTML = `
	    <div class="d-flex flex-column align-items-center py-3">
	      <div class="spinner-border spinner-border-sm mb-2" role="status"></div>
	      <small>Cargando documentos...</small>
	    </div>
	  `;

		try {
			// usamos el cache de tipos de "registros" (puedes usar users si quieres, es el mismo endpoint)
			await asegurarTiposDocumentoRegistros();

			const docs = await fetchJson(`/api/documentos/cliente/${idPersona}`);

			body.innerHTML = renderDocsUI({
				docs: Array.isArray(docs) ? docs : [],
				tipos: tiposDocumentoCache || [],
				nombre,
				prefix: "seg_",
				listId: "seg_docsList",
				previewId: "seg_docsPreview",
			});

			wireDocsFilters("seg_"); // o "usr_" / "seg_"

		} catch (e) {
			console.error(e);
			body.innerHTML = `<p class="text-danger mb-0">No se pudieron cargar los documentos.</p>`;
		}
	}

	async function subirDocAdminGeneric({ prefix, getIdPersona, refreshFn }, btnSubir) {
		const sel = $(`${prefix}tipoDocumentoSelect`);
		const fileInput = $(`${prefix}fileInput`);
		const msg = $(`${prefix}uploadMsg`);

		const tipoId = sel?.value;
		const file = fileInput?.files && fileInput.files[0];

		if (!tipoId) { if (msg) msg.textContent = "Selecciona un tipo de documento."; return; }
		if (!file) { if (msg) msg.textContent = "Selecciona un archivo."; return; }

		const idPersona = getIdPersona?.();
		if (!idPersona) { if (msg) msg.textContent = "No se encontró idPersona."; return; }

		btnSubir.disabled = true;
		if (msg) msg.textContent = "Subiendo...";

		const fd = new FormData();
		fd.append("idPersona", idPersona);
		fd.append("tipoDocumentoId", tipoId);
		fd.append("archivo", file);

		try {
			const resp = await fetch("/admin/documentos/subir", { method: "POST", body: fd });
			if (!resp.ok) {
				const t = await resp.text().catch(() => "");
				throw new Error(t || `HTTP ${resp.status}`);
			}

			if (msg) msg.textContent = "Documento subido correctamente.";
			if (fileInput) fileInput.value = "";
			if (sel) sel.value = "";

			await refreshFn?.();
		} catch (err) {
			console.error(err);
			if (msg) msg.textContent = "Error al subir: " + (err?.message || "revisa consola");
		} finally {
			btnSubir.disabled = false;
		}
	}

	async function aprobarBoletaDesdeDocs(idDoc, refreshFn) {
		try {
			const resp = await fetch(`/admin/documentos/boleta/${idDoc}/aprobar`, { method: "POST" });
			if (!resp.ok) throw new Error("No se pudo aprobar");
			await resp.json().catch(() => null);
			await refreshFn();
		} catch (err) {
			console.error(err);
			toastAlert("Error al aprobar boleta");
		}
	}

	async function rechazarBoletaDesdeDocs(idDoc, refreshFn) {
		const motivo = prompt("Motivo de rechazo (obligatorio):");
		if (!motivo || !motivo.trim()) return;

		try {
			const resp = await fetch(`/admin/documentos/boleta/${idDoc}/rechazar`, {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({ observacion: motivo.trim() }),
			});
			if (!resp.ok) throw new Error("No se pudo rechazar");
			await resp.json().catch(() => null);
			await refreshFn();
		} catch (err) {
			console.error(err);
			toastAlert("Error al rechazar boleta");
		}
	}

	async function aprobarDocGenerico(idDoc, refreshFn) {
		try {
			const resp = await fetch(`/admin/documentos/${idDoc}/aprobar`, { method: "POST" });
			if (!resp.ok) throw new Error("No se pudo aprobar");
			await resp.json().catch(() => null);
			await refreshFn();
		} catch (err) {
			console.error(err);
			toastAlert("Error al aprobar documento");
		}
	}

	async function rechazarDocGenerico(idDoc, refreshFn) {
		const motivo = prompt("Motivo de rechazo (obligatorio):");
		if (!motivo || !motivo.trim()) return;

		try {
			const resp = await fetch(`/admin/documentos/${idDoc}/rechazar`, {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({ observacion: motivo.trim() }),
			});
			if (!resp.ok) throw new Error("No se pudo rechazar");
			await resp.json().catch(() => null);
			await refreshFn();
		} catch (err) {
			console.error(err);
			toastAlert("Error al rechazar documento");
		}
	}

	// Cambio 1: Cambiar tipo de un documento
	async function cambiarTipoDocGenerico(idDoc, nuevoTipoId, refreshFn) {
		try {
			const resp = await fetch(`/admin/documentos/${idDoc}/cambiar-tipo`, {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({ nuevoTipoId }),
			});
			if (!resp.ok) {
				const msg = await resp.text().catch(() => "");
				throw new Error(msg || `HTTP ${resp.status}`);
			}
			await refreshFn();
		} catch (err) {
			console.error(err);
			toastAlert("Error al cambiar tipo: " + (err?.message || "revisa consola"));
		}
	}

	// Cambio 2: Eliminar documento (físico + lógico)
	async function eliminarDocGenerico(idDoc, obsExistente, refreshFn) {
		if (!confirm("¿Eliminar este documento? Se borrará el archivo del servidor y no podrá recuperarse.")) return;

		// Si no hay observación previa, pedirla al admin
		let observacion = (obsExistente || "").trim();
		if (!observacion) {
			observacion = prompt("Observación de eliminación (visible para el usuario, obligatorio):");
			if (!observacion || !observacion.trim()) return;
			observacion = observacion.trim();
		}

		try {
			const resp = await fetch(`/admin/documentos/${idDoc}/eliminar`, {
				method: "POST",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify({ observacion }),
			});
			if (!resp.ok) {
				const msg = await resp.text().catch(() => "");
				throw new Error(msg || `HTTP ${resp.status}`);
			}
			await refreshFn();
		} catch (err) {
			console.error(err);
			toastAlert("Error al eliminar documento: " + (err?.message || "revisa consola"));
		}
	}

	// ========================================== USUARIOS ==========================================
	async function cargarUsuariosResumen() {
		const loader = $("userLoader");
		show(loader, true);

		try {
			const data = await fetchJson("/api/admin/usuarios/resumen");
			usuariosData = Array.isArray(data) ? data : [];
			userPage = 1;
			aplicarFiltrosUsuarios();
		} catch (err) {
			console.error(err);
			const empty = $("userEmptyState");
			if (empty) {
				empty.textContent = "Ocurrió un error al cargar usuarios.";
				show(empty, true);
			}
		} finally {
			show(loader, false);
		}
	}

	function aplicarFiltrosUsuarios() {
		const q = ($("userSearchInput")?.value || "").toLowerCase().trim();
		const estado = $("userFilterEstado")?.value || "";
		const boleta = $("userFilterBoleta")?.value || "";

		usuariosFiltrados = (usuariosData || []).filter((u) => {
			const dni = (u.dni || "").toLowerCase();
			const nombre = `${u.nombres || ""} ${u.apellidos || ""}`.toLowerCase();
			const correo = (u.correo || "").toLowerCase();

			const matchQ = !q || dni.includes(q) || nombre.includes(q) || correo.includes(q);
			const matchEstado = !estado || (u.estado || "") === estado;
			const tieneBoleta = !!u.tieneBoleta;
			const matchBoleta = !boleta || (boleta === "SI" ? tieneBoleta : !tieneBoleta);

			return matchQ && matchEstado && matchBoleta;
		});

		userPage = 1;
		renderTablaUsuarios();
	}

	function badgeEstadoCuenta(estado) {
		const e = String(estado || "ACTIVO").toUpperCase();
		if (e === "INACTIVO") return `<span class="badge bg-secondary badge-estado">INACTIVO</span>`;
		return `<span class="badge bg-success badge-estado">ACTIVO</span>`;
	}

	function renderDocsIndicator(docCount, tieneBoleta, boletaEstado) {
		const n = Number(docCount || 0);
		const boleta = tieneBoleta ? "✅" : "❌";
		const est = boletaEstado ? ` <span class="text-muted">(${escapeHtml(boletaEstado)})</span>` : "";
		return `<span class="fw-semibold">${n} docs</span> · Boleta: ${boleta}${est}`;
	}

	function renderTablaUsuarios() {
		const tbody = $("tbody-usuarios");
		const empty = $("userEmptyState");
		if (!tbody) return;

		tbody.innerHTML = "";

		if (!usuariosFiltrados || usuariosFiltrados.length === 0) {
			show(empty, true);
			renderPaginacionUsuarios(0);
			return;
		}
		show(empty, false);

		const start = (userPage - 1) * userRowsPerPage;
		const end = start + userRowsPerPage;
		const pageData = usuariosFiltrados.slice(start, end);

		pageData.forEach((u) => {
			const nombre = `${u.nombres || ""} ${u.apellidos || ""}`.trim();
			const estadoBadge = badgeEstadoCuenta(u.estado);
			const docsTxt = renderDocsIndicator(u.docCount, u.tieneBoleta, u.boletaEstado);
			const ultima = formatDateTime(u.ultimaActividad);

			const row = `
				<tr>
					<td>${escapeHtml(u.dni || "")}</td>
					<td>${escapeHtml(nombre)}</td>
					<td>${escapeHtml(u.correo || "")}</td>
					<td>${escapeHtml(u.telefono || "")}</td>
					<td>${estadoBadge}</td>
					<td>${docsTxt}</td>
					<td>${escapeHtml(ultima)}</td>
					<td class="text-end">
						<div class="d-flex gap-2 justify-content-end flex-wrap">
							<button class="btn btn-sm btn-outline-primary btn-user-edit"
								data-idusuario="${escapeAttr(u.idUsuario)}">
								<i class="bi bi-pencil-square"></i> Ver/Editar
							</button>

							<button class="btn btn-sm btn-outline-secondary btn-user-docs"
								data-idpersona="${escapeAttr(u.idPersona)}"
								data-nombre="${escapeAttr(nombre)}">
								<i class="bi bi-folder2-open"></i> Docs
							</button>

							<button class="btn btn-sm btn-outline-dark btn-user-regs"
								data-idusuario="${escapeAttr(u.idUsuario)}"
								data-nombre="${escapeAttr(nombre)}">
								<i class="bi bi-journal-text"></i> Cursos
							</button>
						</div>
					</td>
				</tr>
			`;
			tbody.insertAdjacentHTML("beforeend", row);
		});

		renderPaginacionUsuarios(usuariosFiltrados.length);
	}

	function renderPaginacionUsuarios(totalRows) {
		const pag = $("userPaginacion");
		if (!pag) return;
		pag.innerHTML = "";

		const totalPages = Math.ceil(totalRows / userRowsPerPage) || 1;
		const maxVisible = 2;

		pag.insertAdjacentHTML(
			"beforeend",
			`
				<li class="page-item ${userPage === 1 ? "disabled" : ""}">
					<button class="page-link" type="button" onclick="goToUserPage(${userPage - 1})">«</button>
				</li>
			`
		);

		addPage(1);
		if (userPage > maxVisible + 2) addDots();

		const start = Math.max(2, userPage - maxVisible);
		const end = Math.min(totalPages - 1, userPage + maxVisible);
		for (let i = start; i <= end; i++) addPage(i);

		if (userPage < totalPages - maxVisible - 1) addDots();
		if (totalPages > 1) addPage(totalPages);

		pag.insertAdjacentHTML(
			"beforeend",
			`
				<li class="page-item ${userPage === totalPages ? "disabled" : ""}">
					<button class="page-link" type="button" onclick="goToUserPage(${userPage + 1})">»</button>
				</li>
			`
		);

		function addPage(page) {
			pag.insertAdjacentHTML(
				"beforeend",
				`
					<li class="page-item ${page === userPage ? "active" : ""}">
						<button class="page-link" type="button" onclick="goToUserPage(${page})">${page}</button>
					</li>
				`
			);
		}
		function addDots() {
			pag.insertAdjacentHTML(
				"beforeend",
				`
					<li class="page-item disabled">
						<span class="page-link">...</span>
					</li>
				`
			);
		}
	}

	window.goToUserPage = function(page) {
		const totalPages = Math.ceil((usuariosFiltrados?.length || 0) / userRowsPerPage) || 1;
		if (page < 1 || page > totalPages) return;
		userPage = page;
		renderTablaUsuarios();
	};

	// ========================================== MODAL USUARIO (EDIT) ==========================================
	async function abrirModalUsuario(idUsuario) {
		const modalEl = $("modalUsuarioAdmin");
		const msg = $("usr_msg");
		if (msg) {
			msg.className = "small mt-2 text-muted";
			msg.textContent = "";
		}

		if (!idUsuario || isNaN(Number(idUsuario))) {
			console.error("ID usuario inválido:", idUsuario);
			toastAlert("ID usuario inválido. Revisa el botón Ver/Editar (data-idusuario).");
			return;
		}

		try {
			const u = await fetchJson(`/api/admin/usuarios/${idUsuario}`);

			$("usr_idUsuario").value = u.idUsuario ?? "";
			$("usr_idPersona").value = u.idPersona ?? "";
			$("usr_dni_readonly").textContent = u.dni || "—";

			$("usr_nombres").value = u.nombres || "";
			$("usr_apellidos").value = u.apellidos || "";
			$("usr_correo").value = u.correo || "";
			$("usr_telefono").value = u.telefono || "";

			$("usr_sexo").value = u.sexo || "";
			$("usr_fecha_nacimiento").value = u.fechaNacimiento || "";
			$("usr_edad").value = calcEdad(u.fechaNacimiento);
			$("usr_estado_civil").value = u.estadoCivil || "";
			$("usr_direccion").value = u.direccion || "";
			$("usr_nivel_educativo").value = u.nivelEducativo || "";

			await asegurarCargos();
			$("usr_id_cargo").value = u.idCargo ? String(u.idCargo) : "";

			await asegurarUbigeoBase();

			// 1) Resolver depId a partir de la provincia actual
			const idProv = u.idProvincia ? parseInt(u.idProvincia) : null;
			const idDist = u.idDistrito ? parseInt(u.idDistrito) : null;

			let depId = null;
			if (idProv && Array.isArray(ubgProvinciasAll)) {
				const pinfo = ubgProvinciasAll.find(x => String(x.idProvincia) === String(idProv));
				depId = pinfo?.idDepartamento || null;
			}

			// 2) Setear departamento y cargar provincias
			$("usr_id_departamento").value = depId ? String(depId) : "";
			await cargarProvinciasPorDepartamento(depId);

			// 3) Setear provincia y cargar distritos
			$("usr_id_provincia").value = idProv ? String(idProv) : "";
			await cargarDistritosPorProvincia(idProv);

			// 4) Setear distrito
			$("usr_id_distrito").value = idDist ? String(idDist) : "";

			$("usr_estado_badge").innerHTML = badgeEstadoCuenta(u.estado);

			$("usr_updatedAt").textContent = formatDateTime(u.dateUpdate) || "—";
			$("usr_updatedBy").textContent = u.userUpdate || "—";

			const btnToggle = $("usr_btnToggleEstado");
			if (btnToggle) {
				const esActivo = (u.estado || "ACTIVO") === "ACTIVO";
				btnToggle.classList.toggle("btn-outline-danger", esActivo);
				btnToggle.classList.toggle("btn-outline-success", !esActivo);
				btnToggle.innerHTML = esActivo
					? `<i class="bi bi-slash-circle me-1"></i> Desactivar`
					: `<i class="bi bi-check-circle me-1"></i> Activar`;
			}

			new bootstrap.Modal(modalEl).show();
		} catch (err) {
			console.error("Error cargando usuario:", err);
			toastAlert("No se pudo cargar el usuario.\n" + (err?.message || ""));
		}
	}

	async function guardarUsuario() {
		const msg = $("usr_msg");
		const idUsuario = $("usr_idUsuario").value;

		const correo = ($("usr_correo").value || "").trim();
		const telefono = ($("usr_telefono").value || "").trim();

		if (correo && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(correo)) {
			if (msg) {
				msg.className = "small mt-2 text-danger";
				msg.textContent = "Correo inválido";
			}
			return;
		}
		if (telefono && !/^\d{6,15}$/.test(telefono)) {
			if (msg) {
				msg.className = "small mt-2 text-danger";
				msg.textContent = "Teléfono inválido";
			}
			return;
		}

		const payload = {
			correo,
			nombres: ($("usr_nombres").value || "").trim(),
			apellidos: ($("usr_apellidos").value || "").trim(),
			telefono,

			sexo: ($("usr_sexo").value || "").trim(),

			idProvincia: parseInt($("usr_id_provincia").value || "0") || null,
			idDistrito: parseInt($("usr_id_distrito").value || "0") || null,
			idCargo: parseInt($("usr_id_cargo").value || "0") || null,

			fechaNacimiento: ($("usr_fecha_nacimiento").value || "").trim() || null,
			estadoCivil: ($("usr_estado_civil").value || "").trim(),
			direccion: ($("usr_direccion").value || "").trim(),
			nivelEducativo: ($("usr_nivel_educativo").value || "").trim()
		};

		const btn = $("usr_btnGuardar");
		if (btn) btn.disabled = true;
		if (msg) {
			msg.className = "small mt-2 text-muted";
			msg.textContent = "Guardando...";
		}

		try {
			const resp = await fetch(`/api/admin/usuarios/${idUsuario}`, {
				method: "PUT",
				headers: { "Content-Type": "application/json" },
				body: JSON.stringify(payload),
			});
			if (!resp.ok) {
				const t = await resp.text().catch(() => "");
				throw new Error(t || `HTTP ${resp.status}`);
			}

			const updated = await resp.json().catch(() => null);

			if (msg) {
				msg.className = "small mt-2 text-success";
				msg.textContent = "Datos actualizados correctamente";
			}

			const data = await fetchJson("/api/admin/usuarios/resumen");
			usuariosData = Array.isArray(data) ? data : [];
			aplicarFiltrosUsuarios();

			if (updated) syncRegistrosFromUsuario(updated);
		} catch (err) {
			console.error(err);
			if (msg) {
				msg.className = "small mt-2 text-danger";
				msg.textContent = "No se pudo actualizar: " + (err.message || "");
			}
		} finally {
			if (btn) btn.disabled = false;
		}
	}

	async function toggleEstadoUsuario() {
		const idUsuario = $("usr_idUsuario").value;
		const btn = $("usr_btnToggleEstado");
		const msg = $("usr_msg");

		if (btn) btn.disabled = true;
		if (msg) {
			msg.className = "small mt-2 text-muted";
			msg.textContent = "Actualizando estado...";
		}

		try {
			const res = await fetchJson(`/api/admin/usuarios/${idUsuario}/toggle-estado`, { method: "POST" });

			$("usr_estado_badge").innerHTML = badgeEstadoCuenta(res.estado);

			const esActivo = res.estado === "ACTIVO";
			btn.classList.toggle("btn-outline-danger", esActivo);
			btn.classList.toggle("btn-outline-success", !esActivo);
			btn.innerHTML = esActivo
				? `<i class="bi bi-slash-circle me-1"></i> Desactivar`
				: `<i class="bi bi-check-circle me-1"></i> Activar`;

			if (msg) {
				msg.className = "small mt-2 text-success";
				msg.textContent = "Estado actualizado";
			}

			const data = await fetchJson("/api/admin/usuarios/resumen");
			usuariosData = Array.isArray(data) ? data : [];
			aplicarFiltrosUsuarios();
		} catch (err) {
			console.error(err);
			if (msg) {
				msg.className = "small mt-2 text-danger";
				msg.textContent = "No se pudo actualizar estado";
			}
		} finally {
			if (btn) btn.disabled = false;
		}
	}

	// ========================================== DOCS (USUARIOS) ==========================================
	function ensureModalDocsUsuarioBodyExists() {
		const modal = $("modalDocsUsuarioAdmin");
		if (!modal) return null;

		let body = $("modalDocsUsuarioAdminBody");
		if (body) return body;

		const content = modal.querySelector(".modal-content");
		if (!content) return null;

		body = document.createElement("div");
		body.className = "modal-body";
		body.id = "modalDocsUsuarioAdminBody";
		content.appendChild(body);

		return body;
	}

	async function recargarDocsUsuario() {
		const body = ensureModalDocsUsuarioBodyExists();
		if (!docsPersonaActual || !body) return;

		body.innerHTML = `
		    <div class="d-flex flex-column align-items-center py-3">
		      <div class="spinner-border spinner-border-sm mb-2" role="status"></div>
		      <small>Cargando documentos de ${escapeHtml(docsNombrePersonaActual)}...</small>
		    </div>
		`;

		try {
			const data = await fetchJson(`/api/documentos/cliente/${docsPersonaActual}`);

			body.innerHTML = renderDocsUI({
				docs: Array.isArray(data) ? data : [],
				tipos: tiposDocumentoCacheUsers || [],
				nombre: docsNombrePersonaActual || "",
				prefix: "usr_",
				listId: "usr_docsList",
				previewId: "usr_docsPreview",
			});

			wireDocsFilters("usr_"); // o "usr_" / "seg_"

		} catch (err) {
			console.error(err);
			body.innerHTML = `<p class="text-danger mb-0">No se pudieron cargar los documentos.</p>`;
		}
	}

	async function abrirModalDocsUsuario() {
		const modalEl = $("modalDocsUsuarioAdmin");
		if (!modalEl) return;

		new bootstrap.Modal(modalEl).show();

		if (!tiposDocumentoCacheUsers) {
			try {
				const list = await fetchJson("/api/tipos-documento");
				tiposDocumentoCacheUsers = Array.isArray(list) ? list : [];
			} catch (err) {
				console.error(err);
				tiposDocumentoCacheUsers = [];
			}
		}
		await recargarDocsUsuario();
	}

	// ========================================== MODAL REGISTROS DE USUARIO ==========================================
	async function abrirModalRegistrosUsuario(idUsuario, nombre) {
		const modalEl = $("modalCursosUsuarioAdmin");
		const body = $("modalCursosUsuarioAdminBody");
		if (!modalEl || !body) return;

		new bootstrap.Modal(modalEl).show();

		body.innerHTML = `
			<div class="d-flex flex-column align-items-center py-3">
				<div class="spinner-border spinner-border-sm mb-2" role="status"></div>
				<small>Cargando inscripciones de ${escapeHtml(nombre)}...</small>
			</div>
		`;

		try {
			const list = await fetchJson(`/api/admin/usuarios/${idUsuario}/registros`);

			if (!Array.isArray(list) || list.length === 0) {
				body.innerHTML = `<p class="text-muted mb-0">Este usuario no tiene inscripciones registradas.</p>`;
				return;
			}

			const rows = list
				.map(
					(x) => `
						<tr>
							<td>${escapeHtml(x.campania || "—")}</td>
							<td>${escapeHtml(x.curso || "—")}</td>
							<td>${escapeHtml(formatDateTime(x.fecha) || "")}</td>
							<td>${escapeHtml(x.estado || "—")}</td>
						</tr>
					`
				)
				.join("");

			body.innerHTML = `
				<div class="table-responsive">
					<table class="table table-sm table-hover mb-0">
						<thead>
							<tr>
								<th>Campaña</th>
								<th>Curso</th>
								<th>Fecha</th>
								<th>Estado</th>
							</tr>
						</thead>
						<tbody>${rows}</tbody>
					</table>
				</div>
			`;
		} catch (err) {
			console.error(err);
			body.innerHTML = `<p class="text-danger mb-0">No se pudieron cargar las inscripciones.</p>`;
		}
	}


	// ========================================== EVENTS (DOMContentLoaded) ==========================================
	document.addEventListener("DOMContentLoaded", () => {
		// ====== estilos semáforo (suave) ======
		(() => {
			const id = "admin-semaforo-styles";
			if (document.getElementById(id)) return;
			const st = document.createElement("style");
			st.id = id;
			st.textContent = `
				.row-semaforo-rojo { background: rgba(220, 53, 69, 0.08); }
				.row-semaforo-amarillo { background: rgba(255, 193, 7, 0.10); }
				.row-semaforo-verde { background: rgba(25, 135, 84, 0.08); }
			`;
			document.head.appendChild(st);
		})();

		// Sidebar / Menú (desktop)
		$("btnRegistros")?.addEventListener("click", () => setActiveTab("REG"));
		$("btnUsuarios")?.addEventListener("click", () => setActiveTab("USR"));
		$("btnReportes")?.addEventListener("click", () => setActiveTab("REP"));
		$("btnImport")?.addEventListener("click", () => setActiveTab("IMP"));
		$("btnAsistencia")?.addEventListener("click", () => setActiveTab("ASI"));
		$("btnDocs")?.addEventListener("click", () => setActiveTab("DOC"));
		$("btnGrupos")?.addEventListener("click", () => setActiveTab("GRP"));
		$("btnDash")?.addEventListener("click", () => setActiveTab("DSH"));
		$("btnCertificacion")?.addEventListener("click", () => setActiveTab("CERT"));
		$("btnGestionDocumental")?.addEventListener("click", () => setActiveTab("GDOC"));
		$("btnMatriculas")?.addEventListener("click", () => setActiveTab("MAT"));
		$("btnEmpresas")?.addEventListener("click", () => setActiveTab("EMPR"));
		$("btnScorm")?.addEventListener("click", () => setActiveTab("SCORM"));
		$("btnComunicaciones")?.addEventListener("click", () => setActiveTab("COM"));
		$("btnTareasAlamo")?.addEventListener("click", () => setActiveTab("TAREAS_ALAMO"));

		// Sidebar / Menú (móvil)
		$("btnRegistrosMobile")?.addEventListener("click", () => setActiveTab("REG"));
		$("btnUsuariosMobile")?.addEventListener("click", () => setActiveTab("USR"));
		$("btnReportesMobile")?.addEventListener("click", () => setActiveTab("REP"));
		$("btnImportMobile")?.addEventListener("click", () => setActiveTab("IMP"));
		$("btnAsistenciaMobile")?.addEventListener("click", () => setActiveTab("ASI"));
		$("btnDocsMobile")?.addEventListener("click", () => setActiveTab("DOC"));
		$("btnGruposMobile")?.addEventListener("click", () => setActiveTab("GRP"));
		$("btnDashMobile")?.addEventListener("click", () => setActiveTab("DSH"));
		$("btnCertificacionMobile")?.addEventListener("click", () => setActiveTab("CERT"));
		$("btnGestionDocumentalMobile")?.addEventListener("click", () => setActiveTab("GDOC"));
		$("btnMatriculasMobile")?.addEventListener("click", () => setActiveTab("MAT"));
		$("btnEmpresasMobile")?.addEventListener("click", () => setActiveTab("EMPR"));
		$("btnScormMobile")?.addEventListener("click", () => setActiveTab("SCORM"));
		$("btnComunicacionesMobile")?.addEventListener("click", () => setActiveTab("COM"));
		$("btnTareasAlamoMobile")?.addEventListener("click", () => setActiveTab("TAREAS_ALAMO"));

		// Load initial
		setActiveTab("REG");
		cargarRegistros();

		initAdminSse();

		// ====== SYNC: refresco automático cuando otro módulo cambia data ======
		window.addEventListener("admin:data-changed", async (e) => {
			const d = e.detail || {};

			// Validación del evento
			if (!(d.source === "import" && d.action === "procesado")) return;

			try {
				// ✅ refresca SIEMPRE registros (aunque no se vea)
				if (typeof cargarRegistros === "function") {
					await cargarRegistros();
				}

				// ✅ opcional: refresca usuarios también
				if (typeof cargarUsuariosResumen === "function") {
					await cargarUsuariosResumen();
				}
			} catch (err) {
				console.warn("Sync refresh error:", err);
			}
		});

		// RREGRESO PARA GRUPOS		
		window.addEventListener("admin:grupos-changed", () => {
			setDirty("REG", true);
			setDirty("GRP", true);
			if (getActiveTab() === "REG") scheduleTabRefresh("REG");
		});

		const recalcularCombosDinamicos = () => {
			poblarCursoCampaniaDinamico();
			poblarGruposCampania();
		};

		// ====== REGISTROS: filtros combinados ======

		$("searchInput")?.addEventListener("input", () => {
			recalcularCombosDinamicos();
			aplicarFiltrosRegistros();
		});

		// Filtros “base” que afectan el universo de curso/campaña
		$("regFilterEstado")?.addEventListener("change", () => { recalcularCombosDinamicos(); aplicarFiltrosRegistros(); });
		$("regFilterEtapa")?.addEventListener("change", () => { recalcularCombosDinamicos(); aplicarFiltrosRegistros(); });
		$("regFilterSemaforo")?.addEventListener("change", () => { recalcularCombosDinamicos(); aplicarFiltrosRegistros(); });
		$("regFilterAportante")?.addEventListener("change", () => { recalcularCombosDinamicos(); aplicarFiltrosRegistros(); });

		// Curso: al cambiar curso, RE-calcula campañas (porque depende de curso)
		$("regFilterCurso")?.addEventListener("change", () => {
			poblarCursoCampaniaDinamico(); // recalcula campaña en base al curso elegido
			aplicarFiltrosRegistros();
		});


		$("regFilterCampania")?.addEventListener("change", () => {
			poblarCursoCampaniaDinamico();
			poblarGruposCampania();
			aplicarFiltrosRegistros();
		});

		$("regFilterLinkZoom")?.addEventListener("change", aplicarFiltrosRegistros);
		$("regFilterIngresoZoom")?.addEventListener("change", aplicarFiltrosRegistros);
		$("regFilterCondicionLlamada")?.addEventListener("change", aplicarFiltrosRegistros);

		$("regFilterDocsGlobal")?.addEventListener("change", () => { recalcularCombosDinamicos(); aplicarFiltrosRegistros(); });
		$("regFilterDocsDetallado")?.addEventListener("change", aplicarFiltrosRegistros); // opcional

		$("regFilterDeclaraAportante")?.addEventListener("change", aplicarFiltrosRegistros);
		$("regFilterEstadoBoleta")?.addEventListener("change", aplicarFiltrosRegistros);
		$("regFilterBoletaRevision")?.addEventListener("change", aplicarFiltrosRegistros);

		$("regFilterDpiPrevio")?.addEventListener("change", () => {
			poblarCursoCampaniaDinamico(); // opcional, si quieres que afecte universo
			aplicarFiltrosRegistros();
		});
		// Nuevos filtros: Anno, Fecha, Grupo, Responsable
		$("regFilterAnio")?.addEventListener("change", () => {
			recalcularCombosDinamicos();
			aplicarFiltrosRegistros();
		});

		$("regFilterFechaDesde")?.addEventListener("change", () => { aplicarFiltrosRegistros(); updateRegActiveChips(); });
		$("regFilterFechaHasta")?.addEventListener("change", () => { aplicarFiltrosRegistros(); updateRegActiveChips(); });

		$("regFilterGrupo")?.addEventListener("change", aplicarFiltrosRegistros);
		$("regFilterResponsable")?.addEventListener("change", () => {
			poblarCursoCampaniaDinamico(); // recalcula cursos bajo el responsable elegido
			aplicarFiltrosRegistros();
		});


		// UBIGEO
		$("regFilterDep")?.addEventListener("change", () => {
			// al cambiar dep, resetea prov+dist y repuebla
			const selProv = $("regFilterProv");
			const selDist = $("regFilterDist");
			if (selProv) selProv.value = "";
			if (selDist) selDist.value = "";
			poblarCombosRegistros();      // reconstruye prov/dists según dep
			poblarCursoCampaniaDinamico(); // ✅ recalcula curso/campaña según el nuevo universo
			aplicarFiltrosRegistros();
		});

		$("regFilterProv")?.addEventListener("change", () => {
			// al cambiar prov, resetea dist y repuebla
			const selDist = $("regFilterDist");
			if (selDist) selDist.value = "";
			poblarCombosRegistros();      // reconstruye dists según prov
			poblarCursoCampaniaDinamico(); // ✅ opcional
			aplicarFiltrosRegistros();
		});

		$("regFilterDist")?.addEventListener("change", aplicarFiltrosRegistros);

		$("btnRegClear")?.addEventListener("click", limpiarFiltrosRegistros);

		// Guardar seguimiento
		$("btnGuardarSeguimiento")?.addEventListener("click", guardarSeguimiento);

		// Registro rapido de llamadas y mensajes | correos		
		$("btnRegistrarLlamada")?.addEventListener("click", registrarLlamada);
		$("btnRegistrarMensaje")?.addEventListener("click", registrarMensaje);
		$("btnRegistrarCorreo")?.addEventListener("click", registrarCorreo);


		$("btnRefrescarLlamadas")?.addEventListener("click", async () => {
			const idRegistro = parseInt($("seg_idRegistro")?.value || "0");
			if (idRegistro) await cargarHistorialLlamadas(idRegistro);
		});

		$("btnRefrescarMensajes")?.addEventListener("click", async () => {
			const idRegistro = parseInt($("seg_idRegistro")?.value || "0");
			if (idRegistro) await cargarHistorialMensajes(idRegistro);
		});

		$("btnRegistrarCorreo")?.addEventListener("click", registrarCorreo);

		$("btnRefrescarCorreos")?.addEventListener("click", async () => {
			const idRegistro = parseInt($("seg_idRegistro")?.value || "0");
			if (idRegistro) await cargarHistorialCorreos(idRegistro);
		});

		$("btnEnviarSms")?.addEventListener("click", enviarSmsIndividual);

		$("btnRefrescarSms")?.addEventListener("click", async () => {
			const idRegistro = parseInt($("seg_idRegistro")?.value || "0");
			if (idRegistro) await cargarHistorialSms(idRegistro);
		});

		$("tabSms")?.addEventListener("click", async () => {
			const idRegistro = parseInt($("seg_idRegistro")?.value || "0");
			if (idRegistro) await cargarHistorialSms(idRegistro);
		});

		// UBIGEO
		$("usr_id_departamento")?.addEventListener("change", async () => {
			const depId = parseInt($("usr_id_departamento").value || "0") || null;

			// reset provincia/distrito
			$("usr_id_provincia").value = "";
			$("usr_id_distrito").innerHTML = `<option value="">—</option>`;

			await cargarProvinciasPorDepartamento(depId);
		});

		$("usr_id_provincia")?.addEventListener("change", async () => {
			const provId = parseInt($("usr_id_provincia").value || "0") || null;

			// reset distrito antes de cargar
			$("usr_id_distrito").innerHTML = `<option value="">—</option>`;

			await cargarDistritosPorProvincia(provId);
		});


		// Calcular EDAD por FECHA NAC
		$("usr_fecha_nacimiento")?.addEventListener("change", () => {
			$("usr_edad").value = calcEdad($("usr_fecha_nacimiento").value);
		});


		// Para CHECKLIST
		$("chkSelectAllPage")?.addEventListener("change", () => {
			const ids = getCurrentPageRegistroIds().map(String);
			const on = $("chkSelectAllPage").checked;

			ids.forEach(id => {
				if (on) bulkSelected.add(id);
				else bulkSelected.delete(id);
			});

			bulkUpdateUI();
			renderTablaRegistros();
		});



		$("btnBulkEmailLimpiar")?.addEventListener("click", () => {
			$("bulkEmailTipoProceso") && ($("bulkEmailTipoProceso").value = "");
			$("bulkEmailAsunto") && ($("bulkEmailAsunto").value = "");
			$("bulkEmailCuerpo") && ($("bulkEmailCuerpo").value = "");
			$("bulkEmailFiles") && ($("bulkEmailFiles").value = "");
			const st = $("bulkCorreoStatus");
			if (st) { st.style.display = "none"; st.textContent = ""; }
		});

		$("btnBulkSendEmail")?.addEventListener("click", async () => {
			const ids = getBulkIds();
			const tipoProceso = $("bulkEmailTipoProceso")?.value || "";
			const asunto = $("bulkEmailAsunto")?.value || "";
			const cuerpo = $("bulkEmailCuerpo")?.value || "";
			const filesInput = $("bulkEmailFiles");
			const files = filesInput?.files?.length ? Array.from(filesInput.files) : [];

			if (!ids.length) return toastAlert("Selecciona registros.");
			if (!tipoProceso) return toastAlert("Selecciona un tipo de proceso para el correo masivo.");
			if (!cuerpo.trim()) return toastAlert("El cuerpo del correo no puede estar vacío.");

			const st = $("bulkCorreoStatus");
			if (st) {
				st.classList.remove("d-none");
				st.textContent = `Enviando ${ids.length} correo(s)...`;
			}

			try {
				const fd = new FormData();
				for (const id of ids) fd.append("ids", id);
				fd.append("tipoProceso", tipoProceso);
				fd.append("asunto", asunto.trim());
				fd.append("cuerpo", cuerpo.trim());
				for (const file of files) fd.append("files", file);

				const resp = await fetch("/api/seguimiento/correos/bulk/enviar", {
					method: "POST",
					body: fd
				});
				if (!resp.ok) throw new Error(await resp.text().catch(() => "Error"));
				const r = await resp.json().catch(() => ({}));

				const ok = r?.ok ?? 0;
				const fail = r?.fail ?? 0;

				if (st) st.textContent = `Listo. OK: ${ok} · Fallas: ${fail}`;

				toastAlert(`Correos enviados. OK: ${ok} · Fallas: ${fail}`);

				// refresca tabla (último contacto / evento)
				await cargarRegistros();

				// opcional: si modal de seguimiento está abierto y el registro está dentro del bulk
				const openId = getOpenSeguimientoId?.();
				if (openId && ids.includes(openId)) {
					await refrescarSeguimientoModal(openId);
				}

				// limpia selección y archivo
				bulkClear();
				if (filesInput) filesInput.value = "";

			} catch (e) {
				console.error(e);
				toastAlert("No se pudo enviar correos masivos");
				if (st) st.textContent = "Error al enviar.";
			}
		});




		$("btnBulkSendSms")?.addEventListener("click", async () => {
			const ids = getBulkIds();
			const plantilla = $("bulkSmsPlantilla")?.value || "";
			const mensaje = ($("bulkSmsMensaje")?.value || "").trim();
			if (!ids.length) return toastAlert("Selecciona registros.");
			if (!plantilla) return toastAlert("Selecciona una plantilla.");
			if (!mensaje) return toastAlert("El mensaje no puede estar vacío.");

			const st = $("bulkSmsStatus");
			if (st) { st.classList.remove("d-none"); st.textContent = `Enviando SMS a ${ids.length}...`; }

			try {
				const resp = await fetchJson("/api/seguimiento/sms/bulk/enviar", {
					method: "POST",
					headers: { "Content-Type": "application/json" },
					body: JSON.stringify({ ids, plantilla, mensaje, imagen: "" }),
				});
				const ok = resp?.ok ?? 0;
				const fail = resp?.fail ?? 0;
				if (st) st.textContent = `Listo. OK: ${ok} · Fallas: ${fail}`;
				toastAlert(`SMS enviados. OK: ${ok} · Fallas: ${fail}`);
				bulkClear();
			} catch (e) {
				console.error(e);
				toastAlert("No se pudo enviar SMS masivos.");
				if (st) st.textContent = "Error al enviar.";
			}
		});

		$("btnBulkClear")?.addEventListener("click", bulkClear);
		$("btnBulkSelectFiltered")?.addEventListener("click", bulkSelectFiltered);


		$("btnBulkSetSemaforo")?.addEventListener("click", async () => {
			const ids = getBulkIds();
			const sem = $("bulkSemaforo")?.value || "";
			const nota = $("bulkNota")?.value || "";
			if (!ids.length) return toastAlert("Selecciona registros.");
			if (!sem) return toastAlert("Selecciona un semáforo.");

			try {
				await bulkPost("/api/seguimiento/bulk/semaforo", { ids, semaforo: sem, nota });
				toastAlert("Semáforo actualizado");
				bulkClear();
				await cargarRegistros(); // refresca data para que se vea en tabla
			} catch (e) {
				console.error(e);
				toastAlert("No se pudo actualizar semáforo");
			}
		});

		$("btnBulkSetZoom")?.addEventListener("click", async () => {
			const ids = getBulkIds();
			const field = $("bulkZoomField")?.value || "";
			const valueStr = $("bulkZoomValue")?.value || "true";
			const value = valueStr === "true";
			const nota = $("bulkNota")?.value || "";
			if (!ids.length) return toastAlert("Selecciona registros.");
			if (!field) return toastAlert("Selecciona qué campo de Zoom modificar.");

			try {
				await bulkPost("/api/seguimiento/bulk/zoom", { ids, field, value, nota });
				toastAlert("Zoom actualizado");
				bulkClear();
				await cargarRegistros();
			} catch (e) {
				console.error(e);
				toastAlert("No se pudo actualizar Zoom");
			}
		});

		$("btnBulkLogMensaje")?.addEventListener("click", async () => {
			const ids = getBulkIds();
			const ref = $("bulkMsgRef")?.value || "";
			const nota = $("bulkNota")?.value || "";
			if (!ids.length) return toastAlert("Selecciona registros.");
			if (!ref) return toastAlert("Selecciona la plantilla/ref del mensaje.");

			try {
				await bulkPost("/api/seguimiento/bulk/mensaje", { ids, ref, canal: "WSP", nota });
				toastAlert("Mensajes registrados");
				bulkClear();
				await cargarRegistros();
			} catch (e) {
				console.error(e);
				toastAlert("No se pudo registrar mensajes");
			}
		});

		$("btnBulkCopyEmails")?.addEventListener("click", async () => {
			const ids = getBulkIds();
			if (!ids.length) return toastAlert("Selecciona registros.");

			// Tomamos correos desde registrosData (NO desde el DOM) para que funcione aunque cambie la página
			const correos = [];
			const seen = new Set();

			for (const id of ids) {
				const reg = (registrosData || []).find(r => String(r?.[0]) === String(id));
				const correo = String(reg?.[4] || "").trim();
				if (!correo) continue;

				const key = correo.toLowerCase();
				if (seen.has(key)) continue;   // evita duplicados
				seen.add(key);

				correos.push(correo);
			}

			if (!correos.length) return toastAlert("No se encontraron correos válidos en la selección.");

			// Formato recomendado para pegar en Gmail/Outlook (también sirve con coma)
			const texto = correos.join("; ");

			try {
				await navigator.clipboard.writeText(texto);
				toastAlert(`Copiados ${correos.length} correos al portapapeles.`);
			} catch (e) {
				console.error(e);
				toastAlert("No se pudo copiar al portapapeles. Revisa permisos del navegador (HTTPS).");
			}
		});


		// Tabla registros: delegación (seguimiento / docs)
		$("tbody-registros")?.addEventListener("click", async (e) => {

			// 1) click en checkbox
			const chk = e.target.closest(".chk-row");
			if (chk) {
				const id = chk.getAttribute("data-idregistro");
				if (!id) return;
				if (chk.checked) bulkSelected.add(String(id));
				else bulkSelected.delete(String(id));
				bulkUpdateUI();
				return; // importante: no continuar a botones
			}

			const btnSeg = e.target.closest(".btn-seguimiento");
			if (btnSeg) {
				await abrirSeguimientoDesdeBtn(btnSeg);
				return;
			}

			const btnDocs = e.target.closest(".btn-docs");
			if (btnDocs) {
				const modalDocsEl = $("modalDocumentosAdmin");
				if (!modalDocsEl) return;

				const idPersona = btnDocs.dataset.idcliente;
				const nombreCompleto = `${btnDocs.dataset.nombres || ""} ${btnDocs.dataset.appaterno || ""} ${btnDocs.dataset.apmaterno || ""}`.trim();

				docsClienteActual = idPersona;
				docsNombreActual = nombreCompleto;

				new bootstrap.Modal(modalDocsEl).show();

				await asegurarTiposDocumentoRegistros();
				await recargarDocsModalRegistros();
				return;
			}
		});

		// PARA FILTROS
		$("btnRegApply")?.addEventListener("click", () => {
			aplicarFiltrosRegistros();
		});

		$("btnRegClear2")?.addEventListener("click", () => {
			limpiarFiltrosRegistros();
		});

		// Para confirmación de matricula
		$("btnConfirmarMatricula")?.addEventListener("click", async () => {
			const codigo = ($("mat_codigo").value || "").trim();
			if (!codigo) return toastAlert("El código de matrícula es obligatorio.");

			// arma el payload final con matrícula
			if (!pendingSeguimientoPayload) return;

			pendingSeguimientoPayload.matricula = {
				codigoMatricula: codigo,
				inicioClase: $("mat_inicio").value || null,
				terminoClase: $("mat_termino").value || null
			};

			// cierra modal
			bootstrap.Modal.getInstance($("modalMatricula"))?.hide();

			// ejecuta guardado real
			await ejecutarGuardadoSeguimiento(pendingSeguimientoPayload);

			// limpia pending
			pendingSeguimientoPayload = null;
			pendingIdRegistro = null;
		});

		$("btnRefreshEventos")?.addEventListener("click", async () => {
			const id = parseInt($("seg_idRegistro")?.value || "0");
			if (id) await cargarEventosSeguimiento(id);
		});

		// DOCS NUEVA ESTRUCTURA
		// ====== Seguimiento: abrir panel docs integrado ======
		$("btnSegVerDocs")?.addEventListener("click", async () => {
			const idPersona = window.__seg_idPersonaActual;
			if (!idPersona) return toastAlert("No se encontró idPersona para este registro.");

			const collapseEl = $("segDocsCollapse");
			if (!collapseEl) return;

			// toggle collapse
			const c = bootstrap.Collapse.getOrCreateInstance(collapseEl, { toggle: false });
			const isOpen = collapseEl.classList.contains("show");
			if (isOpen) {
				c.hide();
				return;
			}
			c.show();

			await recargarDocsEnSeguimiento();
		});

		$("btnSegDocsRefrescar")?.addEventListener("click", async () => {
			await recargarDocsEnSeguimiento();
		});

		// Modal docs registros
		$("modalDocsAdminBody")?.addEventListener("click", async (e) => {
			await handleDocsContainerClick(e, {
				prefix: "reg_",
				refreshFn: recargarDocsModalRegistros,
				getPersonaId: () => docsClienteActual,
			});
		});

		// Modal docs usuario
		ensureModalDocsUsuarioBodyExists()?.addEventListener("click", async (e) => {
			await handleDocsContainerClick(e, {
				prefix: "usr_",
				refreshFn: async () => {
					await recargarDocsUsuario();
					const data = await fetchJson("/api/admin/usuarios/resumen");
					usuariosData = Array.isArray(data) ? data : [];
					aplicarFiltrosUsuarios();
				},
				getPersonaId: () => docsPersonaActual,
			});
		});

		// Panel docs dentro del seguimiento
		$("segDocsBody")?.addEventListener("click", async (e) => {
			await handleDocsContainerClick(e, {
				prefix: "seg_",
				refreshFn: async () => {
					await recargarDocsEnSeguimiento();

					// ✅ además refresca boleta/aportante en el modal (porque depende de docs)
					const idRegistro = parseInt($("seg_idRegistro")?.value || "0");
					if (idRegistro) await refrescarSeguimientoModal(idRegistro);
				},
				getPersonaId: () => window.__seg_idPersonaActual,
			});
		});

		// Abrir modal de usuario desde seguimiento
		$("btnEditarCliente")?.addEventListener("click", async () => {
			const idUsuario = window.__seg_idUsuarioActual;
			if (!idUsuario) return toastAlert("No se encontró idUsuario para este registro.");
			await abrirModalUsuario(idUsuario); // reutilizas lo que ya tienes
		});

		// Modal docs registros: delegación subir (aprobar/rechazar los maneja handleDocsContainerClick arriba)
		$("modalDocsAdminBody")?.addEventListener("click", async (e) => {
			const btnSubir = e.target.closest("#admin_btnSubirDoc");
			if (btnSubir) {
				await subirDocAdminRegistros(btnSubir);
				return;
			}
		});

		// ====== USUARIOS ======
		$("btnUserRefresh")?.addEventListener("click", cargarUsuariosResumen);
		$("userSearchInput")?.addEventListener("input", aplicarFiltrosUsuarios);
		$("userFilterEstado")?.addEventListener("change", aplicarFiltrosUsuarios);
		$("userFilterBoleta")?.addEventListener("change", aplicarFiltrosUsuarios);

		// Tabla usuarios: delegación (edit/docs/cursos)
		$("tbody-usuarios")?.addEventListener("click", async (e) => {
			const btnEdit = e.target.closest(".btn-user-edit");
			if (btnEdit) {
				await abrirModalUsuario(btnEdit.dataset.idusuario);
				return;
			}

			const btnDocs = e.target.closest(".btn-user-docs");
			if (btnDocs) {
				docsPersonaActual = btnDocs.dataset.idpersona;
				docsNombrePersonaActual = btnDocs.dataset.nombre || "";
				await abrirModalDocsUsuario();
				return;
			}

			const btnRegs = e.target.closest(".btn-user-regs");
			if (btnRegs) {
				await abrirModalRegistrosUsuario(btnRegs.dataset.idusuario, btnRegs.dataset.nombre || "");
				return;
			}
		});

		// Modal docs usuario: delegación subir (aprobar/rechazar los maneja handleDocsContainerClick arriba)
		const docsUserBody = ensureModalDocsUsuarioBodyExists();
		docsUserBody?.addEventListener("click", async (e) => {
			const btnSubir = e.target.closest("#adminU_btnSubirDoc");
			if (btnSubir) {
				await subirDocAdminUsuario(btnSubir);
				return;
			}
		});

		// Modal usuario: guardar + toggle
		$("usr_btnGuardar")?.addEventListener("click", guardarUsuario);
		$("usr_btnToggleEstado")?.addEventListener("click", toggleEstadoUsuario);
	});
})();
