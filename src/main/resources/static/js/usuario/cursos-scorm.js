(function () {
    'use strict';

    const $grid = document.getElementById('scormGrid');
    const $loading = document.getElementById('scormLoading');
    const $empty = document.getElementById('scormEmpty');
    const $alert = document.getElementById('scormAlert');

    async function fetchJson(url, options = {}) {
        const res = await fetch(url, {
            headers: {
                'Content-Type': 'application/json'
            },
            ...options
        });

        const data = await res.json().catch(() => ({}));

        if (!res.ok || data.ok === false) {
            throw new Error(data.message || 'Ocurrió un error inesperado.');
        }

        return data;
    }

    function showAlert(message, type = 'danger') {
        $alert.innerHTML = `
            <div class="alert alert-${type} alert-dismissible fade show" role="alert">
                ${escapeHtml(message)}
                <button type="button" class="btn-close" data-bs-dismiss="alert"></button>
            </div>
        `;
    }

    function escapeHtml(text) {
        const div = document.createElement('div');
        div.innerText = text ?? '';
        return div.innerHTML;
    }

	function renderEstado(curso) {
	    if (curso.bloqueado) {
	        return `
	            <div class="mb-2">
	                <span class="scorm-badge scorm-badge--dark">No disponible por ahora</span>
	            </div>
	            <div class="scorm-note mb-2">
	                ${escapeHtml(curso.bloqueoTexto || 'Debes finalizar tu proceso actual para solicitar otro curso.')}
	            </div>
	            <button class="btn-scorm-muted" disabled>
	                No disponible
	            </button>
	        `;
	    }

	    switch (curso.estadoUsuario) {
	        case 'INSCRITO_ACTIVO':
	            return `
	                <div class="mb-2">
	                    <span class="scorm-badge scorm-badge--success">${escapeHtml(curso.badgeTexto)}</span>
	                </div>
	                <a href="${curso.urlCurso}" target="_blank" rel="noopener" class="btn-scorm-primary">
	                    Ir al curso
	                </a>
	            `;

	        case 'SOLICITUD_PENDIENTE':
	            return `
	                <div class="mb-2">
	                    <span class="scorm-badge scorm-badge--warning">${escapeHtml(curso.badgeTexto)}</span>
	                </div>
	                <div class="scorm-note mb-2">Tu solicitud está siendo revisada.</div>
	                <button class="btn-scorm-muted" disabled>En revisión</button>
	            `;

	        case 'SOLICITUD_OBSERVADA':
	            return `
	                <div class="mb-2">
	                    <span class="scorm-badge scorm-badge--dark">${escapeHtml(curso.badgeTexto)}</span>
	                </div>
	                <div class="scorm-observacion">
	                    ${escapeHtml(curso.observacion || 'Tu solicitud presenta observaciones.')}
	                </div>
	                <button class="btn-scorm-muted" disabled>En revisión</button>
	            `;

	        case 'SOLICITUD_RECHAZADA':
	            return `
	                <div class="mb-2">
	                    <span class="scorm-badge scorm-badge--danger">${escapeHtml(curso.badgeTexto)}</span>
	                </div>
	                <div class="scorm-rechazo">
	                    ${escapeHtml(curso.observacion || 'Tu solicitud fue rechazada.')}
	                </div>
	                <button class="btn-scorm-accent btn-solicitar" data-id="${curso.idCursoScorm}">
	                    Volver a solicitar
	                </button>
	            `;

	        case 'SOLICITUD_APROBADA':
	            return `
	                <div class="mb-2">
	                    <span class="scorm-badge scorm-badge--info">${escapeHtml(curso.badgeTexto)}</span>
	                </div>
	                <div class="scorm-note mb-2">Estamos habilitando tu acceso al curso.</div>
	                <button class="btn-scorm-muted" disabled>Procesando acceso</button>
	            `;

	        case 'SOLICITUD_ERROR':
	            return `
	                <div class="mb-2">
	                    <span class="scorm-badge scorm-badge--danger">${escapeHtml(curso.badgeTexto)}</span>
	                </div>
	                <div class="scorm-rechazo">
	                    ${escapeHtml(curso.observacion || 'Ocurrió un error técnico.')}
	                </div>
	                <button class="btn-scorm-accent btn-solicitar" data-id="${curso.idCursoScorm}">
	                    Reintentar
	                </button>
	            `;

	        case 'CURSO_FINALIZADO':
	            return `
	                <div class="mb-2">
	                    <span class="scorm-badge scorm-badge--dark">${escapeHtml(curso.badgeTexto)}</span>
	                </div>
	                <a href="${curso.urlCurso || '#'}" target="_blank" rel="noopener" class="btn-scorm-primary">
	                    Ver curso
	                </a>
	            `;

	        default:
	            return `
	                <button class="btn-scorm-accent btn-solicitar" data-id="${curso.idCursoScorm}">
	                    Solicitar acceso
	                </button>
	            `;
	    }
	}

    function renderCursos(cursos) {
        if (!cursos || cursos.length === 0) {
            $empty.classList.remove('d-none');
            return;
        }

        $grid.innerHTML = cursos.map(curso => `
            <div class="col-md-6 col-lg-4">
                <div class="card scorm-card">

                    <img src="${curso.imagen || '/img/curso-default.jpg'}"
                         onerror="this.src='/img/curso-default.jpg'"/>

                    <div class="card-body d-flex flex-column">
                        <h5 class="card-title">${escapeHtml(curso.nombre)}</h5>

                        <p class="text-muted small" style="flex-grow:1;">
                            ${escapeHtml(curso.descripcion || 'Curso SCORM')}
                        </p>

                        ${renderEstado(curso)}

                    </div>
                </div>
            </div>
        `).join('');

        $grid.classList.remove('d-none');
    }

    async function cargarCursos() {
        try {
            const res = await fetchJson('/api/scorm/cursos');
            renderCursos(res.data);
        } catch (err) {
            showAlert(err.message);
        } finally {
            $loading.classList.add('d-none');
        }
    }

    async function solicitar(idCursoScorm) {
        try {
            await fetchJson(`/api/scorm/cursos/${idCursoScorm}/solicitudes`, {
                method: 'POST',
                body: JSON.stringify({})
            });

            showAlert('Solicitud enviada correctamente', 'success');
            cargarCursos();

        } catch (err) {
            showAlert(err.message);
        }
    }

    document.addEventListener('click', function (e) {
        const btn = e.target.closest('.btn-solicitar');
        if (!btn) return;

        const id = btn.dataset.id;
        if (!id) return;

        solicitar(id);
    });

    cargarCursos();

})();