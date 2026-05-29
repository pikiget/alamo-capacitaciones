/**
 * admin-scorm.js  –  Módulo "Cursos SCORM" del Panel Admin
 *
 * Expone: window.AdminScorm = { init, refresh }
 *
 * Patrón del proyecto:
 *   - init()    → primera inicialización (bind de eventos, carga inicial)
 *   - refresh() → refresca el tab interno activo respetando filtros y página
 */
(() => {
	'use strict';

	// ═══════════════════════════════════════════════════════════════
	// ESTADO INTERNO
	// ═══════════════════════════════════════════════════════════════

	const PAGE_SIZE = 20;

	// Solicitudes
	let _solData = [];          // datos crudos del servidor
	let _solFiltrados = [];     // después de aplicar filtros/búsqueda
	let _solPage = 1;
	const _solFiltros = { busqueda: '', estado: 'PENDIENTE', curso: '', doc: '', desde: '', hasta: '' };

	// Inscripciones
	let _insData = [];
	let _insFiltrados = [];
	let _insPage = 1;
	const _insFiltros = { busqueda: '', estado: '', curso: '', desde: '', hasta: '' };

	// Tab activo interno
	let _activeInnerTab = 'solicitudes';

	// Flag de inicialización única
	let _initialized = false;

	let _loadingInscripciones = false;
	let _loadingSolicitudes = false;

	// Cursos (para filtros)
	let _cursos = [];

	// ═══════════════════════════════════════════════════════════════
	// HELPERS
	// ═══════════════════════════════════════════════════════════════

	const $ = id => document.getElementById(id);
	const esc = s => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');

	async function fetchJson(url, opts = {}) {
		const r = await fetch(url, { headers: { 'Content-Type': 'application/json' }, ...opts });
		const json = await r.json().catch(() => ({}));
		if (!r.ok) throw new Error(json.message || `HTTP ${r.status}`);
		return json;
	}

	function toast(msg, type = 'success') {
		if (typeof Swal !== 'undefined') {
			Swal.mixin({
				toast: true, position: 'top-end', showConfirmButton: false,
				timer: 3000, timerProgressBar: true,
				icon: type === 'success' ? 'success' : 'error'
			}).fire({ title: msg });
		} else {
			alert(msg);
		}
	}

	function fmtDate(iso) {
		if (!iso) return '—';
		const d = new Date(iso);
		return isNaN(d) ? iso : d.toLocaleDateString('es-PE', { day: '2-digit', month: '2-digit', year: 'numeric' });
	}

	function fmtDateTime(iso) {
		if (!iso) return '—';
		const d = new Date(iso);
		return isNaN(d) ? iso : d.toLocaleString('es-PE', { day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit' });
	}

	// ═══════════════════════════════════════════════════════════════
	// BADGES
	// ═══════════════════════════════════════════════════════════════

	const ESTADO_SOL_LABEL = {
		PENDIENTE: 'Pendiente', OBSERVADA: 'Observada', APROBADA: 'Aprobada',
		RECHAZADA: 'Rechazada', ERROR_TECNICO: 'Error técnico'
	};
	const ESTADO_INS_LABEL = {
		ACTIVA: 'Activa', EN_CURSO: 'En curso', COMPLETADA: 'Completada',
		APROBADA: 'Aprobada', DESAPROBADA: 'Desaprobada', VENCIDA: 'Vencida', ANULADA: 'Anulada'
	};
	const DOC_LABEL = {
		DOCUMENTOS_COMPLETOS: 'Completos', DOCUMENTOS_PENDIENTES: 'Pendientes', SIN_DOCUMENTOS: 'Sin docs'
	};
	const DOC_CSS = {
		DOCUMENTOS_COMPLETOS: 'scorm-badge-doc-COMPLETOS',
		DOCUMENTOS_PENDIENTES: 'scorm-badge-doc-PENDIENTES',
		SIN_DOCUMENTOS: 'scorm-badge-doc-SIN'
	};

	function badgeEstadoSol(estado) {
		const cls = `scorm-badge-${estado}`;
		return `<span class="badge ${cls}">${esc(ESTADO_SOL_LABEL[estado] ?? estado)}</span>`;
	}

	function badgeEstadoIns(estado) {
		const cls = estado === 'APROBADA' ? 'scorm-badge-APROBADA_INS' : `scorm-badge-${estado}`;
		return `<span class="badge ${cls}">${esc(ESTADO_INS_LABEL[estado] ?? estado)}</span>`;
	}

	function badgeDoc(estadoDoc) {
		if (!estadoDoc) return '<span class="text-muted small">—</span>';
		const cls = DOC_CSS[estadoDoc] ?? 'bg-secondary';
		return `<span class="badge ${cls}">${esc(DOC_LABEL[estadoDoc] ?? estadoDoc)}</span>`;
	}

	function badgeAprobado(aprobado) {
		if (aprobado === null || aprobado === undefined) return '<span class="text-muted small">—</span>';
		return aprobado
			? '<span class="badge bg-success">Sí</span>'
			: '<span class="badge bg-danger">No</span>';
	}

	function progresoHtml(pct) {
		if (pct === null || pct === undefined) return '<span class="text-muted small">—</span>';
		const n = parseFloat(pct) || 0;
		const pctStr = n.toFixed(1);
		return `<div class="d-flex align-items-center gap-1">
                    <div class="scorm-progreso"><div class="scorm-progreso-bar" style="width:${Math.min(n, 100)}%"></div></div>
                    <small>${pctStr}%</small>
                </div>`;
	}

	// ═══════════════════════════════════════════════════════════════
	// CARGA DE DATOS
	// ═══════════════════════════════════════════════════════════════

	async function cargarCursos() {
		try {
			const r = await fetchJson('/api/admin/scorm/cursos');
			_cursos = r.data ?? [];
			_poblarFiltroCursos();
		} catch (e) {
			console.warn('AdminScorm: error cargando cursos', e);
		}
	}

	function _poblarFiltroCursos() {
		const opciones = _cursos.map(c =>
			`<option value="${c.idCursoScorm}">${esc(c.nombre)}</option>`
		).join('');
		const base = '<option value="">Todos los cursos</option>';
		const selSol = $('scormFiltroCursoSolicitud');
		const selIns = $('scormFiltroCursoInscripcion');
		if (selSol) selSol.innerHTML = base + opciones;
		if (selIns) selIns.innerHTML = base + opciones;
	}

	async function cargarSolicitudes(force = false) {
		if (_loadingSolicitudes) return;

		try {
			_loadingSolicitudes = true;

			const tbody = $('scormBodySolicitudes');
			if (tbody && (force || _solData.length === 0)) {
				tbody.innerHTML = `
	                <tr>
	                    <td colspan="10" class="text-center text-muted py-3">
	                        <span class="spinner-border spinner-border-sm me-2"></span>
	                        Cargando solicitudes...
	                    </td>
	                </tr>`;
			}

			console.log('[SCORM] solicitando solicitudes al backend...');

			const r = await fetchJson('/api/admin/scorm/solicitudes');
			_solData = r.data ?? [];

			console.log('[SCORM] solicitudes recibidas:', _solData.length);

			_aplicarFiltrosSolicitudes();
		} catch (e) {
			console.error('AdminScorm: error cargando solicitudes', e);
			const tbody = $('scormBodySolicitudes');
			if (tbody) {
				tbody.innerHTML = `
	                <tr>
	                    <td colspan="10" class="text-center text-danger py-3">
	                        Error al cargar solicitudes: ${esc(e.message)}
	                    </td>
	                </tr>`;
			}
		} finally {
			_loadingSolicitudes = false;
		}
	}

	async function cargarInscripciones(force = false) {
		if (_loadingInscripciones) return;

		try {
			_loadingInscripciones = true;

			const tbody = $('scormBodyInscripciones');
			if (tbody && (force || _insData.length === 0)) {
				tbody.innerHTML = `
	                <tr>
	                    <td colspan="11" class="text-center text-muted py-3">
	                        <span class="spinner-border spinner-border-sm me-2"></span>
	                        Cargando inscripciones...
	                    </td>
	                </tr>`;
			}

			console.log('[SCORM] solicitando inscripciones al backend...');

			const r = await fetchJson('/api/admin/scorm/inscripciones');
			_insData = r.data ?? [];

			console.log('[SCORM] inscripciones recibidas:', _insData.length);

			_aplicarFiltrosInscripciones();
		} catch (e) {
			console.error('AdminScorm: error cargando inscripciones', e);
			const tbody = $('scormBodyInscripciones');
			if (tbody) {
				tbody.innerHTML = `
	                <tr>
	                    <td colspan="11" class="text-center text-danger py-3">
	                        Error al cargar inscripciones: ${esc(e.message)}
	                    </td>
	                </tr>`;
			}
		} finally {
			_loadingInscripciones = false;
		}
	}

	// ═══════════════════════════════════════════════════════════════
	// FILTRADO – SOLICITUDES
	// ═══════════════════════════════════════════════════════════════

	function _aplicarFiltrosSolicitudes() {
		const q = _solFiltros.busqueda.toLowerCase().trim();
		const estFiltro = _solFiltros.estado;
		const curFiltro = _solFiltros.curso;
		const docFiltro = _solFiltros.doc;
		const desde = _solFiltros.desde ? new Date(_solFiltros.desde + 'T00:00:00') : null;
		const hasta = _solFiltros.hasta ? new Date(_solFiltros.hasta + 'T23:59:59') : null;

		_solFiltrados = _solData.filter(s => {
			if (estFiltro && s.estado !== estFiltro) return false;
			if (curFiltro && String(s.idCursoScorm) !== String(curFiltro)) return false;
			if (docFiltro && s.estadoDocumentalVisual !== docFiltro) return false;
			if (desde || hasta) {
				const d = s.fechaSolicitud ? new Date(s.fechaSolicitud) : null;
				if (!d) return false;
				if (desde && d < desde) return false;
				if (hasta && d > hasta) return false;
			}
			if (q) {
				const haystack = [s.dni, s.nombresCompletos, s.telefono, s.correo, s.username]
					.map(v => String(v ?? '').toLowerCase()).join(' ');
				if (!haystack.includes(q)) return false;
			}
			return true;
		});

		_solPage = 1;
		_renderSolicitudes();
		_actualizarBadge('scormBadgeSolicitudes', _solFiltrados.length);
	}

	function _renderSolicitudes() {
		const tbody = $('scormBodySolicitudes');
		if (!tbody) return;

		const total = _solFiltrados.length;
		const start = (_solPage - 1) * PAGE_SIZE;
		const page = _solFiltrados.slice(start, start + PAGE_SIZE);

		if (total === 0) {
			tbody.innerHTML = '<tr><td colspan="10" class="text-center text-muted py-4">No hay solicitudes que coincidan con los filtros.</td></tr>';
			_renderPaginacion('scormPagSolicitudes', 0, 0, 'sol');
			const info = $('scormInfoSolicitudes');
			if (info) info.textContent = 'Sin resultados';
			return;
		}

		tbody.innerHTML = page.map(s => {
			const rowCls = `scorm-row-${s.estado ?? ''}`;
			const resultadoHtml = s.resultadoTecnico
				? (s.resultadoTecnico === 'ERROR' && s.detalleErrorTecnico
					? `<i class="bi bi-exclamation-triangle-fill scorm-error-icon" title="${esc(s.detalleErrorTecnico)}"></i>`
					: `<span class="badge bg-success-subtle text-success border border-success-subtle">OK</span>`)
				: '—';

			return `<tr class="${rowCls}" data-id="${s.idSolicitudScorm}">
                <td><span title="${esc(fmtDateTime(s.fechaSolicitud))}">${fmtDate(s.fechaSolicitud)}</span></td>
                <td><span class="fw-semibold">${esc(s.dni ?? '—')}</span></td>
                <td>
                    <div class="text-truncate-sm" title="${esc(s.nombresCompletos)}">${esc(s.nombresCompletos ?? '—')}</div>
                    <div class="text-muted" style="font-size:0.75rem">${esc(s.username ?? '')}</div>
                </td>
                <td>${esc(s.telefono ?? '—')}</td>
                <td><span class="text-truncate-sm" title="${esc(s.correo)}">${esc(s.correo ?? '—')}</span></td>
                <td><span class="text-truncate-sm" title="${esc(s.nombreCurso)}">${esc(s.nombreCurso ?? '—')}</span></td>
                <td>${badgeDoc(s.estadoDocumentalVisual)}</td>
                <td>${badgeEstadoSol(s.estado)}</td>
                <td class="text-center">${resultadoHtml}</td>
                <td>
                    <div class="scorm-acciones">
                        ${_botonesAccionSolicitud(s)}
                    </div>
                </td>
            </tr>`;
		}).join('');

		const info = $('scormInfoSolicitudes');
		if (info) {
			const fin = Math.min(start + PAGE_SIZE, total);
			info.textContent = `Mostrando ${start + 1}–${fin} de ${total} solicitudes`;
		}
		_renderPaginacion('scormPagSolicitudes', total, _solPage, 'sol');
	}

	function _botonesAccionSolicitud(s) {
		const aprobado = s.estado === 'APROBADA';
		const btnAprobar = aprobado
			? ''
			: `<button class="btn btn-success scorm-btn-aprobar" data-id="${s.idSolicitudScorm}" title="Aprobar">
                   <i class="bi bi-check-lg"></i>
               </button>`;
		const btnObservar = (aprobado)
			? ''
			: `<button class="btn btn-info scorm-btn-observar" data-id="${s.idSolicitudScorm}" title="Observar">
                   <i class="bi bi-eye"></i>
               </button>`;
		const btnRechazar = aprobado
			? ''
			: `<button class="btn btn-danger scorm-btn-rechazar" data-id="${s.idSolicitudScorm}" title="Rechazar">
                   <i class="bi bi-x-lg"></i>
               </button>`;
		return btnAprobar + btnObservar + btnRechazar;
	}

	// ═══════════════════════════════════════════════════════════════
	// FILTRADO – INSCRIPCIONES
	// ═══════════════════════════════════════════════════════════════

	function _aplicarFiltrosInscripciones() {
		const q = _insFiltros.busqueda.toLowerCase().trim();
		const estFiltro = _insFiltros.estado;
		const curFiltro = _insFiltros.curso;
		const desde = _insFiltros.desde ? new Date(_insFiltros.desde + 'T00:00:00') : null;
		const hasta = _insFiltros.hasta ? new Date(_insFiltros.hasta + 'T23:59:59') : null;

		_insFiltrados = _insData.filter(ins => {
			if (estFiltro && ins.estado !== estFiltro) return false;
			if (curFiltro && String(ins.idCursoScorm) !== String(curFiltro)) return false;
			if (desde || hasta) {
				const d = ins.fechaCreacion ? new Date(ins.fechaCreacion) : null;
				if (!d) return false;
				if (desde && d < desde) return false;
				if (hasta && d > hasta) return false;
			}
			if (q) {
				const haystack = [ins.dni, ins.nombresCompletos, ins.telefono, ins.correo, ins.username]
					.map(v => String(v ?? '').toLowerCase()).join(' ');
				if (!haystack.includes(q)) return false;
			}
			return true;
		});

		_insPage = 1;
		_renderInscripciones();
		_actualizarBadge('scormBadgeInscripciones', _insFiltrados.length);
	}

	function _renderInscripciones() {
		const tbody = $('scormBodyInscripciones');
		if (!tbody) return;

		const total = _insFiltrados.length;
		const start = (_insPage - 1) * PAGE_SIZE;
		const page = _insFiltrados.slice(start, start + PAGE_SIZE);

		if (total === 0) {
			tbody.innerHTML = '<tr><td colspan="11" class="text-center text-muted py-4">No hay inscripciones que coincidan con los filtros.</td></tr>';
			_renderPaginacion('scormPagInscripciones', 0, 0, 'ins');
			const info = $('scormInfoInscripciones');
			if (info) info.textContent = 'Sin resultados';
			return;
		}

		tbody.innerHTML = page.map(ins => `
            <tr data-id="${ins.idInscripcionScorm}">
                <td><span title="${esc(fmtDateTime(ins.fechaCreacion))}">${fmtDate(ins.fechaCreacion)}</span></td>
                <td><span class="fw-semibold">${esc(ins.dni ?? '—')}</span></td>
                <td>
                    <div class="text-truncate-sm" title="${esc(ins.nombresCompletos)}">${esc(ins.nombresCompletos ?? '—')}</div>
                    <div class="text-muted" style="font-size:0.75rem">${esc(ins.username ?? '')}</div>
                </td>
                <td>${esc(ins.telefono ?? '—')}</td>
                <td><span class="text-truncate-sm" title="${esc(ins.correo)}">${esc(ins.correo ?? '—')}</span></td>
                <td><span class="text-truncate-sm" title="${esc(ins.nombreCurso)}">${esc(ins.nombreCurso ?? '—')}</span></td>
                <td>${badgeEstadoIns(ins.estado)}</td>
                <td><span title="Desde: ${esc(fmtDate(ins.fechaHabilitacionInicio))}">${fmtDate(ins.fechaHabilitacionFin)}</span></td>
                <td>${progresoHtml(ins.progresoPorcentaje)}</td>
                <td>${badgeAprobado(ins.aprobado)}</td>

				<td class="text-center">
				    <div class="d-flex justify-content-center gap-1">
				        <button class="btn btn-sm btn-outline-primary scorm-btn-detalle-ins" data-id="${ins.idInscripcionScorm}" title="Ver detalle">
				            <i class="bi bi-eye"></i>
				        </button>

						
						${ins.estado === 'COMPLETADA' ? (
				ins.certificadoGenerado ? `
								<button class="btn btn-sm btn-success scorm-btn-certificado-generado"
								        data-id="${ins.idInscripcionScorm}"
								        data-cert-id="${ins.idCertificadoScorm ?? ''}"
								        data-codigo="${esc(ins.codigoCertificado ?? '')}"
								        title="Ver certificado generado">
								    <i class="bi bi-patch-check-fill me-1"></i>
								    Certificado
								</button>
						    ` : `
						        <button class="btn btn-sm btn-outline-success scorm-btn-generar-certificado"
						                data-id="${ins.idInscripcionScorm}"
						                title="Generar certificado">
						            <i class="bi bi-file-earmark-pdf"></i>
						        </button>
						    `
			) : ''}
						
						
				    </div>
				</td>
				
            </tr>
        `).join('');

		const info = $('scormInfoInscripciones');
		if (info) {
			const fin = Math.min(start + PAGE_SIZE, total);
			info.textContent = `Mostrando ${start + 1}–${fin} de ${total} inscripciones`;
		}
		_renderPaginacion('scormPagInscripciones', total, _insPage, 'ins');
	}

	// ═══════════════════════════════════════════════════════════════
	// PAGINACIÓN
	// ═══════════════════════════════════════════════════════════════

	function _renderPaginacion(containerId, total, currentPage, tipo) {
		const ul = $(containerId);
		if (!ul) return;

		const totalPages = Math.ceil(total / PAGE_SIZE);
		if (totalPages <= 1) { ul.innerHTML = ''; return; }

		const maxVisible = 7;
		let pages = [];

		if (totalPages <= maxVisible) {
			pages = Array.from({ length: totalPages }, (_, i) => i + 1);
		} else {
			pages = [1];
			const around = [currentPage - 1, currentPage, currentPage + 1].filter(p => p > 1 && p < totalPages);
			if (around[0] > 2) pages.push('...');
			pages.push(...around);
			if (around[around.length - 1] < totalPages - 1) pages.push('...');
			pages.push(totalPages);
		}

		ul.innerHTML = pages.map(p => {
			if (p === '...') return `<li class="page-item disabled"><span class="page-link">…</span></li>`;
			const active = p === currentPage ? 'active' : '';
			return `<li class="page-item ${active}">
                <button class="page-link scorm-pag-btn" data-page="${p}" data-tipo="${tipo}">${p}</button>
            </li>`;
		}).join('');
	}

	function _actualizarBadge(id, n) {
		const el = $(id);
		if (!el) return;
		el.textContent = n;
		el.classList.toggle('d-none', n === 0);
	}

	// ═══════════════════════════════════════════════════════════════
	// ACCIONES SOBRE SOLICITUDES
	// ═══════════════════════════════════════════════════════════════

	async function accionAprobar(idSolicitud) {
		const confirm = await Swal.fire({
			title: '¿Aprobar solicitud?',
			text: 'Se validará la cuenta Moodle del usuario y se creará la inscripción al curso SCORM.',
			icon: 'question',
			showCancelButton: true,
			confirmButtonText: 'Sí, aprobar',
			cancelButtonText: 'Cancelar',
			confirmButtonColor: '#198754',
		});
		if (!confirm.isConfirmed) return;

		try {
			await fetchJson(`/api/admin/scorm/solicitudes/${idSolicitud}/aprobar`, { method: 'POST' });
			toast('Solicitud aprobada. Inscripción creada correctamente.', 'success');
			await _refrescarAmbosTabsInternal();
		} catch (e) {
			Swal.fire({
				title: 'Error al aprobar',
				text: e.message,
				icon: 'error',
				confirmButtonText: 'Entendido'
			});
		}
	}

	async function accionObservar(idSolicitud) {
		const result = await Swal.fire({
			title: 'Observar solicitud',
			input: 'textarea',
			inputLabel: 'Observación para el usuario (obligatorio)',
			inputPlaceholder: 'Indica qué debe corregir o completar el usuario…',
			inputAttributes: { rows: 3, maxlength: 500 },
			showCancelButton: true,
			confirmButtonText: 'Enviar observación',
			cancelButtonText: 'Cancelar',
			confirmButtonColor: '#0dcaf0',
			inputValidator: v => !v.trim() ? 'La observación es obligatoria.' : null
		});
		if (!result.isConfirmed) return;

		try {
			await fetchJson(`/api/admin/scorm/solicitudes/${idSolicitud}/observar`, {
				method: 'POST',
				body: JSON.stringify({ observacionAdmin: result.value.trim() })
			});
			toast('Solicitud observada.', 'success');
			await _refrescarAmbosTabsInternal();
		} catch (e) {
			toast(e.message, 'error');
		}
	}

	async function accionRechazar(idSolicitud) {
		const result = await Swal.fire({
			title: 'Rechazar solicitud',
			input: 'textarea',
			inputLabel: 'Motivo de rechazo (obligatorio)',
			inputPlaceholder: 'Explica el motivo del rechazo…',
			inputAttributes: { rows: 3, maxlength: 500 },
			showCancelButton: true,
			confirmButtonText: 'Rechazar',
			cancelButtonText: 'Cancelar',
			confirmButtonColor: '#dc3545',
			inputValidator: v => !v.trim() ? 'El motivo es obligatorio.' : null
		});
		if (!result.isConfirmed) return;

		try {
			await fetchJson(`/api/admin/scorm/solicitudes/${idSolicitud}/rechazar`, {
				method: 'POST',
				body: JSON.stringify({ observacionAdmin: result.value.trim() })
			});
			toast('Solicitud rechazada.', 'success');
			await _refrescarAmbosTabsInternal();
		} catch (e) {
			toast(e.message, 'error');
		}
	}

	// ═══════════════════════════════════════════════════════════════
	// MODAL DETALLE INSCRIPCIÓN
	// ═══════════════════════════════════════════════════════════════

	async function abrirDetalleInscripcion(idInscripcion) {
		const bodyEl = $('scormDetalleInscripcionBody');
		const modalEl = document.getElementById('scormModalDetalleInscripcion');

		if (!bodyEl || !modalEl) {
			toast('No se encontró el modal de detalle.', 'error');
			return;
		}
		if (typeof bootstrap === 'undefined' || !bootstrap.Modal) {
			toast('Bootstrap no está disponible.', 'error');
			return;
		}

		// Guardar id para el botón de sincronización manual
		modalEl.dataset.inscripcionId = idInscripcion;

		bodyEl.innerHTML = `
	        <div class="text-center py-3">
	            <span class="spinner-border spinner-border-sm me-2"></span> Sincronizando con Moodle…
	        </div>`;

		try {
			bootstrap.Modal.getOrCreateInstance(modalEl).show();
		} catch (err) {
			toast('No se pudo abrir el modal.', 'error');
			return;
		}

		await _renderDetalleInscripcion(idInscripcion);
	}

	async function _renderDetalleInscripcion(idInscripcion) {
		const bodyEl = $('scormDetalleInscripcionBody');
		if (!bodyEl) return;

		try {
			const r = await fetchJson(`/api/admin/scorm/inscripciones/${idInscripcion}`);
			const ins = r.data;

			bodyEl.innerHTML = `
	            <div class="scorm-detalle-grid">
	                <div class="scorm-detalle-item">
	                    <label>DNI</label>
	                    <div class="value fw-semibold">${esc(ins.dni ?? '—')}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Usuario</label>
	                    <div class="value">${esc(ins.username ?? '—')}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Nombres completos</label>
	                    <div class="value">${esc(ins.nombresCompletos ?? '—')}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Teléfono</label>
	                    <div class="value">${esc(ins.telefono ?? '—')}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Correo</label>
	                    <div class="value">${esc(ins.correo ?? '—')}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Curso SCORM</label>
	                    <div class="value">${esc(ins.nombreCurso ?? '—')}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Estado</label>
	                    <div class="value">${badgeEstadoIns(ins.estado)}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Fecha inscripción</label>
	                    <div class="value">${fmtDateTime(ins.fechaCreacion)}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Habilitado desde</label>
	                    <div class="value">${fmtDateTime(ins.fechaHabilitacionInicio)}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Habilitado hasta</label>
	                    <div class="value">${fmtDateTime(ins.fechaHabilitacionFin)}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Progreso en Moodle</label>
	                    <div class="value">${progresoHtml(ins.progresoPorcentaje)}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Aprobado</label>
	                    <div class="value">${badgeAprobado(ins.aprobado)}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Fecha finalización</label>
	                    <div class="value">${fmtDateTime(ins.fechaFinalizacion)}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Último acceso Moodle</label>
	                    <div class="value">${fmtDateTime(ins.fechaUltimoAcceso)}</div>
	                </div>
	                <div class="scorm-detalle-item">
	                    <label>Estado de sincronización</label>
	                    <div class="value">${_badgeSyncStatus(ins.ultimoEstadoSync)}</div>
	                </div>
	            </div>`;
		} catch (e) {
			bodyEl.innerHTML = `<div class="alert alert-danger mb-0">Error al cargar detalle: ${esc(e.message)}</div>`;
		}
	}

	async function sincronizarDesdeModal() {
		const modalEl = document.getElementById('scormModalDetalleInscripcion');
		const idInscripcion = parseInt(modalEl?.dataset.inscripcionId ?? '0');
		if (!idInscripcion) return;

		const bodyEl = $('scormDetalleInscripcionBody');
		if (bodyEl) {
			bodyEl.innerHTML = `<div class="text-center py-3">
	            <span class="spinner-border spinner-border-sm me-2"></span> Sincronizando con Moodle…</div>`;
		}

		try {
			await fetchJson(`/api/admin/scorm/inscripciones/${idInscripcion}/sincronizar`, { method: 'POST' });
			await _renderDetalleInscripcion(idInscripcion);
			toast('Tracking sincronizado correctamente.', 'success');
			cargarInscripciones(); // refresca listado en background
		} catch (e) {
			toast('Error al sincronizar: ' + e.message, 'error');
			await _renderDetalleInscripcion(idInscripcion);
		}
	}


	async function sincronizarTrackingGlobal() {
		const confirm = await Swal.fire({
			title: '¿Sincronizar tracking?',
			text: 'Se actualizará el progreso, aprobación y finalización de las inscripciones SCORM.',
			icon: 'question',
			showCancelButton: true,
			confirmButtonText: 'Sí, sincronizar',
			cancelButtonText: 'Cancelar',
			confirmButtonColor: '#0d6efd'
		});

		if (!confirm.isConfirmed) return;

		try {
			Swal.fire({
				title: 'Sincronizando...',
				text: 'Consultando Moodle y actualizando inscripciones.',
				allowOutsideClick: false,
				didOpen: () => Swal.showLoading()
			});

			const r = await fetchJson('/api/admin/scorm/inscripciones/sincronizar', {
				method: 'POST'
			});

			Swal.close();
			toast(`Sincronización completada. ${r.total ?? ''} inscripciones procesadas.`, 'success');

			await cargarInscripciones(true);

		} catch (e) {
			Swal.close();
			toast(`Error al sincronizar: ${e.message}`, 'error');
		}
	}

	
	async function generarCertificadoScorm(idInscripcion) {
		const confirm = await Swal.fire({
			title: '¿Generar certificado?',
			text: 'Se generará y guardará internamente el certificado PDF para esta inscripción SCORM.',
			icon: 'question',
			showCancelButton: true,
			confirmButtonText: 'Sí, generar',
			cancelButtonText: 'Cancelar',
			confirmButtonColor: '#198754'
		});

		if (!confirm.isConfirmed) return;

		try {
			Swal.fire({
				title: 'Generando certificado...',
				text: 'Creando PDF y guardándolo en el repositorio.',
				allowOutsideClick: false,
				didOpen: () => Swal.showLoading()
			});

			await fetchJson(`/api/admin/scorm/inscripciones/${idInscripcion}/certificado/generar`, {
				method: 'POST'
			});

			Swal.close();
			toast('Certificado generado correctamente.', 'success');

			await cargarInscripciones(true);

		} catch (e) {
			Swal.close();
			toast(`Error al generar certificado: ${e.message}`, 'error');
		}
	}



	function abrirModalCertificado(idCertificado, codigoCertificado) {
		const modalEl = $('scormModalCertificado');
		const iframe = $('scormCertificadoPreview');
		const loading = $('scormCertificadoLoading');
		const btnDescargar = $('scormBtnDescargarCertificado');
		const codigoEl = $('scormCertificadoCodigo');

		if (!modalEl || !iframe || !loading || !btnDescargar) {
			toast('No se encontró el modal de certificado.', 'error');
			return;
		}

		if (!idCertificado) {
			toast('No se pudo identificar el certificado.', 'error');
			return;
		}

		const verUrl = `/api/admin/scorm/certificados/${idCertificado}/ver`;
		const descargarUrl = `/api/admin/scorm/certificados/${idCertificado}/descargar`;

		iframe.classList.add('d-none');
		loading.classList.remove('d-none');

		iframe.src = verUrl;
		btnDescargar.href = descargarUrl;

		if (codigoEl) {
			codigoEl.textContent = codigoCertificado
				? `Código: ${codigoCertificado}`
				: 'Vista previa del certificado generado';
		}

		iframe.onload = () => {
			loading.classList.add('d-none');
			iframe.classList.remove('d-none');
		};

		bootstrap.Modal.getOrCreateInstance(modalEl).show();
	}



	function _badgeSyncStatus(syncStatus) {
		if (!syncStatus) return '<span class="text-muted small">—</span>';
		const map = {
			'INSCRIPCION_CREADA': ['bg-secondary', 'Pendiente sync'],
			'SYNC_OK': ['bg-success-subtle text-success border border-success-subtle', 'Sync OK'],
			'CURSO_COMPLETADO': ['bg-success', 'Completado'],
			'CURSO_EN_PROGRESO': ['bg-info text-dark', 'En progreso'],
			'SIN_SNAPSHOTS_MOODLE': ['bg-warning text-dark', 'Sin snapshots Moodle'],
			'ERROR_SYNC': ['bg-danger', 'Error de sync'],
		};
		const key = syncStatus.startsWith('ERROR_SYNC') ? 'ERROR_SYNC' : syncStatus;
		const [cls, label] = map[key] ?? ['bg-secondary', syncStatus];
		return `<span class="badge ${cls}">${esc(label)}</span>`;
	}

	// ═══════════════════════════════════════════════════════════════
	// NAVEGACIÓN ENTRE TABS INTERNOS
	// ═══════════════════════════════════════════════════════════════

	function _activarTabInterno(tabName) {
		_activeInnerTab = tabName;

		const panelSol = $('scormPanelSolicitudes');
		const panelIns = $('scormPanelInscripciones');
		const btnSol = $('scormTabSolicitudesBtn');
		const btnIns = $('scormTabInscripcionesBtn');

		if (!panelSol || !panelIns) return;

		const isSol = tabName === 'solicitudes';
		panelSol.classList.toggle('d-none', !isSol);
		panelIns.classList.toggle('d-none', isSol);

		if (btnSol) btnSol.classList.toggle('active', isSol);
		if (btnIns) btnIns.classList.toggle('active', !isSol);
	}

	// ═══════════════════════════════════════════════════════════════
	// REFRESCO INTERNO (ambos tabs)
	// ═══════════════════════════════════════════════════════════════

	async function _refrescarAmbosTabsInternal() {
		await Promise.all([
			cargarSolicitudes(true),
			cargarInscripciones(true)
		]);
	}

	// ═══════════════════════════════════════════════════════════════
	// BIND DE EVENTOS
	// ═══════════════════════════════════════════════════════════════

	function _bindEventos() {
		// Tabs internos
		document.getElementById('scormTabSolicitudesBtn')?.addEventListener('click', async () => {
			console.log('[SCORM] abriendo tab de solicitudes');
			_activarTabInterno('solicitudes');
			await cargarSolicitudes(true);
		});
		document.getElementById('scormTabInscripcionesBtn')?.addEventListener('click', async () => {
			console.log('[SCORM] abriendo tab de inscripciones');
			_activarTabInterno('inscripciones');
			await cargarInscripciones(true);
		});

		// Refrescar
		$('scormBtnRefrescar')?.addEventListener('click', async () => {
			await _refrescarAmbosTabsInternal();
			toast('Datos actualizados.', 'success');
		});

		// Filtros solicitudes
		$('scormBusquedaSolicitudes')?.addEventListener('input', e => {
			_solFiltros.busqueda = e.target.value;
			_solPage = 1;
			_aplicarFiltrosSolicitudes();
		});
		$('scormFiltroEstadoSolicitud')?.addEventListener('change', e => {
			_solFiltros.estado = e.target.value;
			_aplicarFiltrosSolicitudes();
		});
		$('scormFiltroCursoSolicitud')?.addEventListener('change', e => {
			_solFiltros.curso = e.target.value;
			_aplicarFiltrosSolicitudes();
		});
		$('scormFiltroDocSolicitud')?.addEventListener('change', e => {
			_solFiltros.doc = e.target.value;
			_aplicarFiltrosSolicitudes();
		});
		$('scormFiltroFechaDesde')?.addEventListener('change', e => {
			_solFiltros.desde = e.target.value;
			_aplicarFiltrosSolicitudes();
		});
		$('scormFiltroFechaHasta')?.addEventListener('change', e => {
			_solFiltros.hasta = e.target.value;
			_aplicarFiltrosSolicitudes();
		});
		$('scormBtnLimpiarFiltrosSolicitudes')?.addEventListener('click', () => {
			_solFiltros.busqueda = ''; _solFiltros.estado = ''; _solFiltros.curso = '';
			_solFiltros.doc = ''; _solFiltros.desde = ''; _solFiltros.hasta = '';
			const ids = ['scormBusquedaSolicitudes', 'scormFiltroEstadoSolicitud',
				'scormFiltroCursoSolicitud', 'scormFiltroDocSolicitud',
				'scormFiltroFechaDesde', 'scormFiltroFechaHasta'];
			ids.forEach(id => { const el = $(id); if (el) el.value = ''; });
			_aplicarFiltrosSolicitudes();
		});

		// Filtros inscripciones
		$('scormBusquedaInscripciones')?.addEventListener('input', e => {
			_insFiltros.busqueda = e.target.value;
			_insPage = 1;
			_aplicarFiltrosInscripciones();
		});
		$('scormFiltroEstadoInscripcion')?.addEventListener('change', e => {
			_insFiltros.estado = e.target.value;
			_aplicarFiltrosInscripciones();
		});
		$('scormFiltroCursoInscripcion')?.addEventListener('change', e => {
			_insFiltros.curso = e.target.value;
			_aplicarFiltrosInscripciones();
		});
		$('scormFiltroInsFechaDesde')?.addEventListener('change', e => {
			_insFiltros.desde = e.target.value;
			_aplicarFiltrosInscripciones();
		});
		$('scormFiltroInsFechaHasta')?.addEventListener('change', e => {
			_insFiltros.hasta = e.target.value;
			_aplicarFiltrosInscripciones();
		});
		$('scormBtnLimpiarFiltrosInscripciones')?.addEventListener('click', () => {
			_insFiltros.busqueda = ''; _insFiltros.estado = ''; _insFiltros.curso = '';
			_insFiltros.desde = ''; _insFiltros.hasta = '';
			const ids = ['scormBusquedaInscripciones', 'scormFiltroEstadoInscripcion',
				'scormFiltroCursoInscripcion', 'scormFiltroInsFechaDesde', 'scormFiltroInsFechaHasta'];
			ids.forEach(id => { const el = $(id); if (el) el.value = ''; });
			_aplicarFiltrosInscripciones();
		});

		// Delegación: acciones en tablas
		document.getElementById('scormBodySolicitudes')?.addEventListener('click', e => {
			const btnAp = e.target.closest('.scorm-btn-aprobar');
			const btnOb = e.target.closest('.scorm-btn-observar');
			const btnRe = e.target.closest('.scorm-btn-rechazar');
			if (btnAp) accionAprobar(parseInt(btnAp.dataset.id));
			if (btnOb) accionObservar(parseInt(btnOb.dataset.id));
			if (btnRe) accionRechazar(parseInt(btnRe.dataset.id));
		});

		document.getElementById('scormBodyInscripciones')?.addEventListener('click', e => {

			// 👉 BOTÓN CERTIFICADO
			const btnGenerarCert = e.target.closest('.scorm-btn-generar-certificado');
			if (btnGenerarCert) {
				const id = parseInt(btnGenerarCert.dataset.id, 10);

				if (!id || Number.isNaN(id)) {
					toast('No se pudo identificar la inscripción.', 'error');
					return;
				}

				generarCertificadoScorm(id);
				return;
			}

			const btnCertGenerado = e.target.closest('.scorm-btn-certificado-generado');
			if (btnCertGenerado) {
				const idCert = parseInt(btnCertGenerado.dataset.certId, 10);
				const codigo = btnCertGenerado.dataset.codigo || '';

				if (!idCert || Number.isNaN(idCert)) {
					toast('No se pudo identificar el certificado generado.', 'error');
					return;
				}

				abrirModalCertificado(idCert, codigo);
				return;
			}



			// 👉 BOTÓN DETALLE
			const btnDetalle = e.target.closest('.scorm-btn-detalle-ins');
			if (btnDetalle) {
				const id = parseInt(btnDetalle.dataset.id, 10);

				if (!id || Number.isNaN(id)) {
					toast('No se pudo identificar la inscripción.', 'error');
					return;
				}

				abrirDetalleInscripcion(id);
			}
		});


		$('scormBtnSyncInscripciones')?.addEventListener('click', async () => {
			await sincronizarTrackingGlobal();
		});


		// Paginación (delegación en el módulo completo)
		$('scormModulo')?.addEventListener('click', e => {
			const btn = e.target.closest('.scorm-pag-btn');
			if (!btn) return;
			const page = parseInt(btn.dataset.page);
			const tipo = btn.dataset.tipo;
			if (tipo === 'sol') {
				_solPage = page;
				_renderSolicitudes();
			} else if (tipo === 'ins') {
				_insPage = page;
				_renderInscripciones();
			}
		});
	}

	// ═══════════════════════════════════════════════════════════════
	// API PÚBLICA
	// ═══════════════════════════════════════════════════════════════

	async function init() {
		if (_initialized) return;
		_initialized = true;

		_bindEventos();
		_activarTabInterno('solicitudes');

		await cargarCursos();
		await cargarSolicitudes(true);
		// Inscripciones se cargan al abrir el tab
	}

	async function refresh() {
		if (_activeInnerTab === 'solicitudes') {
			await cargarSolicitudes(true);
		} else {
			await cargarInscripciones(true);
		}
	}

	window.AdminScorm = { init, refresh, sincronizarDesdeModal };

})();
