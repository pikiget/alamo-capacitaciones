/**
 * admin-empresas.js
 * Módulo Empresas — Panel Admin CAPA
 * Expone: window.AdminEmpresas = { init, refresh, abrirModalDesdeBoletaDato }
 */
(function () {
    'use strict';

    const $ = (id) => document.getElementById(id);

    const API = {
        resumen: '/api/admin/empresas/resumen',
        listado: '/api/admin/empresas/listado',
        detalle: (id) => `/api/admin/empresas/${id}/detalle`,
        trabajadores: (id) => `/api/admin/empresas/${id}/trabajadores`,
        editar: (id) => `/api/admin/empresas/${id}/editar`,
        boletaCheck: (idDoc) => `/api/admin/empresas/boleta/${idDoc}/check`,
        boletaCrear: (idDoc) => `/api/admin/empresas/boleta/${idDoc}/crear`,
        boletaActualizar: (idDoc) => `/api/admin/empresas/boleta/${idDoc}/actualizar`,
        contactos: (id) => `/api/admin/empresas/${id}/contactos`,
        contactoEditar: (idC) => `/api/admin/empresas/contactos/${idC}`,
        contactoEliminar: (idC) => `/api/admin/empresas/contactos/${idC}`,
        actividades: (id) => `/api/admin/empresas/${id}/actividades`,
        actividadEditar: (idA) => `/api/admin/empresas/actividades/${idA}`,
        actividadEliminar: (idA) => `/api/admin/empresas/actividades/${idA}`,
        eliminarEmpresa: (id) => `/api/admin/empresas/${id}`,
        consultarRuc: (id) => `/api/admin/empresas/${id}/consultar-ruc`,
    };

    const PAGE_SIZE = 20;

    const state = {
        mounted: false,
        page: 0,
        total: 0,
        totalPages: 0,
        currentEmpresaId: null,
    };

    // =========================================================================
    // INIT / REFRESH (expuesto a admin.js)
    // =========================================================================

    function init() {
        if (state.mounted) return;
        state.mounted = true;
        wireUi();
        buscar();
    }

    function refresh() {
        buscar();
    }

    window.AdminEmpresas = { init, refresh, abrirModalDesdeBoletaDato };


	
	
	// =========================================================================
	// LIMPIAR TRABAJADRES
	// =========================================================================

	function resetDetalleModal() {
	    // Volver siempre al tab Resumen
	    const tabResumen = document.getElementById('empTabResumen');
	    if (tabResumen) {
	        const tab = bootstrap.Tab.getOrCreateInstance(tabResumen);
	        tab.show();
	    }

	    // Limpiar tabla de trabajadores
	    limpiarTrabajadores();

	    // Limpiar alertas o campos auxiliares si luego agregas más cosas
	}

	function limpiarTrabajadores() {
	    const tbody = $('empTrabajadoresTbody');
	    if (tbody) {
	        tbody.innerHTML = `<tr><td colspan="8" class="text-center text-muted py-3">Seleccione la pestaña para cargar trabajadores.</td></tr>`;
	    }
	}
	
	
	
	// =========================================================================
    // WIRE UI
    // =========================================================================

    function wireUi() {
        $('empBtnRefrescar')?.addEventListener('click', refresh);

        $('empBtnBuscar')?.addEventListener('click', () => {
            state.page = 0;
            buscar();
        });

        $('empBtnLimpiar')?.addEventListener('click', () => {
            limpiarFiltros();
            buscar();
        });

        // Enter en campos de filtro
        ['empFQ', 'empFRuc'].forEach(id => {
            $(id)?.addEventListener('keydown', e => {
                if (e.key === 'Enter') { state.page = 0; buscar(); }
            });
        });

        // Delegación de clicks en la tabla
        $('empTbody')?.addEventListener('click', (e) => {
            const btn = e.target.closest('[data-emp-ver]');
            if (btn) abrirDetalle(parseInt(btn.dataset.empVer));
        });

        // Modal editar
        $('empBtnEditarAbrir')?.addEventListener('click', abrirModalEditar);
        $('empBtnEditarGuardar')?.addEventListener('click', guardarEdicion);

        // Seguimiento
        $('empBtnSeguimientoGuardar')?.addEventListener('click', guardarSeguimiento);

        // Boleta
        $('empBoletaBtnCrear')?.addEventListener('click', accionBoletaCrear);
        $('empBoletaBtnActualizar')?.addEventListener('click', accionBoletaActualizar);

		
		const empModalDetalle = document.getElementById('empModalDetalle');
		empModalDetalle?.addEventListener('hidden.bs.modal', () => {
		    state.currentEmpresaId = null;
		    resetDetalleModal();
		});
		
		
        // Modal detalle — cargar trabajadores al activar esa pestaña (Bootstrap 5 tab event)
        document.getElementById('empTabTrabajadores')?.addEventListener('shown.bs.tab', () => {
            if (state.currentEmpresaId) cargarTrabajadores(state.currentEmpresaId);
        });

        // Acordeón Contactos — carga lazy
        document.getElementById('empContactosBody')?.addEventListener('show.bs.collapse', () => {
            if (state.currentEmpresaId) cargarContactos(state.currentEmpresaId);
        });

        // Acordeón Actividades — carga lazy
        document.getElementById('empActividadesBody')?.addEventListener('show.bs.collapse', () => {
            if (state.currentEmpresaId) cargarActividades(state.currentEmpresaId);
        });

        // Botón agregar contacto
        $('empNuevoContactoBtnAgregar')?.addEventListener('click', () => {
            if (state.currentEmpresaId) agregarContacto(state.currentEmpresaId);
        });

        // Botón agregar actividad
        $('empNuevaActividadBtnAgregar')?.addEventListener('click', () => {
            if (state.currentEmpresaId) agregarActividad(state.currentEmpresaId);
        });

        // Botón eliminar empresa
        $('empBtnEliminarEmpresa')?.addEventListener('click', eliminarEmpresaActual);

        // Botón consultar RUC en modal editar
        $('empEditBtnConsultarRuc')?.addEventListener('click', consultarRucEnEdicion);
    }

    // =========================================================================
    // BUSCAR (resumen + listado)
    // =========================================================================

    function buscar() {
        const params = new URLSearchParams();
        params.set('page', state.page);
        params.set('size', PAGE_SIZE);

        const q = $('empFQ')?.value?.trim();
        const ruc = $('empFRuc')?.value?.trim();
        const departamento = $('empFDepartamento')?.value?.trim();
        const provincia = $('empFProvincia')?.value?.trim();
        const distrito = $('empFDistrito')?.value?.trim();
        const estado = $('empFEstado')?.value;
        const condicion = $('empFCondicion')?.value;
        const conTelefono = $('empFConTelefono')?.checked;
        const conCorreo = $('empFConCorreo')?.checked;
        const conRepresentante = $('empFConRepresentante')?.checked;

        if (q) params.set('q', q);
        if (ruc) params.set('ruc', ruc);
        if (departamento) params.set('departamento', departamento);
        if (provincia) params.set('provincia', provincia);
        if (distrito) params.set('distrito', distrito);
        if (estado) params.set('estado', estado);
        if (condicion) params.set('condicion', condicion);
        if (conTelefono) params.set('conTelefono', 'true');
        if (conCorreo) params.set('conCorreo', 'true');
        if (conRepresentante) params.set('conRepresentante', 'true');

        Promise.all([fetchResumen(), fetchListado(params)])
            .catch(err => console.error('Error al buscar empresas:', err));
    }

    // =========================================================================
    // FETCH RESUMEN
    // =========================================================================

    async function fetchResumen() {
        try {
            const data = await fetchJson(API.resumen);
            const set = (id, val) => { const el = $(id); if (el) el.textContent = val ?? '0'; };
            set('empCardTotal', data.total);
            set('empCardTelefono', data.conTelefono);
            set('empCardCorreo', data.conCorreo);
            set('empCardRepresentante', data.conRepresentante);
            set('empCardGrandesEmpleadores', data.conMasDiezTrabajadores);
        } catch (err) {
            console.error('Error al cargar resumen de empresas:', err);
        }
    }

    // =========================================================================
    // FETCH LISTADO
    // =========================================================================

    async function fetchListado(params) {
        try {
            const data = await fetchJson(`${API.listado}?${params.toString()}`);
            state.total = data.totalElements ?? 0;
            state.totalPages = data.totalPages ?? 0;
            renderTabla(data.content ?? []);
            renderPaginacion(state.total, state.totalPages, state.page);
        } catch (err) {
            console.error('Error al cargar listado de empresas:', err);
            const tbody = $('empTbody');
            if (tbody) tbody.innerHTML = `<tr><td colspan="8" class="text-center text-danger">Error al cargar datos</td></tr>`;
        }
    }

    // =========================================================================
    // RENDER TABLA
    // =========================================================================

    function renderTabla(rows) {
        const tbody = $('empTbody');
        if (!tbody) return;

        if (!rows || rows.length === 0) {
            tbody.innerHTML = `<tr><td colspan="8" class="text-center text-muted py-4">No se encontraron empresas.</td></tr>`;
            return;
        }

        tbody.innerHTML = rows.map(row => {
            const nombreComercial = row.empresaNombreComercial
                ? `<small class="text-muted d-block">${esc(row.empresaNombreComercial)}</small>`
                : '';
            const telefono = row.empresaTelefono
                ? `<span class="d-block"><i class="bi bi-telephone"></i> ${esc(row.empresaTelefono)}</span>`
                : '';
            const correo = row.empresaCorreo
                ? `<span class="d-block"><i class="bi bi-envelope"></i> ${esc(row.empresaCorreo)}</span>`
                : '';
            const contacto = telefono || correo
                ? `${telefono}${correo}`
                : '<span class="text-muted">—</span>';

            const ubigeo = [row.empresaDepartamento, row.empresaProvincia, row.empresaDistrito]
                .filter(Boolean)
                .map(esc)
                .join(' / ') || '—';

            const trabajadores = row.trabajadoresCount != null
                ? row.trabajadoresCount
                : '—';

            return `<tr>
                <td><code>${esc(row.ruc ?? '')}</code></td>
                <td>
                    <strong>${esc(row.empresaNombre ?? '')}</strong>
                    ${nombreComercial}
                </td>
                <td>${contacto}</td>
                <td>${badgeEstado(row.empresaEstado)}</td>
                <td>${badgeCondicion(row.empresaCondicion)}</td>
                <td>${esc(ubigeo)}</td>
                <td class="text-center">${trabajadores}</td>
                <td>
                    <button class="btn btn-sm btn-outline-primary" data-emp-ver="${row.idEmpresa}">
                        <i class="bi bi-eye"></i> Ver
                    </button>
                </td>
            </tr>`;
        }).join('');
    }

    // =========================================================================
    // RENDER PAGINACION
    // =========================================================================

    function renderPaginacion(totalElements, totalPages, page) {
        const info = $('empPagInfo');
        const nav = $('empPagNav');

        if (info) {
            const inicio = totalElements === 0 ? 0 : page * PAGE_SIZE + 1;
            const fin = Math.min((page + 1) * PAGE_SIZE, totalElements);
            info.textContent = `Mostrando ${inicio}–${fin} de ${totalElements} empresas`;
        }

        if (!nav) return;

        const liPrev = $('empPagPrev');
        const liNext = $('empPagNext');
        const btnPrev = liPrev?.querySelector('button');
        const btnNext = liNext?.querySelector('button');

        if (liPrev) liPrev.classList.toggle('disabled', page <= 0);
        if (liNext) liNext.classList.toggle('disabled', page >= totalPages - 1);

        if (btnPrev) {
            btnPrev.disabled = page <= 0;
            btnPrev.onclick = () => { if (state.page > 0) { state.page--; buscar(); } };
        }
        if (btnNext) {
            btnNext.disabled = page >= totalPages - 1;
            btnNext.onclick = () => { if (state.page < state.totalPages - 1) { state.page++; buscar(); } };
        }
    }

    // =========================================================================
    // ABRIR DETALLE
    // =========================================================================

	async function abrirDetalle(idEmpresa) {
	    state.currentEmpresaId = idEmpresa;

	    // Reset visual antes de cargar nuevo contenido
	    resetDetalleModal();

	    try {
	        const data = await fetchJson(API.detalle(idEmpresa));
	        llenarDetalle(data);

	        const modalEl = document.getElementById('empModalDetalle');
	        const modal = bootstrap.Modal.getOrCreateInstance(modalEl);
	        modal.show();

	        // Cargar badges de contactos y actividades sin esperar expansión del acordeón
	        cargarContactos(idEmpresa);
	        cargarActividades(idEmpresa);
	    } catch (err) {
	        console.error('Error al abrir detalle de empresa:', err);
	        alert('No se pudo cargar el detalle de la empresa.');
	    }
	}

    function llenarDetalle(data) {
        const set = (id, val) => { const el = $(id); if (el) el.textContent = val ?? '—'; };

        // Cabecera del modal
        set('empModalNombre', data.empresaNombre);
        const rucBadge = $('empModalRucBadge');
        if (rucBadge) rucBadge.textContent = data.ruc ?? '—';

        // Campos del panel Resumen
        set('empDetRuc', data.ruc);
        set('empDetNombre', data.empresaNombre);
        set('empDetNombreComercial', data.empresaNombreComercial);
        set('empDetDireccion', data.empresaDireccion);
        set('empDetEstado', data.empresaEstado);
        set('empDetCondicion', data.empresaCondicion);
        set('empDetRepresentante', data.empresaRepresentanteLegal);
        set('empDetDepartamento', data.empresaDepartamento);
        set('empDetProvincia', data.empresaProvincia);
        set('empDetDistrito', data.empresaDistrito);
        set('empDetUbigeo', data.empresaUbigeo);
        set('empDetTelefono', data.empresaTelefono);
        set('empDetCorreo', data.empresaCorreo);
        set('empDetObservacion', data.observacion);
        set('empDetPaginaWeb', data.empresaPaginaWeb);
        set('empDetFechaCreate', data.dateCreate ? new Date(data.dateCreate).toLocaleString('es-PE') : '—');
        set('empDetFechaUpdate', data.dateUpdate ? new Date(data.dateUpdate).toLocaleString('es-PE') : '—');

        // Completitud
        const completitud = data.completitudPct ?? 0;
        const bar = $('empDetCompletitudBar');
        const pct = $('empDetCompletitudPct');
        if (bar) { bar.style.width = `${completitud}%`; bar.setAttribute('aria-valuenow', completitud); }
        if (pct) pct.textContent = `${completitud}%`;

        // Colapsar acordeones al cambiar empresa (para forzar recarga lazy)
        const colContactos = document.getElementById('empContactosBody');
        if (colContactos) {
            bootstrap.Collapse.getOrCreateInstance(colContactos, { toggle: false }).hide();
            $('empContactosBadge').textContent = '0';
        }
        const colActividades = document.getElementById('empActividadesBody');
        if (colActividades) {
            bootstrap.Collapse.getOrCreateInstance(colActividades, { toggle: false }).hide();
            $('empActividadesBadge').textContent = '0';
        }

        // Precargar textarea de seguimiento con la observación actual
        const obsEl = $('empSeguimientoObs');
        if (obsEl) obsEl.value = data.observacion ?? '';
    }

    // =========================================================================
    // CARGAR TRABAJADORES
    // =========================================================================

	async function cargarTrabajadores(idEmpresa) {
	    const tbody = $('empTrabajadoresTbody');
	    if (!tbody) return;

	    tbody.innerHTML = `<tr><td colspan="8" class="text-center py-3">
	        <div class="spinner-border spinner-border-sm text-secondary" role="status"></div>
	        <span class="ms-2">Cargando...</span>
	    </td></tr>`;

	    try {
	        const data = await fetchJson(API.trabajadores(idEmpresa));

	        // Evita pintar datos si el usuario ya abrió otra empresa
	        if (state.currentEmpresaId !== idEmpresa) return;

	        const rows = Array.isArray(data) ? data : (data.content ?? []);

	        if (!rows.length) {
	            tbody.innerHTML = `<tr><td colspan="8" class="text-center text-muted py-3">Sin trabajadores registrados.</td></tr>`;
	            return;
	        }

	        tbody.innerHTML = rows.map(t => `<tr>
	            <td>${esc(t.dni ?? '')}</td>
	            <td>${esc(t.nombres ?? '')}</td>
	            <td>${esc(t.apellidos ?? '')}</td>
	            <td>${esc(t.telefono ?? '—')}</td>
	            <td class="text-center">${t.totalMatriculas ?? 0}</td>
	            <td class="text-center text-success fw-semibold">${t.totalAprobados ?? 0}</td>
	            <td class="text-center text-danger">${t.totalDesaprobados ?? 0}</td>
	            <td class="text-center text-muted">${t.totalSinResultado ?? 0}</td>
	        </tr>`).join('');
	    } catch (err) {
	        if (state.currentEmpresaId !== idEmpresa) return;
	        console.error('Error al cargar trabajadores:', err);
	        tbody.innerHTML = `<tr><td colspan="8" class="text-center text-danger">Error al cargar trabajadores.</td></tr>`;
	    }
	}

    // =========================================================================
    // ABRIR MODAL EDITAR
    // =========================================================================

    async function abrirModalEditar() {
        if (!state.currentEmpresaId) return;
        try {
            const data = await fetchJson(API.detalle(state.currentEmpresaId));
            llenarFormEditar(data);

            const modal = bootstrap.Modal.getOrCreateInstance(document.getElementById('empModalEditar'));
            modal.show();
        } catch (err) {
            console.error('Error al abrir modal de edición:', err);
            alert('No se pudo cargar la empresa para editar.');
        }
    }

    function llenarFormEditar(data) {
        const setVal = (id, val) => { const el = $(id); if (el) el.value = val ?? ''; };

        setVal('empEditIdEmpresa', data.idEmpresa);

        // Mostrar RUC en el badge del header del modal editar
        const rucBadge = $('empEditRucBadge');
        if (rucBadge) rucBadge.textContent = data.ruc ?? '—';

        setVal('empEditNombre', data.empresaNombre);
        setVal('empEditNombreComercial', data.empresaNombreComercial);
        setVal('empEditDireccion', data.empresaDireccion);
        setVal('empEditEstado', data.empresaEstado);
        setVal('empEditCondicion', data.empresaCondicion);
        setVal('empEditDepartamento', data.empresaDepartamento);
        setVal('empEditProvincia', data.empresaProvincia);
        setVal('empEditDistrito', data.empresaDistrito);
        setVal('empEditUbigeo', data.empresaUbigeo);
        setVal('empEditTelefono', data.empresaTelefono);
        setVal('empEditCorreo', data.empresaCorreo);
        setVal('empEditRepresentante', data.empresaRepresentanteLegal);
        setVal('empEditPaginaWeb', data.empresaPaginaWeb);
        setVal('empEditObservacion', data.observacion);
    }

    // =========================================================================
    // GUARDAR EDICION
    // =========================================================================

    async function guardarEdicion() {
        const id = $('empEditIdEmpresa')?.value;
        if (!id) return;

        const getVal = (elId) => $(elId)?.value?.trim() ?? null;

        const body = {
            empresaNombre: getVal('empEditNombre'),
            empresaNombreComercial: getVal('empEditNombreComercial'),
            empresaDireccion: getVal('empEditDireccion'),
            empresaEstado: getVal('empEditEstado'),
            empresaCondicion: getVal('empEditCondicion'),
            empresaDepartamento: getVal('empEditDepartamento'),
            empresaProvincia: getVal('empEditProvincia'),
            empresaDistrito: getVal('empEditDistrito'),
            empresaUbigeo: getVal('empEditUbigeo'),
            empresaTelefono: getVal('empEditTelefono'),
            empresaCorreo: getVal('empEditCorreo'),
            empresaRepresentanteLegal: getVal('empEditRepresentante'),
            empresaPaginaWeb: getVal('empEditPaginaWeb'),
            observacion: getVal('empEditObservacion'),
        };

        const alertEl = $('empEditAlerta');

        try {
            await fetchJson(API.editar(id), {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(body),
            });

            // Cerrar modal editar
            const modalEditar = bootstrap.Modal.getInstance(document.getElementById('empModalEditar'));
            if (modalEditar) modalEditar.hide();

            // Refrescar detalle en modal detalle
            if (state.currentEmpresaId) {
                const detalle = await fetchJson(API.detalle(state.currentEmpresaId));
                llenarDetalle(detalle);
            }

            // Refrescar tabla
            buscar();
        } catch (err) {
            console.error('Error al guardar edición:', err);
            if (alertEl) {
                alertEl.textContent = 'Error al guardar los cambios. Intente nuevamente.';
                alertEl.classList.remove('d-none');
            }
        }
    }

    // =========================================================================
    // GUARDAR SEGUIMIENTO (solo observacion)
    // =========================================================================

    async function guardarSeguimiento() {
        if (!state.currentEmpresaId) return;

        const observacion = $('empSeguimientoObs')?.value?.trim() ?? '';
        const btn = $('empBtnSeguimientoGuardar');

        try {
            // Obtener datos actuales para preservar todos los campos
            const detalle = await fetchJson(API.detalle(state.currentEmpresaId));

            const body = {
                empresaNombre: detalle.empresaNombre ?? null,
                empresaNombreComercial: detalle.empresaNombreComercial ?? null,
                empresaDireccion: detalle.empresaDireccion ?? null,
                empresaEstado: detalle.empresaEstado ?? null,
                empresaCondicion: detalle.empresaCondicion ?? null,
                empresaDepartamento: detalle.empresaDepartamento ?? null,
                empresaProvincia: detalle.empresaProvincia ?? null,
                empresaDistrito: detalle.empresaDistrito ?? null,
                empresaUbigeo: detalle.empresaUbigeo ?? null,
                empresaTelefono: detalle.empresaTelefono ?? null,
                empresaCorreo: detalle.empresaCorreo ?? null,
                empresaRepresentanteLegal: detalle.empresaRepresentanteLegal ?? null,
                empresaPaginaWeb: detalle.empresaPaginaWeb ?? null,
                observacion: observacion,
            };

            await fetchJson(API.editar(state.currentEmpresaId), {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(body),
            });

            // Feedback visual en el botón
            if (btn) {
                const original = btn.innerHTML;
                btn.innerHTML = '<i class="bi bi-check-circle"></i> Guardado';
                btn.disabled = true;
                setTimeout(() => {
                    btn.innerHTML = original;
                    btn.disabled = false;
                }, 2000);
            }

            // Refrescar detalle
            const detalleActualizado = await fetchJson(API.detalle(state.currentEmpresaId));
            llenarDetalle(detalleActualizado);
        } catch (err) {
            console.error('Error al guardar seguimiento:', err);
            const alertEl = $('empSeguimientoAlerta');
            if (alertEl) {
                alertEl.textContent = 'Error al guardar la observación.';
                alertEl.classList.remove('d-none');
                setTimeout(() => alertEl.classList.add('d-none'), 4000);
            } else {
                alert('Error al guardar la observación.');
            }
        }
    }

    // =========================================================================
    // CONTACTOS
    // =========================================================================

    async function cargarContactos(idEmpresa) {
        const tbody = $('empContactosTbody');
        const badge = $('empContactosBadge');
        if (!tbody) return;

        tbody.innerHTML = `<tr><td colspan="5" class="text-center py-2 small">
            <div class="spinner-border spinner-border-sm text-secondary me-1"></div> Cargando...
        </td></tr>`;

        try {
            const data = await fetchJson(API.contactos(idEmpresa));
            if (badge) badge.textContent = data.length;

            if (!data.length) {
                tbody.innerHTML = `<tr><td colspan="5" class="text-center text-muted small py-2">Sin contactos registrados.</td></tr>`;
                return;
            }

            tbody.innerHTML = data.map(c => `<tr data-contacto-id="${c.idContacto}">
                <td><span class="badge bg-primary">${esc(c.tipoContacto ?? '')}</span></td>
                <td class="small">${esc(c.subtipoContacto ?? '—')}</td>
                <td class="fw-semibold">${esc(c.valor ?? '')}</td>
                <td class="small text-muted">${esc(c.observacion ?? '—')}</td>
                <td>
                    <button type="button" class="btn btn-xs btn-outline-danger emp-btn-del-contacto"
                            data-id="${c.idContacto}" title="Eliminar">
                        <i class="bi bi-trash"></i>
                    </button>
                </td>
            </tr>`).join('');

            // Wire delete buttons
            tbody.querySelectorAll('.emp-btn-del-contacto').forEach(btn => {
                btn.addEventListener('click', () => {
                    if (confirm('¿Eliminar este contacto? Esta acción es irreversible.')) {
                        eliminarContacto(parseInt(btn.dataset.id), idEmpresa);
                    }
                });
            });
        } catch (err) {
            console.error('Error al cargar contactos:', err);
            tbody.innerHTML = `<tr><td colspan="5" class="text-center text-danger small">Error al cargar contactos.</td></tr>`;
        }
    }

    async function agregarContacto(idEmpresa) {
        const tipo = $('empNuevoContactoTipo')?.value?.trim();
        const subtipo = $('empNuevoContactoSubtipo')?.value?.trim();
        const valor = $('empNuevoContactoValor')?.value?.trim();
        const observacion = $('empNuevoContactoObservacion')?.value?.trim();
        const alerta = $('empContactoAlerta');

        if (!tipo) { mostrarAlerta(alerta, 'Selecciona el tipo de contacto.'); return; }
        if (!valor) { mostrarAlerta(alerta, 'El valor es obligatorio.'); return; }
        if (alerta) alerta.classList.add('d-none');

        try {
            await fetchJson(API.contactos(idEmpresa), {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ tipoContacto: tipo, subtipoContacto: subtipo || null, valor, observacion: observacion || null }),
            });
            // Limpiar form
            if ($('empNuevoContactoTipo')) $('empNuevoContactoTipo').value = '';
            if ($('empNuevoContactoSubtipo')) $('empNuevoContactoSubtipo').value = '';
            if ($('empNuevoContactoValor')) $('empNuevoContactoValor').value = '';
            if ($('empNuevoContactoObservacion')) $('empNuevoContactoObservacion').value = '';
            // Recargar
            cargarContactos(idEmpresa);
        } catch (err) {
            console.error('Error al agregar contacto:', err);
            const msg = err?.message?.includes('409') || err?.message?.toLowerCase().includes('ya existe')
                ? 'Ya existe un contacto con ese tipo y valor.'
                : 'Error al agregar contacto.';
            mostrarAlerta(alerta, msg);
        }
    }

    async function eliminarContacto(idContacto, idEmpresa) {
        try {
            await fetchJson(API.contactoEliminar(idContacto), { method: 'DELETE' });
            cargarContactos(idEmpresa);
        } catch (err) {
            console.error('Error al eliminar contacto:', err);
            alert('Error al eliminar el contacto.');
        }
    }

    // =========================================================================
    // ACTIVIDADES ECONÓMICAS
    // =========================================================================

    async function cargarActividades(idEmpresa) {
        const lista = $('empActividadesLista');
        const badge = $('empActividadesBadge');
        if (!lista) return;

        lista.innerHTML = `<div class="text-center py-2 small">
            <div class="spinner-border spinner-border-sm text-secondary me-1"></div> Cargando...
        </div>`;

        try {
            const data = await fetchJson(API.actividades(idEmpresa));
            if (badge) badge.textContent = data.length;

            if (!data.length) {
                lista.innerHTML = `<div class="text-muted small fst-italic">Sin actividades económicas registradas.</div>`;
                return;
            }

            lista.innerHTML = `<ul class="list-group list-group-flush mb-0">
                ${data.map(a => `<li class="list-group-item d-flex align-items-start justify-content-between py-2 px-0" data-actividad-id="${a.idActividad}">
                    <div>
                        <div class="fw-semibold small">${esc(a.actividad ?? '')}</div>
                        ${a.observacion ? `<div class="text-muted small">${esc(a.observacion)}</div>` : ''}
                    </div>
                    <button type="button" class="btn btn-xs btn-outline-danger ms-2 emp-btn-del-actividad flex-shrink-0"
                            data-id="${a.idActividad}" title="Eliminar">
                        <i class="bi bi-trash"></i>
                    </button>
                </li>`).join('')}
            </ul>`;

            // Wire delete buttons
            lista.querySelectorAll('.emp-btn-del-actividad').forEach(btn => {
                btn.addEventListener('click', () => {
                    if (confirm('¿Eliminar esta actividad? Esta acción es irreversible.')) {
                        eliminarActividad(parseInt(btn.dataset.id), idEmpresa);
                    }
                });
            });
        } catch (err) {
            console.error('Error al cargar actividades:', err);
            lista.innerHTML = `<div class="text-danger small">Error al cargar actividades.</div>`;
        }
    }

    async function agregarActividad(idEmpresa) {
        const texto = $('empNuevaActividadTexto')?.value?.trim();
        const observacion = $('empNuevaActividadObservacion')?.value?.trim();
        const alerta = $('empActividadAlerta');

        if (!texto) { mostrarAlerta(alerta, 'La descripción de la actividad es obligatoria.'); return; }
        if (alerta) alerta.classList.add('d-none');

        try {
            await fetchJson(API.actividades(idEmpresa), {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ actividad: texto, observacion: observacion || null }),
            });
            if ($('empNuevaActividadTexto')) $('empNuevaActividadTexto').value = '';
            if ($('empNuevaActividadObservacion')) $('empNuevaActividadObservacion').value = '';
            cargarActividades(idEmpresa);
        } catch (err) {
            console.error('Error al agregar actividad:', err);
            const msg = err?.message?.includes('409') || err?.message?.toLowerCase().includes('ya existe')
                ? 'Ya existe esa actividad para esta empresa.'
                : 'Error al agregar actividad.';
            mostrarAlerta(alerta, msg);
        }
    }

    async function eliminarActividad(idActividad, idEmpresa) {
        try {
            await fetchJson(API.actividadEliminar(idActividad), { method: 'DELETE' });
            cargarActividades(idEmpresa);
        } catch (err) {
            console.error('Error al eliminar actividad:', err);
            alert('Error al eliminar la actividad.');
        }
    }

    // =========================================================================
    // CONSULTAR RUC EN EDICIÓN
    // =========================================================================

    async function consultarRucEnEdicion() {
        if (!state.currentEmpresaId) return;

        const btn = $('empEditBtnConsultarRuc');
        const originalHtml = btn ? btn.innerHTML : '';
        if (btn) { btn.disabled = true; btn.innerHTML = '<span class="spinner-border spinner-border-sm me-1"></span>'; }

        const okEl = $('empEditRucOk');
        const errEl = $('empEditAlerta');
        if (okEl) okEl.classList.add('d-none');
        if (errEl) errEl.classList.add('d-none');

        try {
            const data = await fetchJson(API.consultarRuc(state.currentEmpresaId));

            const fillIfEmpty = (id, val) => {
                const el = $(id);
                if (el && !el.value?.trim() && val) el.value = val;
            };

            fillIfEmpty('empEditNombre', data.razonSocial);
            fillIfEmpty('empEditNombreComercial', data.nombreComercial);
            fillIfEmpty('empEditDireccion', data.direccion);
            fillIfEmpty('empEditEstado', data.estado);
            fillIfEmpty('empEditCondicion', data.condicion);
            fillIfEmpty('empEditDepartamento', data.departamento);
            fillIfEmpty('empEditProvincia', data.provincia);
            fillIfEmpty('empEditDistrito', data.distrito);
            fillIfEmpty('empEditUbigeo', data.ubigeo);

            if (okEl) {
                okEl.textContent = 'Consulta RUC realizada. Se completaron los campos vacíos.';
                okEl.classList.remove('d-none');
                setTimeout(() => okEl.classList.add('d-none'), 3000);
            }
        } catch (err) {
            console.error('Error al consultar RUC:', err);
            if (errEl) {
                errEl.textContent = 'Error al consultar RUC: ' + (err?.message || 'error');
                errEl.classList.remove('d-none');
            }
        } finally {
            if (btn) { btn.disabled = false; btn.innerHTML = originalHtml; }
        }
    }

    // =========================================================================
    // ELIMINAR EMPRESA
    // =========================================================================

    async function eliminarEmpresaActual() {
        if (!state.currentEmpresaId) return;

        const nombreEl = $('empDetNombre');
        const nombre = nombreEl?.textContent?.trim() || 'esta empresa';

        if (!confirm(`¿Eliminar permanentemente "${nombre}"?\n\nEsta acción es IRREVERSIBLE. Se eliminará la empresa del directorio.\nLas boletas asociadas perderán el vínculo con esta empresa.`)) return;

        try {
            await fetchJson(API.eliminarEmpresa(state.currentEmpresaId), { method: 'DELETE' });

            // Cerrar modal detalle
            const modal = bootstrap.Modal.getInstance(document.getElementById('empModalDetalle'));
            if (modal) modal.hide();

            // Refrescar listado
            buscar();

            state.currentEmpresaId = null;
        } catch (err) {
            console.error('Error al eliminar empresa:', err);
            alert('Error al eliminar la empresa: ' + (err?.message || 'error'));
        }
    }

    // =========================================================================
    // HELPER
    // =========================================================================

    function mostrarAlerta(el, msg) {
        if (!el) return;
        el.textContent = msg;
        el.classList.remove('d-none');
        setTimeout(() => el.classList.add('d-none'), 4000);
    }

    // =========================================================================
    // LIMPIAR FILTROS
    // =========================================================================

    function limpiarFiltros() {
        ['empFQ', 'empFRuc', 'empFDepartamento', 'empFProvincia', 'empFDistrito',
            'empFEstado', 'empFCondicion'].forEach(id => {
            const el = $(id);
            if (el) el.value = '';
        });
        ['empFConTelefono', 'empFConCorreo', 'empFConRepresentante'].forEach(id => {
            const el = $(id);
            if (el) el.checked = false;
        });
    }

    // =========================================================================
    // BOLETA: ABRIR DESDE BOLETA DATO
    // =========================================================================

    async function abrirModalDesdeBoletaDato(idDocumento) {
        const hiddenId = $('empBoletaIdDocumento');
        if (hiddenId) hiddenId.value = idDocumento;

        // Ocultar secciones opcionales
        const alerta = $('empBoletaAlerta');
        const existente = $('empBoletaEmpresaExistenteSection');
        const btnCrear = $('empBoletaBtnCrear');
        const btnActualizar = $('empBoletaBtnActualizar');
        if (alerta) alerta.classList.add('d-none');
        if (existente) existente.classList.add('d-none');
        if (btnCrear) btnCrear.classList.add('d-none');
        if (btnActualizar) btnActualizar.classList.add('d-none');

        try {
            const data = await fetchJson(API.boletaCheck(idDocumento));

            // Mostrar RUC detectado
            const rucEl = $('empBoletaRuc');
            if (rucEl) rucEl.textContent = data.ruc ?? '—';

            // Renderizar tabla de datos detectados
            renderBoletaDatosTabla(data.datosBoletaDato ?? {});

            // Mostrar/ocultar según tieneEmpresaExistente
            if (data.tieneEmpresaExistente) {
                if (existente) {
                    existente.classList.remove('d-none');
                    const nombreEl = existente.querySelector('[data-boleta-empresa-nombre]');
                    if (nombreEl) nombreEl.textContent = data.empresaExistenteNombre ?? '';
                }
                if (btnActualizar) btnActualizar.classList.remove('d-none');
            } else {
                if (data.puedeCrear) {
                    if (btnCrear) btnCrear.classList.remove('d-none');
                } else {
                    if (alerta) {
                        alerta.textContent = data.razonNoPuedeCrear ?? 'RUC inválido o datos insuficientes (mínimo 2 campos).';
                        alerta.classList.remove('d-none');
                    }
                }
            }

            const modal = bootstrap.Modal.getOrCreateInstance(document.getElementById('empModalBoleta'));
            modal.show();
        } catch (err) {
            console.error('Error al verificar boleta:', err);
            alert('No se pudo verificar los datos de la boleta.');
        }
    }

    function renderBoletaDatosTabla(datos) {
        const tabla = $('empBoletaDatosTabla');
        if (!tabla) return;

        const entries = Object.entries(datos);
        if (!entries.length) {
            tabla.innerHTML = '<tr><td colspan="2" class="text-muted text-center">Sin datos detectados.</td></tr>';
            return;
        }

        tabla.innerHTML = entries.map(([campo, valor]) => `<tr>
            <td class="fw-semibold text-capitalize">${esc(campo.replace(/_/g, ' '))}</td>
            <td>${esc(valor ?? '—')}</td>
        </tr>`).join('');
    }

    // =========================================================================
    // BOLETA: CREAR
    // =========================================================================

    async function accionBoletaCrear() {
        const idDocumento = $('empBoletaIdDocumento')?.value;
        if (!idDocumento) return;

        const btn = $('empBoletaBtnCrear');
        if (btn) btn.disabled = true;

        try {
            await fetchJson(API.boletaCrear(idDocumento), { method: 'POST' });

            const msgEl = $('empBoletaMensaje');
            if (msgEl) {
                msgEl.textContent = 'Empresa creada exitosamente.';
                msgEl.className = 'alert alert-success mt-2';
                msgEl.classList.remove('d-none');
            }

            setTimeout(() => {
                const modal = bootstrap.Modal.getInstance(document.getElementById('empModalBoleta'));
                if (modal) modal.hide();
                buscar();
            }, 1500);
        } catch (err) {
            console.error('Error al crear empresa desde boleta:', err);
            const msgEl = $('empBoletaMensaje');
            if (msgEl) {
                msgEl.textContent = 'Error al crear la empresa. Intente nuevamente.';
                msgEl.className = 'alert alert-danger mt-2';
                msgEl.classList.remove('d-none');
            }
            if (btn) btn.disabled = false;
        }
    }

    // =========================================================================
    // BOLETA: ACTUALIZAR
    // =========================================================================

    async function accionBoletaActualizar() {
        const idDocumento = $('empBoletaIdDocumento')?.value;
        if (!idDocumento) return;

        const btn = $('empBoletaBtnActualizar');
        if (btn) btn.disabled = true;

        try {
            await fetchJson(API.boletaActualizar(idDocumento), { method: 'POST' });

            const msgEl = $('empBoletaMensaje');
            if (msgEl) {
                msgEl.textContent = 'Empresa actualizada exitosamente.';
                msgEl.className = 'alert alert-success mt-2';
                msgEl.classList.remove('d-none');
            }

            setTimeout(() => {
                const modal = bootstrap.Modal.getInstance(document.getElementById('empModalBoleta'));
                if (modal) modal.hide();
                buscar();
            }, 1500);
        } catch (err) {
            console.error('Error al actualizar empresa desde boleta:', err);
            const msgEl = $('empBoletaMensaje');
            if (msgEl) {
                msgEl.textContent = 'Error al actualizar la empresa. Intente nuevamente.';
                msgEl.className = 'alert alert-danger mt-2';
                msgEl.classList.remove('d-none');
            }
            if (btn) btn.disabled = false;
        }
    }

    // =========================================================================
    // BADGE HELPERS
    // =========================================================================

    function badgeEstado(val) {
        if (!val) return '<span class="badge bg-secondary">—</span>';
        return `<span class="badge bg-primary">${esc(val)}</span>`;
    }

    function badgeCondicion(val) {
        if (!val) return '<span class="badge bg-secondary">—</span>';
        return `<span class="badge bg-secondary">${esc(val)}</span>`;
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    async function fetchJson(url, opts = {}) {
        const res = await fetch(url, {
            headers: { 'Accept': 'application/json' },
            ...opts,
        });
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        if (res.status === 204 || res.headers.get('content-length') === '0') return null;
        const ct = res.headers.get('content-type') ?? '';
        if (!ct.includes('application/json')) return null;
        return res.json();
    }

    function esc(str) {
        if (str == null) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

})();
