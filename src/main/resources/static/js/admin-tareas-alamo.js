(() => {
    'use strict';

    const PRIORIDAD_BADGE = {
        ALTA:   'danger',
        MEDIA:  'warning',
        BAJA:   'secondary',
    };

    const ESTADO_BADGE = {
        PENDIENTE:   'warning',
        EN_PROCESO:  'info',
        COMPLETADA:  'success',
        CANCELADA:   'secondary',
    };

    let initialized = false;

    function fmt(iso) {
        if (!iso) return '—';
        const d = new Date(iso);
        return isNaN(d) ? iso : d.toLocaleDateString('es-PE');
    }

    function fmtDt(iso) {
        if (!iso) return '—';
        const d = new Date(iso);
        return isNaN(d) ? iso : d.toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' });
    }

    function badgePrioridad(p) {
        const cls = PRIORIDAD_BADGE[p] || 'secondary';
        return `<span class="badge bg-${cls}">${p || '—'}</span>`;
    }

    function badgeEstado(e) {
        const cls = ESTADO_BADGE[e] || 'secondary';
        return `<span class="badge bg-${cls}">${e || '—'}</span>`;
    }

    async function cargarTareas() {
        const tbody  = document.getElementById('ta_tbody');
        const loader = document.getElementById('ta_loader');
        const filtro = document.getElementById('ta_filtroEstado')?.value || '';

        if (!tbody) return;

        loader?.classList.remove('d-none');
        tbody.innerHTML = '';

        try {
            const url = '/api/admin/tareas-alamo' + (filtro ? `?estado=${encodeURIComponent(filtro)}` : '');
            const res = await fetch(url, { credentials: 'include' });

            if (!res.ok) throw new Error(`HTTP ${res.status}`);

            const lista = await res.json();

            if (!lista.length) {
                tbody.innerHTML = `<tr><td colspan="9" class="text-center text-muted py-4">
                    <i class="bi bi-inbox me-2"></i>No hay tareas${filtro ? ' con ese estado' : ''}.
                </td></tr>`;
                return;
            }

            tbody.innerHTML = lista.map(t => `
                <tr>
                    <td class="text-muted small">${t.idTareaAlamo}</td>
                    <td>
                        <div class="fw-semibold">${t.titulo}</div>
                        ${t.descripcion ? `<div class="text-muted small text-truncate" style="max-width:220px">${t.descripcion}</div>` : ''}
                    </td>
                    <td><span class="font-monospace">${t.dniResponsable}</span></td>
                    <td>${badgePrioridad(t.prioridad)}</td>
                    <td>${fmt(t.fechaLimite)}</td>
                    <td>${badgeEstado(t.estado)}</td>
                    <td>
                        <div class="d-flex align-items-center gap-1">
                            <div class="progress flex-grow-1" style="height:6px;min-width:50px">
                                <div class="progress-bar" style="width:${t.porcentaje}%"></div>
                            </div>
                            <small>${t.porcentaje}%</small>
                        </div>
                    </td>
                    <td class="small text-muted">${fmtDt(t.recibidaEn)}</td>
                    <td>
                        ${t.estado !== 'COMPLETADA' && t.estado !== 'CANCELADA'
                            ? `<button class="btn btn-sm btn-success ta-btn-completar" data-id="${t.idTareaAlamo}">
                                   <i class="bi bi-check-lg"></i> Completar
                               </button>`
                            : ''}
                    </td>
                </tr>
            `).join('');

            // Bind completar buttons
            tbody.querySelectorAll('.ta-btn-completar').forEach(btn => {
                btn.addEventListener('click', () => completar(Number(btn.dataset.id), btn));
            });

        } catch (err) {
            console.error('Error cargando tareas Álamo:', err);
            tbody.innerHTML = `<tr><td colspan="9" class="text-center text-danger py-3">
                <i class="bi bi-exclamation-circle me-1"></i>Error al cargar tareas.
            </td></tr>`;
        } finally {
            loader?.classList.add('d-none');
        }
    }

    async function completar(id, btn) {
        if (!confirm('¿Marcar esta tarea como COMPLETADA?')) return;

        btn.disabled = true;
        btn.innerHTML = '<span class="spinner-border spinner-border-sm"></span>';

        try {
            const res = await fetch(`/api/admin/tareas-alamo/${id}/completar`, {
                method: 'POST',
                credentials: 'include',
            });
            const data = await res.json();

            if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);

            await cargarTareas();
        } catch (err) {
            alert('Error: ' + err.message);
            btn.disabled = false;
            btn.innerHTML = '<i class="bi bi-check-lg"></i> Completar';
        }
    }

    function init() {
        if (initialized) {
            cargarTareas();
            return;
        }
        initialized = true;

        document.getElementById('ta_btnRefrescar')
            ?.addEventListener('click', cargarTareas);

        document.getElementById('ta_filtroEstado')
            ?.addEventListener('change', cargarTareas);

        cargarTareas();
    }

    window.AdminTareasAlamo = { init };
})();
