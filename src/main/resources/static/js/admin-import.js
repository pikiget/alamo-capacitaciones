(() => {
	const $ = (id) => document.getElementById(id);

	// Bootstrap modals (requiere bootstrap.bundle.js)
	const modalLotes = () => {
		const el = $("imp_modalLotes");
		return el ? bootstrap.Modal.getOrCreateInstance(el) : null;
	};
	const modalErrores = () => {
		const el = $("imp_modalErrores");
		return el ? bootstrap.Modal.getOrCreateInstance(el) : null;
	};
	const modalDuplicados = () => {
		const el = $("imp_modalDuplicados");
		return el ? bootstrap.Modal.getOrCreateInstance(el) : null;
	};
	const modalConfirmar = () => {
		const el = $("imp_modalConfirmar");
		return el ? bootstrap.Modal.getOrCreateInstance(el) : null;
	};

	async function fetchJson(url, opts = {}) {
		const resp = await fetch(url, {
			headers: { Accept: "application/json", ...(opts.headers || {}) },
			...opts,
		});

		const ct = resp.headers.get("content-type") || "";
		const isJson = ct.includes("application/json");

		const payload = isJson
			? await resp.json().catch(() => null)
			: await resp.text().catch(() => null);

		if (!resp.ok) {
			const msg =
				(payload && typeof payload === "object" && payload.message) ? payload.message :
					(typeof payload === "string" && payload.trim()) ? payload :
						`HTTP ${resp.status}`;
			throw new Error(msg);
		}

		return payload;
	}

	function escapeHtml(str) {
		return String(str ?? "")
			.replaceAll("&", "&amp;")
			.replaceAll("<", "&lt;")
			.replaceAll(">", "&gt;")
			.replaceAll('"', "&quot;")
			.replaceAll("'", "&#039;");
	}

	function showAlert(type, msg, { autohideMs = 0 } = {}) {
		const el = $("imp_alert");
		if (!el) return;

		const icon = {
			success: "bi-check-circle-fill",
			warning: "bi-exclamation-triangle-fill",
			danger: "bi-x-circle-fill",
			info: "bi-info-circle-fill",
		}[type] || "bi-info-circle-fill";

		el.className = `alert alert-${type} mt-3 d-flex align-items-start gap-2`;
		el.innerHTML = `
      <i class="bi ${icon} mt-1"></i>
      <div class="flex-grow-1">${escapeHtml(msg)}</div>
      <button type="button" class="btn-close" aria-label="Cerrar"></button>
    `;
		el.classList.remove("d-none");

		el.querySelector(".btn-close")?.addEventListener("click", clearAlert, { once: true });

		if (autohideMs && autohideMs > 0) {
			window.clearTimeout(showAlert._t);
			showAlert._t = window.setTimeout(clearAlert, autohideMs);
		}
	}

	function clearAlert() {
		const el = $("imp_alert");
		if (!el) return;
		el.classList.add("d-none");
		el.innerHTML = "";
	}

	function overlay(on, title = "Procesando…", msg = "Por favor espera.") {
		const ov = $("imp_overlay");
		if (!ov) return;
		$("imp_overlayTitle").textContent = title;
		$("imp_overlayMsg").textContent = msg;
		ov.classList.toggle("d-none", !on);
	}

	function setLoteMeta({ estado = "—", filas = "—", fecha = "—" } = {}) {
		const b = $("imp_badgeEstado");
		const lblFilas = $("imp_lblFilas");
		const lblFecha = $("imp_lblFecha");

		if (lblFilas) lblFilas.textContent = String(filas ?? "—");
		if (lblFecha) lblFecha.textContent = String(fecha ?? "—");

		if (b) {
			const map = {
				STAGING_CARGADO: "text-bg-primary",
				PROCESADO: "text-bg-success",
				FALLIDO: "text-bg-danger",
				CREADO: "text-bg-secondary",
			};
			b.className = `badge ${map[estado] || "text-bg-secondary"}`;
			b.textContent = estado || "—";
		}
	}

	// ====== RESUMEN en CARDS ======
	function renderResumenCards(rows) {
		const cont = $("imp_resumenCards");
		if (!cont) return;

		if (!rows || !rows.length) {
			cont.innerHTML = `
	      <div class="col-12">
	        <div class="text-muted small">Sin datos de resumen.</div>
	      </div>`;
			return;
		}

		const toIcon = (estado) => {
			const s = String(estado || "").toUpperCase();
			if (s === "OK") return "bi-check-circle-fill text-success";
			if (s === "ERROR") return "bi-x-circle-fill text-danger";
			if (s === "DUPLICADO") return "bi-exclamation-triangle-fill text-warning";
			return "bi-info-circle-fill text-secondary";
		};

		const clickable = { ERROR: "verErroresModal", DUPLICADO: "verDuplicadosModal" };

	cont.innerHTML = rows.map(r => {
		const estado = String(r.estado || "").toUpperCase();
		const action = clickable[estado] || null;
		const extras = action
			? `style="cursor:pointer;" title="Ver detalle de ${escapeHtml(r.estado)}" data-imp-action="${escapeHtml(action)}"`
			: "";
		return `
		    <div class="col-12 col-md-4 col-lg-3">
		      <div class="imp-kpi h-100" ${extras}>
		        <div class="d-flex align-items-center justify-content-between">
		          <div class="d-flex align-items-center gap-2">
		            <i class="bi ${toIcon(r.estado)}"></i>
		            <span class="fw-bold">${escapeHtml(r.estado)}</span>
		          </div>
		          <div class="num">${escapeHtml(r.cantidad)}</div>
		        </div>
		        <div class="lbl mt-1">Registros${action ? ' <i class="bi bi-arrow-right-circle ms-1 small"></i>' : ""}</div>
		      </div>
		    </div>
		  `;
	}).join("");

	cont.querySelectorAll("[data-imp-action]").forEach(el => {
		el.addEventListener("click", () => {
			const fn = el.getAttribute("data-imp-action");
			if (fn === "verErroresModal") verErroresModal();
			else if (fn === "verDuplicadosModal") verDuplicadosModal();
		});
	});
	}

	// ====== ERRORES en MODAL ======
	function renderErroresModal(rows) {
		const tb = $("imp_tbodyErroresModal");
		if (!tb) return;

		if (!rows || !rows.length) {
			tb.innerHTML = `<tr><td colspan="7" class="text-muted">Sin errores para mostrar.</td></tr>`;
			return;
		}

		tb.innerHTML = rows.map((r, i) => `
      <tr>
        <td>${i + 1}</td>
        <td>${escapeHtml(r.dni ?? "")}</td>
        <td>${escapeHtml(r.campania ?? "")}</td>
        <td>${escapeHtml(r.anio ?? "")}</td>
        <td>${escapeHtml(r.curso ?? "")}</td>
        <td>${escapeHtml(r.procedencia ?? "")}</td>
        <td class="text-danger">${escapeHtml(r.msgError ?? "")}</td>
      </tr>
    `).join("");
	}

	// ====== DUPLICADOS en MODAL ======
	function renderDuplicadosModal(rows) {
		const tb = $("imp_tbodyDuplicadosModal");
		if (!tb) return;

		if (!rows || !rows.length) {
			tb.innerHTML = `<tr><td colspan="8" class="text-muted">Sin duplicados para mostrar.</td></tr>`;
			return;
		}

		tb.innerHTML = rows.map((r, i) => `
      <tr>
        <td>${i + 1}</td>
        <td>${escapeHtml(r.dni ?? "")}</td>
        <td>${escapeHtml(r.nombres ?? "")}</td>
        <td>${escapeHtml(r.apellidos ?? "")}</td>
        <td>${escapeHtml(r.campania ?? "")}</td>
        <td>${escapeHtml(r.anio ?? "")}</td>
        <td>${escapeHtml(r.curso ?? "")}</td>
        <td class="text-warning-emphasis">${escapeHtml(r.msgError ?? "")}</td>
      </tr>
    `).join("");
	}

	// ====== LOTES MODAL ======
	let _lotesCache = [];

	function renderLotesModal(rows) {
		_lotesCache = Array.isArray(rows) ? rows : [];
		applyLoteFilter();
	}

	function applyLoteFilter() {
		const q = ($("imp_loteSearch")?.value || "").trim().toLowerCase();
		const tb = $("imp_lotesTbody");
		if (!tb) return;

		const rows = _lotesCache.filter(r => {
			const id = String(r.idLote ?? r.id_lote ?? "");
			const estado = String(r.estado ?? "");
			const fecha = String(r.dateUpdate || r.date_update || r.dateCreate || r.date_create || "");
			const filas = String(r.filasInsertadas ?? r.filas_insertadas ?? "");
			const line = `${id} ${estado} ${fecha} ${filas}`.toLowerCase();
			return !q || line.includes(q);
		});

		if (!rows.length) {
			tb.innerHTML = `<tr><td colspan="5" class="text-muted">No hay lotes con ese filtro.</td></tr>`;
			return;
		}

		tb.innerHTML = rows.map(r => {
			const id = r.idLote ?? r.id_lote;
			const estado = r.estado ?? "—";
			const filas = r.filasInsertadas ?? r.filas_insertadas ?? 0;
			const fecha = (r.dateUpdate || r.date_update || r.dateCreate || r.date_create || "—");

			const badge =
				estado === "PROCESADO" ? "text-bg-success" :
					estado === "FALLIDO" ? "text-bg-danger" :
						estado === "STAGING_CARGADO" ? "text-bg-primary" :
							"text-bg-secondary";

			return `
        <tr>
          <td><strong>#${escapeHtml(id)}</strong></td>
          <td>${escapeHtml(fecha)}</td>
          <td><span class="badge ${badge}">${escapeHtml(estado)}</span></td>
          <td class="text-end">${escapeHtml(filas)}</td>
          <td class="text-end">
            <button class="btn btn-sm btn-outline-primary" data-pick="${escapeHtml(id)}">
              Usar
            </button>
          </td>
        </tr>
      `;
		}).join("");

		tb.querySelectorAll("button[data-pick]").forEach(btn => {
			btn.addEventListener("click", async () => {
				const id = btn.getAttribute("data-pick");
				await usarLote(id);
				modalLotes()?.hide(); // ✅ FIX
			});
		});
	}

	async function cargarLotesModal({ silent = true } = {}) {
		if (!silent) clearAlert();
		try {
			overlay(true, "Cargando lotes…", "Obteniendo lista de lotes.");
			const resp = await fetchJson(`/api/admin/import/lotes?limit=120&soloCargados=true`);
			if (!resp?.ok) {
				if (!silent) showAlert("danger", resp?.message || "Error listando lotes.");
				return;
			}
			renderLotesModal(resp.data || []);
		} catch (e) {
			if (!silent) showAlert("danger", e.message || "Error listando lotes.");
		} finally {
			overlay(false);
		}
	}

	async function usarLote(id) {
		clearAlert();
		if (!id) return showAlert("warning", "Selecciona un lote.");

		$("imp_idLote").value = id;
		showAlert("success", `Lote #${id} seleccionado.`, { autohideMs: 2000 });

		const found = _lotesCache.find(x => String(x.idLote ?? x.id_lote) === String(id));
		if (found) {
			setLoteMeta({
				estado: found.estado,
				filas: found.filasInsertadas ?? found.filas_insertadas,
				fecha: found.dateUpdate || found.date_update || found.dateCreate || found.date_create
			});
		} else {
			setLoteMeta();
		}

		await verResumen(true);
	}

	function limpiarLote() {
		$("imp_idLote").value = "";
		setLoteMeta();
		renderResumenCards([]);
		clearAlert();
	}

	// ====== ACCIONES ======
	async function cargarStaging() {
		clearAlert();

		const fileEl = $("imp_file");
		if (!fileEl?.files?.length) return showAlert("warning", "Selecciona un archivo CSV.");

		const fd = new FormData();
		fd.append("file", fileEl.files[0]);

		try {
			overlay(true, "Cargando staging…", "Subiendo y guardando archivo.");
			$("imp_btnCargar").disabled = true;

			const resp = await fetchJson("/api/admin/import/staging", {
				method: "POST",
				body: fd,
				headers: {}
			});

			if (!resp?.ok) {
				showAlert("danger", resp?.message || "Error cargando staging.");
				return;
			}

			const data = resp.data || {};
			const id = data.idLote ?? "";
			$("imp_idLote").value = id;

			showAlert("success",
				`${resp.message} Lote #${id}. Filas insertadas: ${data.insertadas ?? 0}.`,
				{ autohideMs: 6000 }
			);

			await cargarLotesModal({ silent: true });

			const found = _lotesCache.find(x => String(x.idLote ?? x.id_lote) === String(id));
			if (found) {
				setLoteMeta({
					estado: found.estado,
					filas: found.filasInsertadas ?? found.filas_insertadas,
					fecha: found.dateUpdate || found.date_update || found.dateCreate || found.date_create
				});
			}

			await verResumen(true);

			// 🔔 Notifica al resto del panel
			emit("admin:data-changed", {
				source: "import",
				action: "staging",
				idLote: id,
				insertadas: data.insertadas ?? 0
			});

		} catch (e) {
			showAlert("danger", e.message || "Error cargando staging.");
		} finally {
			overlay(false);
			$("imp_btnCargar").disabled = false;
		}
	}

	async function verResumen(silent = false) {
		if (!silent) clearAlert();
		const idLote = ($("imp_idLote")?.value || "").trim();
		if (!idLote) return !silent && showAlert("warning", "Selecciona o crea un lote.");

		try {
			overlay(true, "Consultando resumen…", `Lote #${idLote}`);
			const resp = await fetchJson(`/api/admin/import/lotes/${encodeURIComponent(idLote)}/resumen`);
			if (!resp?.ok) return !silent && showAlert("danger", resp?.message || "Error consultando resumen.");

			renderResumenCards(resp.data || []);
			if (!silent) showAlert("info", "Resumen actualizado.", { autohideMs: 2000 });
			return resp.data || [];
		} catch (e) {
			if (!silent) showAlert("danger", e.message || "Error consultando resumen.");
			return [];
		} finally {
			overlay(false);
		}
	}

	async function verErroresModal() {
		clearAlert();
		const idLote = ($("imp_idLote")?.value || "").trim();
		if (!idLote) return showAlert("warning", "Selecciona o crea un lote.");

		try {
			overlay(true, "Consultando errores…", `Lote #${idLote}`);
			const resp = await fetchJson(`/api/admin/import/lotes/${encodeURIComponent(idLote)}/errores`);
			if (!resp?.ok) return showAlert("danger", resp?.message || "Error consultando errores.");

			renderErroresModal(resp.data || []);
			modalErrores()?.show(); // ✅ FIX
		} catch (e) {
			showAlert("danger", e.message || "Error consultando errores.");
		} finally {
			overlay(false);
		}
	}

	async function verDuplicadosModal() {
		clearAlert();
		const idLote = ($("imp_idLote")?.value || "").trim();
		if (!idLote) return showAlert("warning", "Selecciona o crea un lote.");

		try {
			overlay(true, "Consultando duplicados…", `Lote #${idLote}`);
			const resp = await fetchJson(`/api/admin/import/lotes/${encodeURIComponent(idLote)}/duplicados`);
			if (!resp?.ok) return showAlert("danger", resp?.message || "Error consultando duplicados.");

			renderDuplicadosModal(resp.data || []);
			modalDuplicados()?.show();
		} catch (e) {
			showAlert("danger", e.message || "Error consultando duplicados.");
		} finally {
			overlay(false);
		}
	}

	async function abrirConfirmacionProcesar() {
		clearAlert();
		const idLote = ($("imp_idLote")?.value || "").trim();
		if (!idLote) return showAlert("warning", "Selecciona o crea un lote.");

		const rows = await verResumen(true);
		const resumenTxt = (rows || []).map(r => `${r.estado}: ${r.cantidad}`).join(" | ") || "Sin resumen";
		$("imp_confLote").textContent = `#${idLote}`;
		$("imp_confResumen").textContent = resumenTxt;

		modalConfirmar()?.show(); // ✅ FIX
	}

	async function procesarLoteConfirmado() {
		const idLote = ($("imp_idLote")?.value || "").trim();
		if (!idLote) return;

		try {
			modalConfirmar()?.hide(); // ✅ FIX
			overlay(true, "Procesando lote…", `Ejecutando import del lote #${idLote}`);
			$("imp_btnProcesar").disabled = true;

			const resp = await fetchJson(`/api/admin/import/lotes/${encodeURIComponent(idLote)}/procesar`, {
				method: "POST"
			});

			if (!resp?.ok) {
				showAlert("danger", resp?.message || "Error procesando lote.");
				return;
			}

			const d = resp.data || {};
			showAlert(
				"success",
				`${resp.message} Registros: ${d.registrosCreados ?? "?"}. Seguimientos: ${d.seguimientosCreados ?? "?"}.`,
				{ autohideMs: 8000 }
			);

			await cargarLotesModal({ silent: true });
			const found = _lotesCache.find(x => String(x.idLote ?? x.id_lote) === String(idLote));
			if (found) {
				setLoteMeta({
					estado: found.estado,
					filas: found.filasInsertadas ?? found.filas_insertadas,
					fecha: found.dateUpdate || found.date_update || found.dateCreate || found.date_create
				});
			}

			await verResumen(true);

			// 🔔 Notifica al resto del panel
			emit("admin:data-changed", {
				source: "import",
				action: "procesado",
				idLote,
				registrosCreados: d.registrosCreados ?? 0,
				seguimientosCreados: d.seguimientosCreados ?? 0
			});

		} catch (e) {
			showAlert("danger", e.message || "Error procesando lote.");
		} finally {
			overlay(false);
			$("imp_btnProcesar").disabled = false;
		}
	}


	// Refrescar
	function emit(name, detail = {}) {
		window.dispatchEvent(new CustomEvent(name, { detail }));
	}


	// ====== INIT ======
	window.AdminImport = (() => {
		const $ = (id) => document.getElementById(id);
		let inited = false;

		function init() {
			if (inited) return;
			inited = true;

			$("imp_btnCargar")?.addEventListener("click", cargarStaging);
			$("imp_btnResumen")?.addEventListener("click", () => verResumen(false));
			$("imp_btnVerErroresModal")?.addEventListener("click", verErroresModal);
			$("imp_btnVerDuplicadosModal")?.addEventListener("click", verDuplicadosModal);

			$("imp_btnProcesar")?.addEventListener("click", abrirConfirmacionProcesar);
			$("imp_btnConfirmarProcesar")?.addEventListener("click", procesarLoteConfirmado);

			$("imp_btnBuscarLote")?.addEventListener("click", async () => {
				modalLotes()?.show(); // ✅ FIX
				await cargarLotesModal({ silent: true });
			});

			$("imp_btnRefreshLotes")?.addEventListener("click", () => cargarLotesModal({ silent: false }));
			$("imp_loteSearch")?.addEventListener("input", applyLoteFilter);
			$("imp_btnLimpiarLote")?.addEventListener("click", limpiarLote);



			// ✅ Nombre de archivo
			$("imp_file")?.addEventListener("change", () => {
				const f = $("imp_file")?.files?.[0];
				const hint = $("imp_fileHint");
				if (hint) hint.textContent = f ? `Archivo seleccionado: ${f.name}` : "Formato: CSV. Usa la plantilla para evitar errores.";
			});

			// ✅ Drag & drop (opcional)
			const dz = $("imp_dropzone");
			if (dz) {
				const setOver = (on) => dz.classList.toggle("is-dragover", on);

				["dragenter", "dragover"].forEach(ev =>
					dz.addEventListener(ev, (e) => { e.preventDefault(); setOver(true); })
				);
				["dragleave", "drop"].forEach(ev =>
					dz.addEventListener(ev, (e) => { e.preventDefault(); setOver(false); })
				);

				dz.addEventListener("drop", (e) => {
					const files = e.dataTransfer?.files;
					if (files && files.length) {
						$("imp_file").files = files;
						$("imp_file")?.dispatchEvent(new Event("change"));
					}
				});
			}



			cargarLotesModal({ silent: true });
		}

		return { init };
	})();
})();