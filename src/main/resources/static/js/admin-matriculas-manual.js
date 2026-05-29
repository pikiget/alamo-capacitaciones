/**
 * admin-matriculas-manual.js
 * Tab 2 — Matrículas faltantes (lógica original casi intacta)
 * Expone: window.AdminMatriculasManual = { init, refresh }
 */
window.AdminMatriculasManual = (() => {
    'use strict';

    let initialized = false;
    let previewActual = null;

    const $ = (id) => document.getElementById(id);

    function escapeHtml(str) {
        return String(str ?? '')
            .replaceAll('&', '&amp;')
            .replaceAll('<', '&lt;')
            .replaceAll('>', '&gt;')
            .replaceAll('"', '&quot;')
            .replaceAll("'", '&#039;');
    }

    async function fetchJson(url, opts = {}) {
        const resp = await fetch(url, {
            headers: {
                'Accept': 'application/json',
                'Content-Type': 'application/json',
                ...(opts.headers || {})
            },
            ...opts
        });
        let data = null;
        try { data = await resp.json(); } catch (_) {}
        if (!resp.ok) throw new Error(data?.message || `HTTP ${resp.status}`);
        return data;
    }

    function resetResultado() {
        const box = $('matriculasResultado');
        if (!box) return;
        box.className = 'matriculas-empty';
        box.innerHTML = `
            Aquí se mostrará la validación previa del DNI, campaña y curso,
            así como el resultado final del proceso.
        `;
    }

    function setEstadoPreview(texto) {
        const el = $('mat_estado_preview');
        if (el) el.value = texto || '';
    }

    function limpiarFormulario() {
        $('mat_campania').value = '';
        $('mat_curso').innerHTML = `<option value="">Seleccione primero una campaña</option>`;
        $('mat_curso').disabled = true;
        $('mat_dni').value = '';
        $('mat_observacion').value = '';
        $('btnMatriculasGuardar').disabled = true;
        previewActual = null;
        setEstadoPreview('Pendiente de validación');
        resetResultado();
    }

    function validarDni(dni) {
        return /^\d{8}$/.test(dni);
    }

    async function cargarCampanias() {
        const data = await fetchJson('/api/matricula/manual/campanias');
        const sel = $('mat_campania');
        if (!sel) return;
        sel.innerHTML = `<option value="">Seleccione una campaña</option>` +
            (data.data || []).map(c =>
                `<option value="${c.idCampania}">${escapeHtml(c.nombreMostrar)}</option>`
            ).join('');
    }

    async function cargarCursosPorCampania(idCampania) {
        const sel = $('mat_curso');
        if (!sel) return;
        if (!idCampania) {
            sel.innerHTML = `<option value="">Seleccione primero una campaña</option>`;
            sel.disabled = true;
            return;
        }
        const data = await fetchJson(`/api/matricula/manual/campanias/${idCampania}/cursos`);
        const items = data.data || [];
        sel.innerHTML = `<option value="">Seleccione un curso</option>` +
            items.map(x =>
                `<option value="${x.idCursoCampania}">${escapeHtml(x.nombreCurso)}</option>`
            ).join('');
        sel.disabled = false;
    }

    function renderPreview(data) {
        const box = $('matriculasResultado');
        if (!box) return;
        const statusClass =
            data.accion === 'BLOQUEADO' ? 'matriculas-status matriculas-status--error' :
            data.accion === 'REEMPLAZAR' ? 'matriculas-status matriculas-status--warn' :
            'matriculas-status matriculas-status--ok';

        box.className = 'matriculas-result-box';
        box.innerHTML = `
            <h4 class="matriculas-result-box__title">Resultado de validación</h4>
            <div><span class="${statusClass}">${escapeHtml(data.accion)}</span></div>
            <div class="matriculas-kpi">
                <div class="matriculas-kpi__item">
                    <div class="matriculas-kpi__label">Usuario</div>
                    <div class="matriculas-kpi__value">${escapeHtml(data.usuarioNombreCompleto || '-')}</div>
                </div>
                <div class="matriculas-kpi__item">
                    <div class="matriculas-kpi__label">DNI</div>
                    <div class="matriculas-kpi__value">${escapeHtml(data.dni || '-')}</div>
                </div>
                <div class="matriculas-kpi__item">
                    <div class="matriculas-kpi__label">Campaña</div>
                    <div class="matriculas-kpi__value">${escapeHtml(data.campaniaNombre || '-')}</div>
                </div>
                <div class="matriculas-kpi__item">
                    <div class="matriculas-kpi__label">Curso</div>
                    <div class="matriculas-kpi__value">${escapeHtml(data.cursoNombre || '-')}</div>
                </div>
            </div>
            <ul class="matriculas-detail-list">
                <li>Registro previo en campaña: <strong>${data.existeRegistroPrevio ? 'Sí' : 'No'}</strong></li>
                <li>Seguimiento previo: <strong>${data.existeSeguimientoPrevio ? 'Sí' : 'No'}</strong></li>
                <li>Matrícula previa: <strong>${data.existeMatriculaPrevia ? 'Sí' : 'No'}</strong></li>
                <li>Mensaje: <strong>${escapeHtml(data.message || '-')}</strong></li>
            </ul>
        `;
    }

    function renderFinal(data) {
        const box = $('matriculasResultado');
        if (!box) return;
        box.className = 'matriculas-result-box';
        box.innerHTML = `
            <h4 class="matriculas-result-box__title">Proceso completado</h4>
            <div><span class="matriculas-status matriculas-status--ok">OK</span></div>
            <div class="matriculas-kpi">
                <div class="matriculas-kpi__item">
                    <div class="matriculas-kpi__label">Nuevo registro</div>
                    <div class="matriculas-kpi__value">${escapeHtml(data.idRegistroNuevo)}</div>
                </div>
                <div class="matriculas-kpi__item">
                    <div class="matriculas-kpi__label">Nueva matrícula</div>
                    <div class="matriculas-kpi__value">${escapeHtml(data.idMatriculaNueva)}</div>
                </div>
                <div class="matriculas-kpi__item">
                    <div class="matriculas-kpi__label">Código matrícula</div>
                    <div class="matriculas-kpi__value">${escapeHtml(data.codigoMatricula || '-')}</div>
                </div>
                <div class="matriculas-kpi__item">
                    <div class="matriculas-kpi__label">Acción ejecutada</div>
                    <div class="matriculas-kpi__value">${escapeHtml(data.accionEjecutada || '-')}</div>
                </div>
            </div>
            <ul class="matriculas-detail-list">
                <li>${escapeHtml(data.message || 'Matrícula manual creada correctamente.')}</li>
            </ul>
        `;
    }

    async function validarPreview() {
        const idCampania     = $('mat_campania')?.value?.trim();
        const idCursoCampania = $('mat_curso')?.value?.trim();
        const dni            = $('mat_dni')?.value?.trim();
        const observacion    = $('mat_observacion')?.value?.trim();

        if (!idCampania)           throw new Error('Seleccione una campaña.');
        if (!idCursoCampania)      throw new Error('Seleccione un curso.');
        if (!validarDni(dni))      throw new Error('Ingrese un DNI válido de 8 dígitos.');

        const data = await fetchJson('/api/matricula/manual/preview', {
            method: 'POST',
            body: JSON.stringify({
                idCampania: Number(idCampania),
                idCursoCampania: Number(idCursoCampania),
                dni,
                observacion
            })
        });

        previewActual = data.data;
        renderPreview(previewActual);

        if (previewActual.accion === 'BLOQUEADO') {
            setEstadoPreview('Bloqueado');
            $('btnMatriculasGuardar').disabled = true;
        } else if (previewActual.accion === 'REEMPLAZAR') {
            setEstadoPreview('Listo para reemplazo');
            $('btnMatriculasGuardar').disabled = false;
        } else {
            setEstadoPreview('Listo para creación');
            $('btnMatriculasGuardar').disabled = false;
        }
    }

    async function guardarMatricula() {
        const idCampania     = $('mat_campania')?.value?.trim();
        const idCursoCampania = $('mat_curso')?.value?.trim();
        const dni            = $('mat_dni')?.value?.trim();
        const observacion    = $('mat_observacion')?.value?.trim();

        if (!idCampania)      throw new Error('Seleccione una campaña.');
        if (!idCursoCampania) throw new Error('Seleccione un curso.');
        if (!validarDni(dni)) throw new Error('Ingrese un DNI válido de 8 dígitos.');

        const btn = $('btnMatriculasGuardar');
        const old = btn.innerHTML;
        btn.disabled = true;
        btn.innerHTML = `<span class="spinner-border spinner-border-sm me-2"></span>Procesando...`;

        try {
            const data = await fetchJson('/api/matricula/manual/crear', {
                method: 'POST',
                body: JSON.stringify({
                    idCampania: Number(idCampania),
                    idCursoCampania: Number(idCursoCampania),
                    dni,
                    observacion
                })
            });

            renderFinal(data.data);
            setEstadoPreview('Matrícula generada');
            previewActual = null;

            // Notifica al coordinador para refrescar el listado
            window.dispatchEvent(new CustomEvent('admin:data-changed', {
                detail: { source: 'matriculas', action: 'manual-created' }
            }));
        } finally {
            btn.innerHTML = old;
            btn.disabled  = false;
        }
    }

    function bindEvents() {
        $('mat_campania')?.addEventListener('change', async (e) => {
            $('btnMatriculasGuardar').disabled = true;
            previewActual = null;
            setEstadoPreview('Pendiente de validación');
            resetResultado();
            await cargarCursosPorCampania(e.target.value);
        });

        $('mat_dni')?.addEventListener('input', (e) => {
            e.target.value = (e.target.value || '').replace(/\D/g, '').slice(0, 8);
        });

        $('btnMatriculasLimpiar')?.addEventListener('click', limpiarFormulario);

        $('btnMatriculasValidar')?.addEventListener('click', async () => {
            try {
                await validarPreview();
            } catch (e) {
                setEstadoPreview('Error de validación');
                $('btnMatriculasGuardar').disabled = true;
                const box = $('matriculasResultado');
                box.className = 'matriculas-result-box';
                box.innerHTML = `
                    <div><span class="matriculas-status matriculas-status--error">Error</span></div>
                    <div>${escapeHtml(e.message || 'No se pudo validar la operación.')}</div>
                `;
            }
        });

        $('btnMatriculasGuardar')?.addEventListener('click', async () => {
            try {
                await guardarMatricula();
            } catch (e) {
                const box = $('matriculasResultado');
                box.className = 'matriculas-result-box';
                box.innerHTML = `
                    <div><span class="matriculas-status matriculas-status--error">Error</span></div>
                    <div>${escapeHtml(e.message || 'No se pudo generar la matrícula.')}</div>
                `;
            }
        });
    }

    async function init() {
        if (initialized) return;
        initialized = true;
        bindEvents();
        resetResultado();
        await cargarCampanias();
    }

    function refresh() {
        // sin lógica de refresco en este tab
    }

    return { init, refresh };
})();
