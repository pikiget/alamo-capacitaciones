/**
 * admin-matriculas-listado.js
 * Tab 1 — Listado de matrículas con filtros, paginación, Excel y edición por modal.
 * Expone: window.AdminMatriculasListado = { init, refresh }
 */
window.AdminMatriculasListado = (() => {
    'use strict';

    const $ = (id) => document.getElementById(id);

    const API = {
        campanias:  '/api/campanias/listar',
        cursos:     (idCampania) => `/api/cursos/listar?idCampania=${idCampania ?? 0}`,
        grupos:     (idCampania, idCurso) => {
            let url = `/api/admin/grupos?campania=${idCampania}&size=200`;
            if (idCurso) url += `&curso=${idCurso}`;
            return url;
        },
        listado:    '/api/matricula/gestion/listado',
        exportar:   '/api/matricula/gestion/exportar',
        detalle:    (id) => `/api/matricula/gestion/${id}`,
        actualizar: (id) => `/api/matricula/gestion/${id}`,
    };

    const PAGE_SIZE = 20;

    const state = {
        mounted: false,
        page:       0,
        total:      0,
        totalPages: 0,
        editandoId: null,
    };

    // =========================================================================
    // INIT / REFRESH
    // =========================================================================

    async function init() {
        if (state.mounted) return;
        state.mounted = true;
        wireUi();
        await cargarCombosIniciales();
        await buscar();
    }

    function refresh() {
        state.page = 0;
        buscar();
    }

    window.AdminMatriculasListado = { init, refresh };

    // =========================================================================
    // WIRE UI
    // =========================================================================

    function wireUi() {
        $('matListBtnBuscar')?.addEventListener('click',   () => { state.page = 0; buscar(); });
        $('matListBtnLimpiar')?.addEventListener('click',  () => { limpiarFiltros(); buscar(); });
        $('matListBtnExportar')?.addEventListener('click', exportar);

        $('matListFBusqueda')?.addEventListener('keydown', (e) => {
            if (e.key === 'Enter') { state.page = 0; buscar(); }
        });

        $('matListFCampania')?.addEventListener('change', onCampaniaChange);
        $('matListFCurso')?.addEventListener('change',    onCursoChange);

        // Delegación de clicks en tabla
        $('matListTbody')?.addEventListener('click', onTablaClick);

        // Botón guardar del modal
        $('matModalEditarBtnGuardar')?.addEventListener('click', guardarEdicion);
    }

    // =========================================================================
    // COMBOS INICIALES
    // =========================================================================

    async function cargarCombosIniciales() {
        try {
            const campanias = await fetchJson(API.campanias);
            poblarSelectCampanias(campanias);
        } catch (e) {
            console.warn('No se pudieron cargar campañas:', e);
        }
        try {
            const cursos = await fetchJson(API.cursos(0));
            poblarSelectCursos(cursos);
        } catch (e) {
            console.warn('No se pudieron cargar cursos:', e);
        }
        deshabilitarGrupo();
    }

    function poblarSelectCampanias(campanias) {
        const sel = $('matListFCampania');
        if (!sel || !Array.isArray(campanias)) return;
        sel.innerHTML = '<option value="">Todas</option>' +
            campanias.map(c =>
                `<option value="${c.idCampania}">${esc(c.codigoCampania)} ${c.anio || ''}</option>`
            ).join('');
    }

    function poblarSelectCursos(cursos) {
        const sel = $('matListFCurso');
        if (!sel || !Array.isArray(cursos)) return;
        sel.innerHTML = '<option value="">Todos</option>' +
            cursos.map(c =>
                `<option value="${c.idCurso}">${esc(c.nombreCurso)}</option>`
            ).join('');
    }

    // =========================================================================
    // CASCADE — Campaña → Cursos → Grupos
    // =========================================================================

    async function onCampaniaChange() {
        const idCampania = $('matListFCampania')?.value;
        if (!idCampania) {
            const cursos = await fetchJson(API.cursos(0)).catch(() => []);
            poblarSelectCursos(cursos);
            deshabilitarGrupo();
        } else {
            const cursos = await fetchJson(API.cursos(idCampania)).catch(() => []);
            poblarSelectCursos(cursos);
            await cargarGrupos(idCampania, null);
        }
    }

    async function onCursoChange() {
        const idCampania = $('matListFCampania')?.value;
        if (!idCampania) return;
        const idCurso = $('matListFCurso')?.value || null;
        await cargarGrupos(idCampania, idCurso);
    }

    async function cargarGrupos(idCampania, idCurso) {
        const sel = $('matListFGrupo');
        if (!sel) return;
        sel.disabled = true;
        sel.innerHTML = '<option value="">Cargando...</option>';
        try {
            const data   = await fetchJson(API.grupos(idCampania, idCurso));
            const grupos = data.items ?? [];
            sel.innerHTML = '<option value="">Todos</option>' +
                grupos.map(g =>
                    `<option value="${g.idGrupo}">${esc(g.codigoGrupo)} – ${esc(g.nombreGrupo)}</option>`
                ).join('');
            sel.disabled = false;
        } catch (e) {
            console.warn('No se pudieron cargar grupos:', e);
            sel.innerHTML = '<option value="">Error al cargar</option>';
            sel.disabled = true;
        }
    }

    function deshabilitarGrupo() {
        const sel = $('matListFGrupo');
        if (!sel) return;
        sel.innerHTML = '<option value="">— Campaña primero —</option>';
        sel.disabled = true;
        sel.value = '';
    }

    // =========================================================================
    // BUSCAR
    // =========================================================================

    async function buscar() {
        setLoading(true);
        const params = buildParams();
        params.set('page', String(state.page));
        params.set('size', String(PAGE_SIZE));

        try {
            const data = await fetchJson(API.listado + '?' + params.toString());
            renderTabla(data);
        } catch (e) {
            console.error('buscar error:', e);
            const tbody = $('matListTbody');
            if (tbody) tbody.innerHTML =
                `<tr><td colspan="10" class="text-center text-danger py-3">Error al cargar datos</td></tr>`;
        } finally {
            setLoading(false);
        }
    }

    function buildParams() {
        const p   = new URLSearchParams();
        const add = (key, id) => { const v = $(id)?.value?.trim(); if (v) p.set(key, v); };
        add('idCampania',        'matListFCampania');
        add('idCurso',           'matListFCurso');
        add('idGrupo',           'matListFGrupo');
        add('estadoAcademico',   'matListFEstadoAcademico');
        add('busqueda',          'matListFBusqueda');
        return p;
    }

    function limpiarFiltros() {
        ['matListFCampania','matListFCurso','matListFEstadoAcademico','matListFBusqueda']
            .forEach(id => { const el = $(id); if (el) el.value = ''; });
        deshabilitarGrupo();
        fetchJson(API.cursos(0))
            .then(c => poblarSelectCursos(c))
            .catch(() => {});
        state.page = 0;
    }

    // =========================================================================
    // RENDER TABLA
    // =========================================================================

    function renderTabla(data) {
        state.total      = data.totalElements ?? 0;
        state.totalPages = data.totalPages    ?? 0;
        state.page       = data.page          ?? 0;

        const tbody = $('matListTbody');
        if (!tbody) return;

        const rows = data.content ?? [];
        if (rows.length === 0) {
            tbody.innerHTML =
                `<tr><td colspan="10" class="text-center text-muted py-4">Sin resultados</td></tr>`;
            renderPaginacion();
            return;
        }

        tbody.innerHTML = rows.map(row => `
            <tr class="${row.inconsistenciaCursoCampania ? 'table-warning' : ''}">
                <td class="fw-mono">${esc(row.dni)}</td>
                <td>${esc(row.trabajador)}</td>
                <td>${esc(row.telefono  || '—')}</td>
                <td class="small">${esc(row.correo    || '—')}</td>
                <td class="small">${esc(row.campania  || '—')}</td>
                <td class="small">${esc(row.curso     || '—')}</td>
                <td>${esc(row.grupo || '—')}</td>
                <td>${badgeEstadoAcademico(row.estadoAcademico)}</td>
                <td class="small text-muted">${esc(row.fechaMatricula || '—')}</td>
                <td class="text-center text-nowrap">
                    ${row.inconsistenciaCursoCampania
                        ? `<span class="badge text-bg-warning me-1" title="Inconsistencia curso-campaña">
                               <i class="bi bi-exclamation-triangle"></i>
                           </span>` : ''}
                    <button type="button"
                            class="btn btn-xs btn-outline-primary mat-btn-editar"
                            data-id="${row.idMatricula}"
                            title="Editar">
                        <i class="bi bi-pencil"></i>
                    </button>
                </td>
            </tr>
        `).join('');

        renderPaginacion();
    }

    function renderPaginacion() {
        const info = $('matListPagInfo');
        const nav  = $('matListPagNav');
        if (!info || !nav) return;

        const { page, total, totalPages } = state;
        const from = total === 0 ? 0 : page * PAGE_SIZE + 1;
        const to   = Math.min((page + 1) * PAGE_SIZE, total);
        info.textContent = total === 0 ? 'Sin resultados' : `Mostrando ${from}–${to} de ${total}`;

        if (totalPages <= 1) { nav.innerHTML = ''; return; }

        const pages = [];
        pages.push(mkBtn(page > 0 ? page - 1 : 0, '«', page === 0));
        const start = Math.max(0, page - 2);
        const end   = Math.min(totalPages - 1, page + 2);
        for (let i = start; i <= end; i++) {
            pages.push(mkBtn(i, String(i + 1), false, i === page));
        }
        pages.push(mkBtn(page < totalPages - 1 ? page + 1 : totalPages - 1, '»', page === totalPages - 1));

        nav.innerHTML = pages.join('');
        nav.querySelectorAll('[data-p]').forEach(li => {
            li.querySelector('button')?.addEventListener('click', () => {
                state.page = parseInt(li.dataset.p);
                buscar();
            });
        });
    }

    function mkBtn(p, label, disabled, active = false) {
        return `<li class="page-item ${active ? 'active' : ''} ${disabled ? 'disabled' : ''}" data-p="${p}">
            <button class="page-link">${label}</button>
        </li>`;
    }

    // =========================================================================
    // EXPORTAR EXCEL
    // =========================================================================

    function exportar() {
        const params = buildParams();
        window.location.href = API.exportar + '?' + params.toString();
    }

    // =========================================================================
    // MODAL DE EDICIÓN
    // =========================================================================

    function onTablaClick(e) {
        const btn = e.target.closest('.mat-btn-editar');
        if (btn) abrirModal(parseInt(btn.dataset.id));
    }

    async function abrirModal(idMatricula) {
        state.editandoId = idMatricula;
        const body = $('matModalEditarBody');
        if (!body) return;

        body.innerHTML = `<div class="text-center py-4">
            <span class="spinner-border spinner-border-sm text-secondary"></span> Cargando…
        </div>`;

        const modal = new bootstrap.Modal($('matModalEditar'));
        modal.show();

        try {
            const d = await fetchJson(API.detalle(idMatricula));
            body.innerHTML = renderModalHtml(d);
        } catch (e) {
            body.innerHTML = `<div class="alert alert-danger">No se pudo cargar el detalle.</div>`;
        }
    }

    function renderModalHtml(d) {
        const noSeg = !d.tieneSeguimiento
            ? `<div class="alert alert-warning small mt-2 mb-0">
                   <i class="bi bi-exclamation-triangle me-1"></i>
                   Esta matrícula no tiene seguimiento registrado. El estado académico no podrá editarse.
               </div>` : '';

        return `
        <div class="row g-3 mb-3 small">
            <div class="col-md-3">
                <div class="text-muted">DNI</div>
                <div class="fw-semibold">${esc(d.dni)}</div>
            </div>
            <div class="col-md-5">
                <div class="text-muted">Trabajador</div>
                <div class="fw-semibold">${esc(d.trabajador)}</div>
            </div>
            <div class="col-md-4">
                <div class="text-muted">Código matrícula</div>
                <div>${esc(d.codigoMatricula || '—')}</div>
            </div>
            <div class="col-md-4">
                <div class="text-muted">Campaña</div>
                <div>${esc(d.campania)}</div>
            </div>
            <div class="col-md-4">
                <div class="text-muted">Curso</div>
                <div>${esc(d.curso)}</div>
            </div>
            <div class="col-md-4">
                <div class="text-muted">Grupo</div>
                <div>${esc(d.grupo || '—')}</div>
            </div>
        </div>
        <hr>
        <div class="row g-3">
            <div class="col-md-6">
                <label for="matEditEstadoMatricula" class="form-label small fw-semibold">
                    Estado matrícula
                </label>
                <select id="matEditEstadoMatricula" class="form-select form-select-sm">
                    <option value="VIGENTE"   ${d.estadoMatricula === 'VIGENTE'   ? 'selected' : ''}>VIGENTE</option>
                    <option value="CANCELADO" ${d.estadoMatricula === 'CANCELADO' ? 'selected' : ''}>CANCELADO</option>
                    <option value="CULMINADO" ${d.estadoMatricula === 'CULMINADO' ? 'selected' : ''}>CULMINADO</option>
                </select>
            </div>
            <div class="col-md-6">
                <label for="matEditEstadoAcademico" class="form-label small fw-semibold">
                    Estado académico
                </label>
                <select id="matEditEstadoAcademico" class="form-select form-select-sm"
                        ${!d.tieneSeguimiento ? 'disabled title="Sin seguimiento — no editable"' : ''}>
                    <option value="INDETERMINADO" ${d.estadoAcademico === 'INDETERMINADO' ? 'selected' : ''}>
                        INDETERMINADO
                    </option>
                    <option value="APROBADO"    ${d.estadoAcademico === 'APROBADO'    ? 'selected' : ''}>APROBADO</option>
                    <option value="DESAPROBADO" ${d.estadoAcademico === 'DESAPROBADO' ? 'selected' : ''}>DESAPROBADO</option>
                </select>
                ${noSeg}
            </div>
        </div>
        `;
    }

    async function guardarEdicion() {
        const idMatricula     = state.editandoId;
        const estadoMatricula = $('matEditEstadoMatricula')?.value;
        const estadoAcademico = $('matEditEstadoAcademico')?.value;

        if (!idMatricula) return;

        const btn = $('matModalEditarBtnGuardar');
        const old = btn.innerHTML;
        btn.disabled = true;
        btn.innerHTML = `<span class="spinner-border spinner-border-sm me-1"></span>Guardando…`;

        try {
            await fetchJson(API.actualizar(idMatricula), {
                method: 'PUT',
                body: JSON.stringify({ estadoMatricula, estadoAcademico })
            });

            // Cerrar modal
            bootstrap.Modal.getInstance($('matModalEditar'))?.hide();

            // Refrescar tabla
            await buscar();

            // Notificar al sistema
            window.dispatchEvent(new CustomEvent('admin:data-changed', {
                detail: { source: 'matriculas', action: 'edited' }
            }));

        } catch (e) {
            const body = $('matModalEditarBody');
            if (body) {
                const alert = document.createElement('div');
                alert.className = 'alert alert-danger mt-3 small';
                alert.textContent = e.message || 'Error al guardar cambios.';
                body.appendChild(alert);
            }
        } finally {
            btn.innerHTML = old;
            btn.disabled  = false;
        }
    }

    // =========================================================================
    // BADGES
    // =========================================================================

    function badgeEstadoAcademico(estado) {
        const map = {
            APROBADO:      'text-bg-success',
            DESAPROBADO:   'text-bg-danger',
            INDETERMINADO: 'text-bg-secondary',
        };
        const s = estado || 'INDETERMINADO';
        return `<span class="badge ${map[s] || 'text-bg-secondary'}">${s}</span>`;
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    function setLoading(on) {
        const tbody = $('matListTbody');
        if (on && tbody) {
            tbody.innerHTML = `<tr><td colspan="10" class="text-center text-muted py-4">
                <span class="spinner-border spinner-border-sm me-2"></span>Cargando…
            </td></tr>`;
        }
    }

    async function fetchJson(url, opts = {}) {
        const resp = await fetch(url, {
            headers: { Accept: 'application/json', 'Content-Type': 'application/json', ...(opts.headers || {}) },
            ...opts,
        });
        if (!resp.ok) {
            let msg;
            try { msg = (await resp.json()).message; } catch (_) {}
            throw new Error(msg || `HTTP ${resp.status}`);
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

    return { init, refresh };
})();
