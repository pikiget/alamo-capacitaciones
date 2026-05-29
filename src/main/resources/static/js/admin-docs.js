(function() {
	const $ = (id) => document.getElementById(id);

	// ✅ ENDPOINTS (alineados a tus controllers actuales)
	const API = {
		personaFind: "/api/persona/find",
		docsPorPersona: (idPersona) => `/api/documentos/persona/${idPersona}`,
		download: (idDocumento) => `/api/documentos/${idDocumento}/download`,
	};

	const state = {
		mounted: false,
		idPersona: null,
		tipos: null,
	};

	async function fetchJson(url, opts = {}) {
		const resp = await fetch(url, {
			headers: { Accept: "application/json", ...(opts.headers || {}) },
			...opts,
		});

		if (!resp.ok) {
			const txt = await resp.text().catch(() => "");
			// ✅ mensaje útil para debug y alertas
			throw new Error(txt || `HTTP ${resp.status}`);
		}

		// Puede devolver [] u objeto, normal
		return resp.json();
	}

	function badgeEstado(estado) {
		const s = String(estado || "").toUpperCase();
		const map = {
			SUBIDO: "text-bg-primary",
			APROBADO: "text-bg-success",
			RECHAZADO: "text-bg-danger",
			OBSERVADO: "text-bg-warning",
		};
		const cls = map[s] || "text-bg-secondary";
		return `<span class="badge ${cls}">${s}</span>`;
	}

	function wireUi() {
		if (state.mounted) return;
		state.mounted = true;

		wireBatchFilters();

		$("btnDocsBuscar")?.addEventListener("click", buscarPersona);
		$("btnDocsLimpiar")?.addEventListener("click", limpiar);
		$("btnDocsRefresh")?.addEventListener("click", refresh);

		$("ocrUploadFile")?.addEventListener("change", () => {
			$("btnOcrUploadBoleta").disabled = !($("ocrUploadFile")?.files?.length);
		});

		$("btnOcrUploadBoleta")?.addEventListener("click", subirBoletaConOcr);

		$("ocrBatchFiles")?.addEventListener("change", () => {
			$("btnOcrBatchUpload").disabled = !($("ocrBatchFiles")?.files?.length);
		});

		$("btnOcrBatchUpload")?.addEventListener("click", subirBoletasConOcrBatch);

		// Enter en inputs
		$("docsDni")?.addEventListener("keydown", (e) => {
			if (e.key === "Enter") buscarPersona();
		});

		$("docsIdPersona")?.addEventListener("keydown", (e) => {
			if (e.key === "Enter") buscarPersona();
		});
	}

	function normalizarDni(dni) {
		const s = String(dni || "").trim();
		if (!s) return "";
		// solo números
		const onlyDigits = s.replace(/\D/g, "");
		return onlyDigits;
	}

	async function buscarPersona() {
		let dni = normalizarDni($("docsDni")?.value || "");
		let idPersona = ($("docsIdPersona")?.value || "").trim();

		// ✅ Validación: si el usuario escribe DNI, forzamos 8 dígitos
		if (dni && dni.length !== 8) {
			alert("El DNI debe tener 8 dígitos.");
			return;
		}

		// ✅ idPersona debe ser número si viene
		if (idPersona && !/^\d+$/.test(idPersona)) {
			alert("El ID Persona debe ser numérico.");
			return;
		}

		if (!dni && !idPersona) return;

		const q = new URLSearchParams();
		if (dni) q.set("dni", dni);
		if (idPersona) q.set("idPersona", idPersona);

		try {
			// ✅ Antes: /api/admin/personas/find
			// ✅ Ahora: /api/persona/find
			const p = await fetchJson(`${API.personaFind}?${q.toString()}`);

			state.idPersona = p.idPersona;

			// UI persona
			$("docsPersonaBox")?.classList.remove("d-none");
			$("docsPersonaId").textContent = p.idPersona ?? "—";
			$("docsPersonaDni").textContent = p.dni ?? "—";
			$("docsPersonaNombre").textContent = `${p.apellidos || ""} ${p.nombres || ""}`.trim() || "—";
			$("docsPersonaMeta").textContent = `Tel: ${p.telefono || "—"} | Ubigeo: ${p.ubigeo || "—"}`;

			await listarDocs();
		} catch (e) {
			console.warn(e);
			alert(e.message || "No se encontró la persona.");
		}
	}

	async function listarDocs() {
		const tbody = $("docsTbody");
		if (!tbody) return;

		if (!state.idPersona) {
			tbody.innerHTML = `<tr><td colspan="6" class="text-muted">Busca una persona para ver documentos.</td></tr>`;
			return;
		}

		try {
			// ✅ Antes: /api/admin/documentos/persona/{id}
			// ✅ Ahora: /api/documentos/persona/{id}
			const docs = await fetchJson(API.docsPorPersona(state.idPersona));

			if (!docs.length) {
				tbody.innerHTML = `<tr><td colspan="6" class="text-muted">No hay documentos para esta persona.</td></tr>`;
				return;
			}

			tbody.innerHTML = docs
				.map(
					(d) => `
	        <tr>
	          <td>${d.idDocumento}</td>
	          <td>${escapeHtml(d.tipoDescripcion || "—")}</td>
	          <td>${badgeEstado(d.estadoRevision)}</td>
	          <td class="text-truncate" style="max-width:260px">${escapeHtml(
						d.archivoPath || ""
					)}</td>
	          <td class="small text-muted">${escapeHtml(d.dateCreate || "")}</td>
	          <td class="text-end">
	            <a class="btn btn-outline-secondary btn-sm" href="${API.download(
						d.idDocumento
					)}">
	              <i class="bi bi-download"></i>
	            </a>
	          </td>
	        </tr>
	      `
				)
				.join("");
		} catch (e) {
			console.warn(e);
			tbody.innerHTML = `<tr><td colspan="6" class="text-danger">Error cargando documentos: ${escapeHtml(e.message)}</td></tr>`;
		}
	}

	function limpiar() {
		state.idPersona = null;

		if ($("docsDni")) $("docsDni").value = "";
		if ($("docsIdPersona")) $("docsIdPersona").value = "";

		$("docsPersonaBox")?.classList.add("d-none");

		if ($("docsTbody")) {
			$("docsTbody").innerHTML = `<tr><td colspan="6" class="text-muted">Busca una persona para ver documentos.</td></tr>`;
		}

	}

	async function refresh() {
		await listarDocs();
	}

	function escapeHtml(str) {
		return String(str ?? "")
			.replaceAll("&", "&amp;")
			.replaceAll("<", "&lt;")
			.replaceAll(">", "&gt;")
			.replaceAll('"', "&quot;")
			.replaceAll("'", "&#039;");
	}

	async function subirBoletaConOcr() {
		const fileEl = $("ocrUploadFile");
		const f = fileEl?.files?.[0];
		if (!f) return alert("Selecciona un archivo.");

		const badge = $("ocrUploadBadge");
		const box = $("ocrUploadResultBox");
		const title = $("ocrUploadResultTitle");
		const meta = $("ocrUploadResultMeta");
		const json = $("ocrUploadResultJson");

		const fd = new FormData();
		fd.append("file", f);

		$("btnOcrUploadBoleta").disabled = true;
		if (badge) {
			badge.className = "badge text-bg-warning";
			badge.textContent = "Procesando...";
		}
		if (box) box.classList.add("d-none");

		try {
			const res = await fetchJson("/api/documentos/boleta/ocr-upload", { method: "POST", body: fd });

			// ✅ mostrar resultado
			if (title) title.textContent = `Boleta cargada ✅ (Documento #${res.idDocumento})`;
			if (meta) meta.textContent = `Persona: ${res.idPersona} | DNI: ${res.dni} | Estado datos: ${res.estadoDatos}`;
			if (json) json.textContent = JSON.stringify(res.ocr ?? {}, null, 2);
			if (box) box.classList.remove("d-none");

			if (badge) {
				badge.className = "badge text-bg-success";
				badge.textContent = "OK";
			}

			// ✅ autocargar persona encontrada + refrescar tabla
			state.idPersona = res.idPersona;

			// si quieres además actualizar el buscador visual:
			if ($("docsIdPersona")) $("docsIdPersona").value = String(res.idPersona || "");
			if ($("docsDni")) $("docsDni").value = String(res.dni || "");

			await listarDocs();

			// reset file
			fileEl.value = "";
		} catch (e) {
			// cuando backend devuelve JSON con {ok:false,error:"..."} tu fetchJson lanza txt,
			// pero si viene JSON lo leerá. En todo caso:
			const msg = e?.message || "Error en carga con OCR";
			alert(msg);

			if (badge) {
				badge.className = "badge text-bg-danger";
				badge.textContent = "Error";
			}
		} finally {
			$("btnOcrUploadBoleta").disabled = !($("ocrUploadFile")?.files?.length);
			setTimeout(() => {
				if (badge && badge.textContent !== "Procesando...") {
					badge.className = "badge text-bg-secondary";
					badge.textContent = "Listo";
				}
			}, 2500);
		}
	}



	//

	function getBatchItemView(item, filePath) {
		const hasWarning = !!item.advertencia;
		const ok = !!item.ok;
		const status = ok ? (hasWarning ? "WARN" : "OK") : "ERROR";

		let statusHtml = "";
		if (status === "OK") {
			statusHtml = `<span class="ocr-row-status ok"><i class="bi bi-check-circle-fill"></i>Correcto</span>`;
		} else if (status === "WARN") {
			statusHtml = `<span class="ocr-row-status warn"><i class="bi bi-exclamation-triangle-fill"></i>Correcto con advertencia</span>`;
		} else {
			statusHtml = `<span class="ocr-row-status error"><i class="bi bi-x-circle-fill"></i>Error</span>`;
		}

		const fileName = filePath.split("/").pop() || filePath;
		const persona = item.idPersona ? `#${item.idPersona}` : "—";
		const dni = item.dni || item?.ocr?.dni || "—";
		
		
		const fuenteLabel = {
			NOMBRE_CARPETA: "Carpeta",
			NOMBRE_ARCHIVO: "Archivo",
			OCR: "OCR"
		};

		const fuente = fuenteLabel[item.dniFuente] || item.dniFuente || "—";

		
		let observacion = "—";
		if (!ok) observacion = item.error || "No se pudo procesar el archivo.";
		else if (item.advertencia) observacion = item.advertencia;
		else if (item.estadoDatos === "INCOMPLETO") observacion = "Documento cargado, pero con datos OCR incompletos.";
		else observacion = "Boleta registrada correctamente.";

		const detailId = `detail-${Math.random().toString(36).slice(2)}`;

		return `
			<tr class="ocr-result-row" data-status="${status}">
				<td class="ocr-file-cell">
					<div class="ocr-file-name">${escapeHtml(fileName)}</div>
					<div class="ocr-file-path">${escapeHtml(filePath)}</div>
				</td>
				<td>${statusHtml}</td>
				<td>${escapeHtml(dni)}</td>
				<td>${escapeHtml(fuente)}</td>
				<td>${escapeHtml(persona)}</td>
				<td class="ocr-observation">${escapeHtml(observacion)}</td>
				<td class="text-end">
					<button class="btn btn-sm btn-outline-secondary" type="button" data-bs-toggle="collapse" data-bs-target="#${detailId}">
						<i class="bi bi-eye"></i>
					</button>
				</td>
			</tr>
			<tr class="collapse" id="${detailId}">
				<td colspan="7">
					<div class="ocr-detail-box">
						<ul class="ocr-mini-list">
							<li><strong>ID Documento:</strong> ${escapeHtml(item.idDocumento ?? "—")}</li>
							<li><strong>Estado datos:</strong> ${escapeHtml(item.estadoDatos ?? "—")}</li>
							<li><strong>Ruta guardada:</strong> ${escapeHtml(item.path ?? "—")}</li>
							<li><strong>Fecha OCR:</strong> ${escapeHtml(item?.ocr?.fecha ?? "—")}</li>
							<li><strong>RUC:</strong> ${escapeHtml(item?.ocr?.ruc ?? "—")}</li>
							<li><strong>Confianza DNI:</strong> ${escapeHtml(item?.ocr?.confianza_dni ?? "—")}</li>
							<li><strong>Estrategia:</strong> ${escapeHtml(item?.ocr?.estrategia ?? "—")}</li>
						</ul>
					</div>
				</td>
			</tr>
		`;
	}

	function renderBatchResults(res) {
		const box = $("ocrBatchResultBox");
		const tbody = $("ocrBatchResultsTbody");
		const out = $("ocrBatchOut");
		const resume = $("ocrBatchResumeText");

		if (!box || !tbody) return;

		box.classList.remove("d-none");

		const results = res.results || {};
		const entries = Object.entries(results);

		let warnings = 0;
		let successClean = 0;
		let failed = 0;

		for (const [, item] of entries) {
			if (item?.ok) {
				if (item?.advertencia) warnings++;
				else successClean++;
			} else {
				failed++;
			}
		}

		$("ocrBatchTotal").textContent = res.total ?? entries.length;
		$("ocrBatchSuccess").textContent = successClean;
		$("ocrBatchWarnings").textContent = warnings;
		$("ocrBatchFailed").textContent = failed;

		const html = entries.length
			? entries.map(([filePath, item]) => getBatchItemView(item, filePath)).join("")
			: `<tr><td colspan="7" class="text-muted">No hubo resultados para mostrar.</td></tr>`;

		tbody.innerHTML = html;

		if (resume) {
			let text = `Se procesaron ${res.total ?? entries.length} archivo(s). `;
			text += `${successClean} correcto(s), ${warnings} con advertencia y ${failed} con error.`;
			resume.textContent = text;
		}

		if (out) {
			out.textContent = JSON.stringify(res, null, 2);
		}
	}


	function wireBatchFilters() {
		document.querySelectorAll("[data-filter]").forEach(btn => {
			btn.addEventListener("click", () => {
				document.querySelectorAll("[data-filter]").forEach(b => b.classList.remove("active"));
				btn.classList.add("active");

				const filter = btn.getAttribute("data-filter");
				document.querySelectorAll("#ocrBatchResultsTbody .ocr-result-row").forEach(row => {
					const status = row.getAttribute("data-status");
					const detailRow = row.nextElementSibling;

					const show = filter === "ALL" || status === filter;
					row.classList.toggle("d-none", !show);
					if (detailRow && detailRow.classList.contains("collapse")) {
						detailRow.classList.toggle("d-none", !show);
					}
				});
			});
		});

		$("btnToggleBatchJson")?.addEventListener("click", () => {
			$("ocrBatchJsonWrap")?.classList.toggle("d-none");
		});
	}

	//


	async function subirBoletasConOcrBatch() {
		const files = $("ocrBatchFiles")?.files;
		const out = $("ocrBatchOut");
		const badge = $("ocrBatchBadge");

		if (!files || !files.length) return alert("Selecciona una carpeta con archivos.");

		const fd = new FormData();
		for (const f of files) fd.append("files", f); // key "files" debe coincidir con el controller

		$("btnOcrBatchUpload").disabled = true;

		if (badge) {
			badge.className = "badge text-bg-warning";
			badge.textContent = "Procesando...";
		}

		$("ocrBatchResultBox")?.classList.remove("d-none");
		$("ocrBatchResultsTbody").innerHTML = `
			<tr>
				<td colspan="7" class="text-muted">
					<i class="bi bi-arrow-repeat me-1"></i>Procesando carpeta...
				</td>
			</tr>
		`;
		$("ocrBatchTotal").textContent = "—";
		$("ocrBatchSuccess").textContent = "—";
		$("ocrBatchWarnings").textContent = "—";
		$("ocrBatchFailed").textContent = "—";
		$("ocrBatchResumeText").textContent = "Estamos procesando los archivos seleccionados.";

		try {
			const res = await fetchJson("/api/documentos/boleta/ocr-batch", { method: "POST", body: fd });

			renderBatchResults(res);

			if (badge) {
				badge.className = (res.failed > 0) ? "badge text-bg-warning" : "badge text-bg-success";
				badge.textContent = `OK: ${res.success} | Error: ${res.failed}`;
			}

			// opcional: si al menos 1 ok, refrescamos la lista del último idPersona cargado
			// (si quieres, también puedo hacer que el backend devuelva "lastIdPersona")
			if (state.idPersona) await listarDocs();

			$("ocrBatchFiles").value = "";
		} catch (e) {
			if (out) out.textContent = "ERROR: " + (e.message || e);
			if (badge) {
				badge.className = "badge text-bg-danger";
				badge.textContent = "Error";
			}
			alert(e.message || "Error procesando carpeta");
		} finally {
			$("btnOcrBatchUpload").disabled = !($("ocrBatchFiles")?.files?.length);
			setTimeout(() => {
				if (badge && badge.textContent !== "Procesando...") {
					badge.className = "badge text-bg-secondary";
					badge.textContent = "Listo";
				}
			}, 3000);
		}
	}

	// API pública para admin.js (para que admin.js lo inicialice cuando se abra el tab)
	window.AdminDocs = {
		init: async () => {
			wireUi();
		},
		refresh: async () => {
			await refresh();
		},
	};
})();