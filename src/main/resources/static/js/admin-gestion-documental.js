/**
 * admin-gestion-documental.js
 * Módulo Gestión Documental — Panel Admin CAPA
 * Expone: window.AdminGestionDocumental = { init, refresh }
 */
(function () {
    'use strict';

    const $ = (id) => document.getElementById(id);

    const API = {
        campanias: '/api/campanias/listar',
        cursos: (idCampania) => `/api/cursos/listar?idCampania=${idCampania ?? 0}`,
        grupos: (idCampania, idCursoCampania) => {
            let url = `/api/admin/grupos?campania=${idCampania}&size=200`;
			if (idCursoCampania) url += `&curso=${idCursoCampania}`;
			return url;
		},
		docResumen: '/api/admin/gestion-documental/documentos/resumen',
		docListado: '/api/admin/gestion-documental/documentos/listado',
		docDetalle: (id) => `/api/admin/gestion-documental/documentos/${id}/detalle`,
		docVer: (id) => `/api/admin/gestion-documental/documentos/${id}/ver`,
		docDescarga: (id) => `/api/admin/gestion-documental/documentos/${id}/download`,
		docExportar: '/api/admin/gestion-documental/documentos/exportar',
		
		certResumen: '/api/admin/gestion-documental/certificados/resumen',
		certListado: '/api/admin/gestion-documental/certificados/listado',
		certDetalle: (id) => `/api/admin/gestion-documental/certificados/${id}/detalle`,
		certVer: (origen, id) => `/api/admin/gestion-documental/certificados/ver/${origen}/${id}`,
		certDescargar: (origen, id) => `/api/admin/gestion-documental/certificados/descargar/${origen}/${id}`,
		certExportar: '/api/admin/gestion-documental/certificados/exportar',
	};

	
	
    const PAGE_SIZE = 20;

    const state = {
        mounted: false,
        activeTab: 'DOC',     // 'DOC' | 'CERT'
        // Documentos
        doc: { page: 0, total: 0, totalPages: 0 },
        // Certificados
        cert: { page: 0, total: 0, totalPages: 0 },
        // Combos cacheados
        campanias: null,
        cursos: null,
    };

    // =========================================================================
    // INIT / REFRESH (expuesto a admin.js)
    // =========================================================================

    function init() {
        if (state.mounted) return;
        state.mounted = true;
        wireUi();
        cargarCombos().then(() => buscarDoc());
    }

    function refresh() {
        if (state.activeTab === 'DOC') buscarDoc();
        else buscarCert();
    }

    window.AdminGestionDocumental = { init, refresh };

    // =========================================================================
    // WIRE UI
    // =========================================================================

    function wireUi() {
        // Tabs
        document.querySelectorAll('[data-gd-tab]').forEach(btn => {
            btn.addEventListener('click', () => activarTab(btn.dataset.gdTab));
        });

        // Documentos
        $('gdDocBtnBuscar')?.addEventListener('click', () => { state.doc.page = 0; buscarDoc(); });
        $('gdDocBtnLimpiar')?.addEventListener('click', () => { limpiarFiltrosDoc(); buscarDoc(); });
        $('gdBtnRefrescar')?.addEventListener('click', refresh);

        // Enter en campos de búsqueda doc
        ['gdDocFBusqueda', 'gdDocFTelefono'].forEach(id => {
            $(id)?.addEventListener('keydown', e => { if (e.key === 'Enter') { state.doc.page = 0; buscarDoc(); } });
        });

        // Filtros rápidos documentos
        document.querySelectorAll('[data-gd-doc-quick]').forEach(btn => {
            btn.addEventListener('click', () => {
                const val = btn.dataset.gdDocQuick;
                const sel = $('gdDocFEstadoDoc');
                if (sel) sel.value = sel.value === val ? '' : val;
                state.doc.page = 0;
                buscarDoc();
            });
        });

        // Cascade — Documentos
        $('gdDocFCampania')?.addEventListener('change', () => onDocCampaniaChange());
        $('gdDocFCurso')?.addEventListener('change', () => onDocCursoChange());

        // Cascade — Certificados
        $('gdCertFCampania')?.addEventListener('change', () => onCertCampaniaChange());
        $('gdCertFCurso')?.addEventListener('change', () => onCertCursoChange());

        // Certificados
        $('gdCertBtnBuscar')?.addEventListener('click', () => { state.cert.page = 0; buscarCert(); });
        $('gdCertBtnLimpiar')?.addEventListener('click', () => { limpiarFiltrosCert(); buscarCert(); });

        ['gdCertFBusqueda'].forEach(id => {
            $(id)?.addEventListener('keydown', e => { if (e.key === 'Enter') { state.cert.page = 0; buscarCert(); } });
        });

		$('gdDocBtnExportar')?.addEventListener('click', exportarDocumentosExcel);
		$('gdCertBtnExportar')?.addEventListener('click', exportarCertificadosExcel);
		
        // Delegación: tabla documentos → botón detalle
        $('gdDocTbody')?.addEventListener('click', onDocTableClick);

        // Delegación: tabla certificados → botón detalle
        $('gdCertTbody')?.addEventListener('click', onCertTableClick);
    }

    // =========================================================================
    // TABS
    // =========================================================================

    function activarTab(tab) {
        state.activeTab = tab;
        const isDoc = tab === 'DOC';

        $('gdPanelDoc')?.classList.toggle('d-none', !isDoc);
        $('gdPanelCert')?.classList.toggle('d-none', isDoc);

        $('gdTabDocBtn')?.classList.toggle('active', isDoc);
        $('gdTabCertBtn')?.classList.toggle('active', !isDoc);

        if (isDoc && state.doc.total === 0) buscarDoc();
        if (!isDoc && state.cert.total === 0) buscarCert();
    }
	
	
	// =========================================================================
	// EXPORTACION A EXCEL
	// =========================================================================
	
	function exportarDocumentosExcel() {
	    const params = buildDocParams();
	    descargarArchivo(API.docExportar, params, 'gestion-documental-documentos.xlsx');
	}

	function exportarCertificadosExcel() {
	    const params = buildCertParams();
	    descargarArchivo(API.certExportar, params, 'gestion-documental-certificados.xlsx');
	}

	async function descargarArchivo(urlBase, params, fallbackFileName) {
	    const url = `${urlBase}?${params.toString()}`;

	    try {
	        const resp = await fetch(url, {
	            method: 'GET',
	            credentials: 'same-origin'
	        });

	        if (!resp.ok) {
	            const txt = await resp.text().catch(() => '');
	            throw new Error(txt || `HTTP ${resp.status}`);
	        }

	        const blob = await resp.blob();
	        const contentDisposition = resp.headers.get('Content-Disposition') || '';
	        const fileName = extraerNombreArchivo(contentDisposition) || fallbackFileName;

	        const blobUrl = window.URL.createObjectURL(blob);
	        const a = document.createElement('a');
	        a.href = blobUrl;
	        a.download = fileName;
	        document.body.appendChild(a);
	        a.click();
	        a.remove();
	        window.URL.revokeObjectURL(blobUrl);
	    } catch (e) {
	        console.error('Error al descargar archivo:', e);
	        alert('No se pudo generar el Excel.');
	    }
	}

	function extraerNombreArchivo(contentDisposition) {
	    const match = /filename="([^"]+)"/i.exec(contentDisposition);
	    return match ? match[1] : null;
	}
	
	
    // =========================================================================
    // COMBOS
    // =========================================================================

    async function cargarCombos() {
        try {
            state.campanias = await fetchJson(API.campanias);
            poblarSelectCampanias('gdDocFCampania', state.campanias);
            poblarSelectCampanias('gdCertFCampania', state.campanias);
        } catch (e) {
            console.warn('No se pudieron cargar campañas:', e);
        }
        try {
            state.cursos = await fetchJson(API.cursos(0));
            poblarSelectCursos('gdDocFCurso', state.cursos);
            poblarSelectCursos('gdCertFCurso', state.cursos);
        } catch (e) {
            console.warn('No se pudieron cargar cursos:', e);
        }
        // Grupos deshabilitados hasta que se seleccione una campaña
        deshabilitarGrupo('gdDocFGrupo');
        deshabilitarGrupo('gdCertFGrupo');
    }

    function poblarSelectCampanias(selectId, campanias) {
        const sel = $(selectId);
        if (!sel || !Array.isArray(campanias)) return;
        sel.innerHTML = '<option value="">Todas</option>' +
            campanias.map(c => `<option value="${c.idCampania}">${esc(c.codigoCampania)} ${c.anio || ''}</option>`).join('');
    }

    function poblarSelectCursos(selectId, cursos) {
        const sel = $(selectId);
        if (!sel || !Array.isArray(cursos)) return;
        sel.innerHTML = '<option value="">Todos</option>' +
            cursos.map(c => `<option value="${c.idCurso}">${esc(c.nombreCurso)}</option>`).join('');
    }

    // =========================================================================
    // CASCADE — Documentos
    // =========================================================================

    async function onDocCampaniaChange() {
        const idCampania = $('gdDocFCampania')?.value;
        if (!idCampania) {
            // Campaña deseleccionada: recargar todos los cursos, deshabilitar grupo
            const cursos = await fetchJson(API.cursos(0)).catch(() => []);
            poblarSelectCursos('gdDocFCurso', cursos);
            deshabilitarGrupo('gdDocFGrupo');
        } else {
            // Campaña seleccionada: filtrar cursos y habilitar grupo
            const cursos = await fetchJson(API.cursos(idCampania)).catch(() => []);
            poblarSelectCursos('gdDocFCurso', cursos);
            await cargarGrupos('gdDocFGrupo', idCampania, null);
        }
    }

    async function onDocCursoChange() {
        const idCampania = $('gdDocFCampania')?.value;
        if (!idCampania) return; // grupo sigue deshabilitado
        const idCurso = $('gdDocFCurso')?.value || null;
        await cargarGrupos('gdDocFGrupo', idCampania, idCurso);
    }

    // =========================================================================
    // CASCADE — Certificados
    // =========================================================================

    async function onCertCampaniaChange() {
        const idCampania = $('gdCertFCampania')?.value;
        if (!idCampania) {
            const cursos = await fetchJson(API.cursos(0)).catch(() => []);
            poblarSelectCursos('gdCertFCurso', cursos);
            deshabilitarGrupo('gdCertFGrupo');
        } else {
            const cursos = await fetchJson(API.cursos(idCampania)).catch(() => []);
            poblarSelectCursos('gdCertFCurso', cursos);
            await cargarGrupos('gdCertFGrupo', idCampania, null);
        }
    }

    async function onCertCursoChange() {
        const idCampania = $('gdCertFCampania')?.value;
        if (!idCampania) return;
        const idCurso = $('gdCertFCurso')?.value || null;
        await cargarGrupos('gdCertFGrupo', idCampania, idCurso);
    }

    // =========================================================================
    // CASCADE — Helpers
    // =========================================================================

    async function cargarGrupos(selectId, idCampania, idCursoCampania) {
        const sel = $(selectId);
        if (!sel) return;
        sel.disabled = true;
        sel.innerHTML = '<option value="">Cargando...</option>';
        try {
            const data = await fetchJson(API.grupos(idCampania, idCursoCampania));
            const grupos = data.items ?? [];
            sel.innerHTML = '<option value="">Todos</option>' +
                grupos.map(g => `<option value="${g.idGrupo}">${esc(g.codigoGrupo)} – ${esc(g.nombreGrupo)}</option>`).join('');
            sel.disabled = false;
        } catch (e) {
            console.warn('No se pudieron cargar grupos:', e);
            sel.innerHTML = '<option value="">Error al cargar</option>';
            sel.disabled = true;
        }
    }

    function deshabilitarGrupo(selectId) {
        const sel = $(selectId);
        if (!sel) return;
        sel.innerHTML = '<option value="">— Seleccione campaña primero —</option>';
        sel.disabled = true;
        sel.value = '';
    }

    // =========================================================================
    // DOCUMENTOS — Buscar
    // =========================================================================

    async function buscarDoc() {
        setTbodyLoading('gdDocTbody', 9);

        const params = buildDocParams();
        params.set('page', String(state.doc.page));
        params.set('size', String(PAGE_SIZE));

        try {
            const [resumen, listado] = await Promise.all([
                fetchJson(API.docResumen + '?' + params.toString()),
                fetchJson(API.docListado + '?' + params.toString()),
            ]);
            renderDocResumen(resumen);
            renderDocTabla(listado);
        } catch (e) {
            console.error('buscarDoc error:', e);
            $('gdDocTbody').innerHTML = `<tr><td colspan="9" class="text-center text-danger py-3">Error al cargar datos</td></tr>`;
        }
    }

    function buildDocParams() {
        const p = new URLSearchParams();
        const add = (key, id) => { const v = $(id)?.value?.trim(); if (v) p.set(key, v); };
        add('idCampania', 'gdDocFCampania');
        add('idCurso', 'gdDocFCurso');
        add('idGrupo', 'gdDocFGrupo');
        add('estadoRegistro', 'gdDocFEstadoReg');
        add('estadoDocumental', 'gdDocFEstadoDoc');
        add('busqueda', 'gdDocFBusqueda');
        add('telefono', 'gdDocFTelefono');
        add('fechaDesde', 'gdDocFFechaDesde');
        add('fechaHasta', 'gdDocFFechaHasta');
        add('tipoFaltante', 'gdDocFTipoFaltante');
        return p;
    }

    function limpiarFiltrosDoc() {
        ['gdDocFCampania','gdDocFCurso','gdDocFEstadoReg','gdDocFEstadoDoc',
         'gdDocFTipoFaltante','gdDocFBusqueda','gdDocFTelefono','gdDocFFechaDesde','gdDocFFechaHasta']
            .forEach(id => { const el = $(id); if (el) el.value = ''; });
        deshabilitarGrupo('gdDocFGrupo');
        // Reload all cursos since campaña was cleared
        fetchJson(API.cursos(0)).then(c => poblarSelectCursos('gdDocFCurso', c)).catch(() => {});
        state.doc.page = 0;
    }

    // =========================================================================
    // DOCUMENTOS — Render Resumen
    // =========================================================================

    function renderDocResumen(r) {
        if (!r) return;
        setText('gdDocCardTotal', r.totalPersonas ?? '—');
        setText('gdDocCardCompletos', r.completos ?? '—');
        setText('gdDocCardIncompletos', r.incompletos ?? '—');
        setText('gdDocCardPct', r.porcentajeCompletitud != null ? r.porcentajeCompletitud + '%' : '—');
        setText('gdDocCardDni', r.conDniCompleto ?? '—');
        setText('gdDocCardBoleta', r.conBoleta ?? '—');
        setText('gdDocCardCarnet', r.conCarnet ?? '—');
        setText('gdDocCardDniParcial', r.dniParcial ?? '—');
    }

    // =========================================================================
    // DOCUMENTOS — Render Tabla
    // =========================================================================

    function renderDocTabla(data) {
        const tbody = $('gdDocTbody');
        if (!tbody) return;

        state.doc.total = data.totalElements ?? 0;
        state.doc.totalPages = data.totalPages ?? 0;
        state.doc.page = data.page ?? 0;

        const rows = data.content ?? [];
        if (rows.length === 0) {
            tbody.innerHTML = `<tr><td colspan="9" class="text-center text-muted py-4">Sin resultados</td></tr>`;
            renderPaginacion('gdDocPagInfo', 'gdDocPagNav', state.doc, () => buscarDoc());
            return;
        }

        tbody.innerHTML = rows.map(row => `
            <tr>
                <td class="fw-mono">${esc(row.dni)}</td>
                <td>${esc(row.nombreCompleto || ( row.apellidos + ' ' + row.nombres ))}</td>
                <td>${esc(row.telefono || '—')}</td>
                <td>${badgeDoc(row.tieneBoleta)}</td>
                <td>${badgeDoc(row.tieneCarnet)}</td>
                <td>${badgeDni(row.estadoDni)}</td>
                <td>${badgeEstadoDoc(row.estadoDocumental)}</td>
                <td class="small text-muted">${esc(row.fechaUltimaCarga || '—')}</td>
                <td>
                    <button type="button" class="btn btn-xs btn-outline-primary gd-btn-doc-detalle"
                            data-id="${row.idPersona}" title="Ver detalle">
                        <i class="bi bi-eye"></i>
                    </button>
                </td>
            </tr>
        `).join('');

        renderPaginacion('gdDocPagInfo', 'gdDocPagNav', state.doc, () => buscarDoc());
    }

    // =========================================================================
    // CERTIFICADOS — Buscar
    // =========================================================================

    async function buscarCert() {
        setTbodyLoading('gdCertTbody', 9);

        const params = buildCertParams();
        params.set('page', String(state.cert.page));
        params.set('size', String(PAGE_SIZE));

        try {
            const [resumen, listado] = await Promise.all([
                fetchJson(API.certResumen + '?' + params.toString()),
                fetchJson(API.certListado + '?' + params.toString()),
            ]);
            renderCertResumen(resumen);
            renderCertTabla(listado);
        } catch (e) {
            console.error('buscarCert error:', e);
            $('gdCertTbody').innerHTML = `<tr><td colspan="10" class="text-center text-danger py-3">Error al cargar datos</td></tr>`;
        }
    }

    function buildCertParams() {
        const p = new URLSearchParams();
        const add = (key, id) => { const v = $(id)?.value?.trim(); if (v) p.set(key, v); };
        add('idCampania', 'gdCertFCampania');
        add('idCurso', 'gdCertFCurso');
        add('idGrupo', 'gdCertFGrupo');
        add('tieneCertificado', 'gdCertFTiene');
		add('estadoAcademico', 'gdCertFEstadoAcademico');
        add('busqueda', 'gdCertFBusqueda');
        add('fechaDesde', 'gdCertFFechaDesde');
        add('fechaHasta', 'gdCertFFechaHasta');
        return p;
    }

    function limpiarFiltrosCert() {
        ['gdCertFCampania','gdCertFCurso','gdCertFTiene', 'gdCertFEstadoAcademico',
         'gdCertFBusqueda','gdCertFFechaDesde','gdCertFFechaHasta']
            .forEach(id => { const el = $(id); if (el) el.value = ''; });
        deshabilitarGrupo('gdCertFGrupo');
        fetchJson(API.cursos(0)).then(c => poblarSelectCursos('gdCertFCurso', c)).catch(() => {});
        state.cert.page = 0;
    }

    // =========================================================================
    // CERTIFICADOS — Render Resumen
    // =========================================================================

    function renderCertResumen(r) {
        if (!r) return;
        setText('gdCertCardTotal', r.totalMatriculas ?? '—');
        setText('gdCertCardCon', r.conCertificado ?? '—');
        setText('gdCertCardSin', r.sinCertificado ?? '—');
        setText('gdCertCardPct', r.porcentajeAvance != null ? r.porcentajeAvance + '%' : '—');
    }

    // =========================================================================
    // CERTIFICADOS — Render Tabla
    // =========================================================================

    function renderCertTabla(data) {
        const tbody = $('gdCertTbody');
        if (!tbody) return;

        state.cert.total = data.totalElements ?? 0;
        state.cert.totalPages = data.totalPages ?? 0;
        state.cert.page = data.page ?? 0;

        const rows = data.content ?? [];
        if (rows.length === 0) {
            tbody.innerHTML = `<tr><td colspan="10" class="text-center text-muted py-4">Sin resultados</td></tr>`;
            renderPaginacion('gdCertPagInfo', 'gdCertPagNav', state.cert, () => buscarCert());
            return;
        }

        tbody.innerHTML = rows.map(row => `
            <tr>
                <td class="fw-mono">${esc(row.dni)}</td>
                <td>${esc(row.nombreCompleto)}</td>
                <td class="small">${esc(row.campania || '—')}</td>
                <td class="small">${esc(row.curso || '—')}</td>
                <td class="small">${esc(row.grupo || '—')}</td>
				<td>${badgeEstadoAcademico(row.estadoAcademico)}</td>
                <td>${badgeCert(row.estadoCertificado)}</td>
                <td>${badgeFuente(row.fuente)}</td>
                <td class="small text-muted">${esc(row.fechaCarga || '—')}</td>
                <td>
                    ${row.estadoCertificado === 'CARGADO' && row.archivoDisponible ? `
                        <button type="button" class="btn btn-xs btn-outline-secondary gd-btn-cert-ver"
                                data-origen="${esc(row.origenCertificado)}" data-id="${row.idCertificado}" title="Ver">
                            <i class="bi bi-eye"></i>
                        </button>
                        <a class="btn btn-xs btn-outline-primary"
                           href="${API.certDescargar(row.origenCertificado, row.idCertificado)}" title="Descargar">
                            <i class="bi bi-download"></i>
                        </a>
                    ` : ''}
                    <button type="button" class="btn btn-xs btn-outline-dark gd-btn-cert-detalle"
                            data-id="${row.idMatricula}" title="Detalle">
                        <i class="bi bi-info-circle"></i>
                    </button>
                </td>
            </tr>
        `).join('');

        renderPaginacion('gdCertPagInfo', 'gdCertPagNav', state.cert, () => buscarCert());
    }

    // =========================================================================
    // EVENTOS TABLA — Documentos
    // =========================================================================

    function onDocTableClick(e) {
        const btn = e.target.closest('.gd-btn-doc-detalle');
        if (btn) abrirModalDocDetalle(parseInt(btn.dataset.id));
    }

	
    async function abrirModalDocDetalle(idPersona) {
        const body = $('gdModalDocDetalleBody');
        if (!body) return;
        body.innerHTML = '<div class="text-center py-4"><div class="spinner-border spinner-border-sm text-secondary"></div></div>';

        const modal = new bootstrap.Modal($('gdModalDocDetalle'));
        modal.show();

        try {
            const d = await fetchJson(API.docDetalle(idPersona));
            body.innerHTML = renderDocDetalleHtml(d);
            // Wire preview buttons dentro del modal
			body.querySelectorAll('.gd-btn-doc-ver').forEach(btn => {
			    btn.addEventListener('click', () => {
			        abrirPreview(API.docVer(btn.dataset.id), API.docDescarga(btn.dataset.id));
			    });
			});
	        } catch (e) {
            body.innerHTML = `<div class="alert alert-danger">No se pudo cargar el detalle.</div>`;
        }
    }

    function renderDocDetalleHtml(d) {
        if (!d) return '<div class="alert alert-warning">Sin datos</div>';

        const estadoBadge = badgeEstadoDoc(d.estadoDocumental);
        const dniBadge = badgeDni(d.estadoDni);

        return `
        <div class="row g-3 mb-3">
            <div class="col-md-6">
                <div class="small text-muted">DNI</div>
                <div class="fw-semibold">${esc(d.dni)}</div>
            </div>
            <div class="col-md-6">
                <div class="small text-muted">Nombres y apellidos</div>
                <div class="fw-semibold">${esc(d.apellidos)} ${esc(d.nombres)}</div>
            </div>
            <div class="col-md-6">
                <div class="small text-muted">Teléfono</div>
                <div>${esc(d.telefono || '—')}</div>
            </div>
            <div class="col-md-3">
                <div class="small text-muted">Estado documental</div>
                <div>${estadoBadge}</div>
            </div>
            <div class="col-md-3">
                <div class="small text-muted">DNI</div>
                <div>${dniBadge}</div>
            </div>
        </div>
        <hr>
        ${renderHistorialSeccion('Boletas de pago', d.historialBoletas)}
        ${renderHistorialSeccion('Carnet CONA', d.historialCarnets)}
        ${renderHistorialSeccion('DNI', d.historialDni)}
        ${renderHistorialSeccion('DNI Frontal', d.historialDniFrontal)}
        ${renderHistorialSeccion('DNI Trasero', d.historialDniTrasero)}
        `;
    }

    function renderHistorialSeccion(titulo, items) {
        if (!items || items.length === 0) {
            return `<div class="mb-3">
                <div class="fw-semibold small text-muted mb-1">${esc(titulo)}</div>
                <div class="text-muted small fst-italic">Sin documentos</div>
            </div>`;
        }
        const filas = items.map(item => `
            <tr>
                <td>${badgeEstadoRevision(item.estadoRevision)}</td>
                <td class="small">${esc(item.nombreArchivo || '—')}</td>
                <td class="small text-muted">${esc(item.fechaCarga || '—')}</td>
                <td>
                    ${item.archivoDisponible ? `
                        <button type="button" class="btn btn-xs btn-outline-secondary gd-btn-doc-ver" data-id="${item.idDocumento}" title="Ver">
                            <i class="bi bi-eye"></i>
                        </button>
                        <a class="btn btn-xs btn-outline-primary" href="${API.docDescarga(item.idDocumento)}" title="Descargar">
                            <i class="bi bi-download"></i>
                        </a>
                    ` : '<span class="badge text-bg-secondary">Archivo no disponible</span>'}
                </td>
            </tr>
        `).join('');

        return `<div class="mb-3">
            <div class="fw-semibold small mb-1">${esc(titulo)}</div>
            <table class="table table-sm table-bordered mb-0">
                <thead class="table-light"><tr><th>Estado</th><th>Archivo</th><th>Fecha</th><th></th></tr></thead>
                <tbody>${filas}</tbody>
            </table>
        </div>`;
    }

    // =========================================================================
    // EVENTOS TABLA — Certificados
    // =========================================================================

    function onCertTableClick(e) {
        const btnVer = e.target.closest('.gd-btn-cert-ver');
        if (btnVer) {
            const url = API.certVer(btnVer.dataset.origen, btnVer.dataset.id);
            const descUrl = API.certDescargar(btnVer.dataset.origen, btnVer.dataset.id);
            abrirPreview(url, descUrl);
            return;
        }
        const btnDet = e.target.closest('.gd-btn-cert-detalle');
        if (btnDet) abrirModalCertDetalle(parseInt(btnDet.dataset.id));
    }

    async function abrirModalCertDetalle(idMatricula) {
        const body = $('gdModalCertDetalleBody');
        if (!body) return;
        body.innerHTML = '<div class="text-center py-4"><div class="spinner-border spinner-border-sm text-secondary"></div></div>';

        const modal = new bootstrap.Modal($('gdModalCertDetalle'));
        modal.show();

        try {
            const d = await fetchJson(API.certDetalle(idMatricula));
            body.innerHTML = renderCertDetalleHtml(d);
        } catch (e) {
            body.innerHTML = `<div class="alert alert-danger">No se pudo cargar el detalle.</div>`;
        }
    }

    function renderCertDetalleHtml(d) {
        if (!d) return '<div class="alert alert-warning">Sin datos</div>';

        const estadoBadge = badgeCert(d.estadoCertificado);
        const fuenteBadge = badgeFuente(d.fuente);

        const accionesHtml = (d.estadoCertificado === 'CARGADO' && d.archivoDisponible)
            ? `<a class="btn btn-sm btn-outline-secondary me-2"
                   href="${API.certVer(d.origenCertificado, d.idCertificado)}" target="_blank">
                    <i class="bi bi-eye me-1"></i> Ver
               </a>
               <a class="btn btn-sm btn-outline-primary"
                   href="${API.certDescargar(d.origenCertificado, d.idCertificado)}">
                    <i class="bi bi-download me-1"></i> Descargar
               </a>`
            : (d.estadoCertificado === 'CARGADO'
                ? '<span class="badge text-bg-secondary">Archivo no disponible en servidor</span>'
                : '<span class="badge text-bg-danger">Sin certificado</span>');

        return `
        <div class="row g-3 mb-3">
            <div class="col-md-6">
                <div class="small text-muted">DNI</div>
                <div class="fw-semibold">${esc(d.dni)}</div>
            </div>
            <div class="col-md-6">
                <div class="small text-muted">Trabajador</div>
                <div class="fw-semibold">${esc(d.nombreCompleto)}</div>
            </div>
            <div class="col-md-4">
                <div class="small text-muted">Campaña</div>
                <div>${esc(d.campania || '—')}</div>
            </div>
            <div class="col-md-4">
                <div class="small text-muted">Curso</div>
                <div>${esc(d.curso || '—')}</div>
            </div>
            <div class="col-md-4">
                <div class="small text-muted">Grupo</div>
                <div>${esc(d.grupo || '—')}</div>
            </div>
			<div class="col-md-4">
			    <div class="small text-muted">Estado académico</div>
			    <div>${badgeEstadoAcademico(d.estadoAcademico)}</div>
			</div>
        </div>
        <hr>
        <div class="row g-3 mb-3">
            <div class="col-md-4">
                <div class="small text-muted">Estado</div>
                <div>${estadoBadge}</div>
            </div>
            <div class="col-md-4">
                <div class="small text-muted">Fuente</div>
                <div>${fuenteBadge}</div>
            </div>
            <div class="col-md-4">
                <div class="small text-muted">Fecha carga</div>
                <div>${esc(d.fechaCarga || '—')}</div>
            </div>
            ${d.usuarioCarga ? `
            <div class="col-md-4">
                <div class="small text-muted">Usuario carga</div>
                <div class="small">${esc(d.usuarioCarga)}</div>
            </div>` : ''}
            ${d.archivo ? `
            <div class="col-md-8">
                <div class="small text-muted">Archivo</div>
                <div class="small text-break">${esc(d.archivo)}</div>
            </div>` : ''}
        </div>
        <div class="d-flex gap-2 mt-2">
            ${accionesHtml}
        </div>`;
    }

    // =========================================================================
    // MODAL PREVIEW
    // =========================================================================

    function abrirPreview(urlVer, urlDescargar) {
        const iframe = $('gdPreviewIframe');
        const noSop = $('gdPreviewNoSoporte');
        const descLink = $('gdPreviewDescargarLink');

        if (!iframe) return;

        // Detectar si el navegador puede mostrar inline (PDF/imagen)
        const ext = urlVer.split('?')[0].split('.').pop().toLowerCase();
        const soportado = ['pdf', 'jpg', 'jpeg', 'png', 'gif', 'webp'].includes(ext);

        if (soportado || true) {
            // Intentar mostrar en iframe; si falla (e.g. no PDF), mostrar link descarga
            iframe.src = urlVer;
            iframe.classList.remove('d-none');
            noSop?.classList.add('d-none');
        } else {
            iframe.src = '';
            iframe.classList.add('d-none');
            noSop?.classList.remove('d-none');
            if (descLink) descLink.href = urlDescargar;
        }

        new bootstrap.Modal($('gdModalPreview')).show();
    }

    // =========================================================================
    // PAGINACIÓN
    // =========================================================================

    function renderPaginacion(infoId, navId, st, loadFn) {
        const info = $(infoId);
        const nav = $(navId);
        if (!info || !nav) return;

        const { page, total, totalPages } = st;
        const from = total === 0 ? 0 : page * PAGE_SIZE + 1;
        const to = Math.min((page + 1) * PAGE_SIZE, total);
        info.textContent = total === 0 ? 'Sin resultados' : `Mostrando ${from}–${to} de ${total}`;

        if (totalPages <= 1) { nav.innerHTML = ''; return; }

        const pages = [];
        pages.push(mkPageBtn(page > 0 ? page - 1 : 0, '«', page === 0, loadFn));

        const start = Math.max(0, page - 2);
        const end = Math.min(totalPages - 1, page + 2);
        for (let i = start; i <= end; i++) {
            pages.push(mkPageBtn(i, String(i + 1), false, loadFn, i === page));
        }

        pages.push(mkPageBtn(page < totalPages - 1 ? page + 1 : totalPages - 1, '»', page === totalPages - 1, loadFn));

        nav.innerHTML = pages.join('');
        nav.querySelectorAll('[data-gd-page]').forEach(li => {
            li.querySelector('button')?.addEventListener('click', () => {
                st.page = parseInt(li.dataset.gdPage);
                loadFn();
            });
        });
    }

    function mkPageBtn(p, label, disabled, _loadFn, active = false) {
        return `<li class="page-item ${active ? 'active' : ''} ${disabled ? 'disabled' : ''}" data-gd-page="${p}">
            <button class="page-link">${label}</button>
        </li>`;
    }

    // =========================================================================
    // BADGES
    // =========================================================================

	function badgeEstadoAcademico(estado) {
	    const s = String(estado || 'INDETERMINADO').toUpperCase();
	    const map = {
	        APROBADO: 'text-bg-success',
	        DESAPROBADO: 'text-bg-danger',
	        INDETERMINADO: 'text-bg-secondary'
	    };
	    return `<span class="badge ${map[s] || 'text-bg-secondary'}">${s}</span>`;
	}
	
    function badgeDoc(tiene) {
        return tiene
            ? '<span class="badge text-bg-success">APROBADO</span>'
            : '<span class="badge text-bg-secondary">NO TIENE</span>';
    }

    function badgeDni(estado) {
        const map = {
            COMPLETO: 'text-bg-success',
            PARCIAL: 'text-bg-warning',
            FALTANTE: 'text-bg-danger',
        };
        return `<span class="badge ${map[estado] || 'text-bg-secondary'}">${estado || '—'}</span>`;
    }

    function badgeEstadoDoc(estado) {
        const map = {
            COMPLETO: 'text-bg-success',
            INCOMPLETO: 'text-bg-danger',
            DNI_PARCIAL: 'text-bg-warning',
            SIN_DOCUMENTOS: 'text-bg-dark',
        };
        return `<span class="badge ${map[estado] || 'text-bg-secondary'}">${estado || '—'}</span>`;
    }

    function badgeCert(estado) {
        return estado === 'CARGADO'
            ? '<span class="badge text-bg-success">CARGADO</span>'
            : '<span class="badge text-bg-danger">SIN CERTIFICADO</span>';
    }

    function badgeFuente(fuente) {
        if (!fuente) return '—';
        const map = { TRAZADO: 'text-bg-primary', HISTORICO: 'text-bg-secondary' };
        return `<span class="badge ${map[fuente] || 'text-bg-light text-dark'}">${fuente}</span>`;
    }

    function badgeEstadoRevision(estado) {
        const s = String(estado || '').toUpperCase();
        const map = {
            APROBADO: 'text-bg-success',
            SUBIDO: 'text-bg-primary',
            RECHAZADO: 'text-bg-danger',
            OBSERVADO: 'text-bg-warning',
        };
        return `<span class="badge ${map[s] || 'text-bg-secondary'}">${s}</span>`;
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    async function fetchJson(url, opts = {}) {
        const resp = await fetch(url, {
            headers: { Accept: 'application/json', ...(opts.headers || {}) },
            ...opts,
        });
        if (!resp.ok) {
            const txt = await resp.text().catch(() => '');
            throw new Error(txt || `HTTP ${resp.status}`);
        }
        return resp.json();
    }

    function esc(str) {
        return String(str ?? '')
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;');
    }

    function setText(id, val) {
        const el = $(id);
        if (el) el.textContent = String(val ?? '—');
    }

    function setTbodyLoading(tbodyId, cols) {
        const el = $(tbodyId);
        if (el) el.innerHTML = `<tr><td colspan="${cols}" class="text-center text-muted py-4">
            <span class="spinner-border spinner-border-sm me-2"></span>Cargando...
        </td></tr>`;
    }

})();
