(() => {
    "use strict";

    // ═══════════════════════════════════════════════════════
    // ESTADO INTERNO
    // ═══════════════════════════════════════════════════════
    const state = {
        page: 0,
        size: 45,
        totalPages: 0,
        totalElements: 0,
        filtros: {
            q: "",
            idCampania: null,
            idCurso: null,
            estadoRegistro: null,
            anio: null,
            idGrupo: null,
            idResponsable: null,
            etapa: null,
            procedencia: null,
            fechaRegistroDesde: null,
            fechaRegistroHasta: null,
            canal: null,
            estadoEnvio: null,
            tieneSms: null,
            tieneCorreos: null,
            tieneAutomatizaciones: null,
            tieneChat: null,
            tieneErrores: null,
            sinContacto: null
        },
        registroExpandido: null,
        canalExpandido: null,
        campaniaActivaId: null,
        inicializado: false
    };

    let searchDebounce = null;

    // ═══════════════════════════════════════════════════════
    // HELPERS
    // ═══════════════════════════════════════════════════════
    const $ = id => document.getElementById(id);

    function escapeHtml(value) {
        if (value === null || value === undefined) return "";
        return String(value)
            .replaceAll("&", "&amp;")
            .replaceAll("<", "&lt;")
            .replaceAll(">", "&gt;")
            .replaceAll('"', "&quot;")
            .replaceAll("'", "&#039;");
    }

    async function fetchJson(url, opts = {}) {
        const resp = await fetch(url, {
            headers: { "Content-Type": "application/json" },
            ...opts
        });
        if (!resp.ok) {
            const txt = await resp.text().catch(() => "");
            throw new Error(txt || `HTTP ${resp.status}`);
        }
        return resp.json();
    }

    function showEl(el, visible) {
        if (!el) return;
        el.classList.toggle("d-none", !visible);
    }

    // ═══════════════════════════════════════════════════════
    // INICIALIZACIÓN
    // ═══════════════════════════════════════════════════════
    async function init() {
        if (state.inicializado) return;
        state.inicializado = true;

        await cargarFiltros();
        aplicarCampaniaActivaPorDefecto();
        await cargarRegistros(0);
        bindEventos();
    }

    async function refresh() {
        await cargarRegistros(state.page);
    }

    // ═══════════════════════════════════════════════════════
    // CARGA DE FILTROS
    // ═══════════════════════════════════════════════════════
    async function cargarFiltros() {
        try {
            const data = await fetchJson("/api/comunicaciones/filtros");
            state.campaniaActivaId = data.campaniaActivaId || null;

            poblarSelect("com-filter-campania", data.campanias || [],
                c => `<option value="${c.id}">${escapeHtml(c.codigo)} — ${c.anio}</option>`);

            poblarSelect("com-filter-curso", data.cursos || [],
                c => `<option value="${c.id}">${escapeHtml(c.nombre)}</option>`);

            poblarSelect("com-adv-anio", data.anios || [],
                a => `<option value="${a}">${a}</option>`);

            poblarSelect("com-adv-etapa", data.etapas || [],
                e => `<option value="${escapeHtml(e)}">${escapeHtml(e)}</option>`);

            poblarSelect("com-adv-responsable", data.responsables || [],
                r => `<option value="${r.id}">${escapeHtml(r.nombre)}</option>`);

        } catch (e) {
            console.error("Error cargando filtros comunicaciones:", e);
        }
    }

    function poblarSelect(id, items, template) {
        const sel = $(id);
        if (!sel) return;
        const firstOpt = sel.options[0]?.outerHTML || "";
        sel.innerHTML = firstOpt + items.map(template).join("");
    }

    function aplicarCampaniaActivaPorDefecto() {
        const sel = $("com-filter-campania");
        if (!sel) return;

        const avisoEl = $("com-aviso-sin-campania");

        if (state.campaniaActivaId) {
            sel.value = String(state.campaniaActivaId);
            state.filtros.idCampania = state.campaniaActivaId;
            showEl(avisoEl, false);
        } else {
            state.filtros.idCampania = null;
            showEl(avisoEl, true);
        }
    }

    // ═══════════════════════════════════════════════════════
    // CARGA PRINCIPAL
    // ═══════════════════════════════════════════════════════
    async function cargarRegistros(page = 0) {
        state.page = page;

        const loader = $("com-loader");
        const tbody  = $("com-tbody");
        showEl(loader, true);

        try {
            const payload = {
                page: state.page,
                size: state.size,
                ...state.filtros
            };

            const data = await fetchJson("/api/comunicaciones/registros", {
                method: "POST",
                body: JSON.stringify(payload)
            });

            state.totalPages    = data.totalPages    ?? 0;
            state.totalElements = data.totalElements ?? 0;

            renderTabla(data.content || []);
            renderPaginacion();

        } catch (e) {
            console.error("Error cargando registros comunicaciones:", e);
            if (tbody) tbody.innerHTML = `
                <tr><td colspan="12" class="text-center text-danger py-4">
                    <i class="bi bi-exclamation-triangle me-2"></i>Error al cargar datos.
                </td></tr>`;
        } finally {
            showEl(loader, false);
        }
    }

    // ═══════════════════════════════════════════════════════
    // RENDER TABLA
    // ═══════════════════════════════════════════════════════
    function renderTabla(rows) {
        const tbody = $("com-tbody");
        if (!tbody) return;

        if (!rows.length) {
            tbody.innerHTML = `
                <tr><td colspan="12" class="text-center text-muted py-4">
                    <i class="bi bi-inbox me-2"></i>No se encontraron registros.
                </td></tr>`;
            return;
        }

        tbody.innerHTML = rows.map(r => renderFila(r)).join("");
    }

    function renderFila(r) {
        const isExpanded = state.registroExpandido === r.idRegistro;
        const estadoBadge = badgeEstado(r.estadoRegistro);
        const ucBadge = r.ultimoContactoCanal
            ? `<br><span class="badge com-badge-canal-mini com-canal-${(r.ultimoContactoCanal || "").toLowerCase()}">${escapeHtml(r.ultimoContactoCanal)}</span>`
            : "";

        return `
        <tr class="com-row${isExpanded ? " com-row--expanded" : ""}" data-id="${r.idRegistro}">
            <td class="com-td">${escapeHtml(r.fechaRegistro || "—")}</td>
            <td class="com-td"><span class="com-dni">${escapeHtml(r.dni || "—")}</span></td>
            <td class="com-td com-nombre">${escapeHtml(r.nombreCompleto || "—")}</td>
            <td class="com-td d-none d-lg-table-cell">${escapeHtml(r.telefono || "—")}</td>
            <td class="com-td d-none d-xl-table-cell com-correo">${escapeHtml(r.correo || "—")}</td>
            <td class="com-td d-none d-md-table-cell">${escapeHtml(r.curso || "—")}</td>
            <td class="com-td d-none d-lg-table-cell">${escapeHtml(r.campania || "—")}</td>
            <td class="com-td d-none d-xl-table-cell">${escapeHtml(r.grupo || "—")}</td>
            <td class="com-td">${estadoBadge}</td>
            <td class="com-td d-none d-md-table-cell"><span class="com-etapa">${escapeHtml(r.etapa || "—")}</span></td>
            <td class="com-td d-none d-lg-table-cell">
                ${r.ultimoContacto ? `<span class="com-ultimo-contacto">${escapeHtml(r.ultimoContacto)}</span>${ucBadge}` : '<span class="text-muted">—</span>'}
            </td>
            <td class="com-td com-td-canales">
                ${renderResumenCanales(r)}
            </td>
        </tr>
        ${isExpanded ? renderFilaExpandida(r.idRegistro) : ""}
        `.trim();
    }

    function renderResumenCanales(r) {
        const sms    = r.totalSms             || 0;
        const correo = r.totalCorreos         || 0;
        const auto   = r.totalAutomatizaciones || 0;
        const chat   = r.totalChats           || 0;
        const error  = r.totalErrores         || 0;

        const btnSms    = renderCanalBtn("SMS",    sms,    "sms",    r.idRegistro, false);
        const btnCorreo = renderCanalBtn("Correos", correo, "correo", r.idRegistro, false);
        const btnAuto   = renderCanalBtn("Auto",   auto,   "auto",   r.idRegistro, false);
        const btnChat   = renderCanalBtnChat(chat);
        const btnError  = error > 0 ? renderCanalBtn("Error", error, "error", r.idRegistro, true) : "";

        return `<div class="com-canales-wrap">${btnSms}${btnCorreo}${btnAuto}${btnChat}${btnError}</div>`;
    }

    function renderCanalBtn(label, count, canal, idRegistro, isError) {
        const disabled  = count === 0 ? "disabled" : "";
        const activeClass = (state.registroExpandido === idRegistro && state.canalExpandido === canal.toUpperCase())
            ? " com-channel-btn--active" : "";
        const varClass  = isError ? "com-channel-btn--error" : `com-channel-btn--${canal}`;
        return `<button type="button"
            class="com-channel-btn ${varClass}${activeClass} ${disabled}"
            data-canal="${canal.toUpperCase()}"
            data-registro="${idRegistro}"
            ${disabled ? "aria-disabled='true'" : ""}>
            ${escapeHtml(label)} <span class="com-channel-count">${count}</span>
        </button>`;
    }

    function renderCanalBtnChat(count) {
        return `<button type="button"
            class="com-channel-btn com-channel-btn--chat"
            disabled
            title="Disponible en una próxima fase"
            data-bs-toggle="tooltip">
            Chat <span class="com-channel-count">${count}</span>
        </button>`;
    }

    function renderFilaExpandida(idRegistro) {
        return `<tr class="com-expanded-row" id="com-expanded-${idRegistro}">
            <td colspan="12" class="p-0">
                <div class="com-expanded-inner" id="com-expanded-inner-${idRegistro}">
                    <div class="text-center py-3 text-muted">
                        <div class="spinner-border spinner-border-sm me-2"></div>Cargando…
                    </div>
                </div>
            </td>
        </tr>`;
    }

    // ═══════════════════════════════════════════════════════
    // BADGES
    // ═══════════════════════════════════════════════════════
    function badgeEstado(estado) {
        const map = {
            PRE_REGISTRADO: ["bg-warning text-dark", "PRE-REGISTRADO"],
            APROBADO:       ["bg-success text-white", "APROBADO"],
            RECHAZADO:      ["bg-danger text-white",  "RECHAZADO"]
        };
        const [cls, label] = map[estado] || ["bg-secondary text-white", estado || "—"];
        return `<span class="badge ${cls} com-badge-estado">${label}</span>`;
    }

    function badgeEstadoEnvio(estado) {
        const map = {
            ENVIADO:    "com-badge-enviado",
            CONFIRMADO: "com-badge-enviado",
            PENDIENTE:  "com-badge-pendiente",
            ENVIANDO:   "com-badge-enviando",
            ERROR:      "com-badge-error",
            FALLO:      "com-badge-error"
        };
        const cls = map[(estado || "").toUpperCase()] || "com-badge-default";
        return `<span class="badge com-badge-envio ${cls}">${escapeHtml(estado || "—")}</span>`;
    }

    // ═══════════════════════════════════════════════════════
    // PAGINACIÓN
    // ═══════════════════════════════════════════════════════
    function renderPaginacion() {
        const wrapper = $("com-pagination");
        const info    = $("com-pagination-info");
        const list    = $("com-pagination-list");
        if (!wrapper || !info || !list) return;

        showEl(wrapper, state.totalElements > 0);

        const from = state.page * state.size + 1;
        const to   = Math.min((state.page + 1) * state.size, state.totalElements);
        info.textContent = `Mostrando ${from}–${to} de ${state.totalElements} registros`;

        const pages  = state.totalPages;
        const cur    = state.page;
        const maxBtn = 7;
        let html = "";

        html += `<li class="page-item${cur === 0 ? " disabled" : ""}">
            <a class="page-link" data-page="${cur - 1}" href="#">&laquo;</a></li>`;

        let start = Math.max(0, cur - 3);
        let end   = Math.min(pages - 1, start + maxBtn - 1);
        if (end - start < maxBtn - 1) start = Math.max(0, end - maxBtn + 1);

        for (let i = start; i <= end; i++) {
            html += `<li class="page-item${i === cur ? " active" : ""}">
                <a class="page-link" data-page="${i}" href="#">${i + 1}</a></li>`;
        }

        html += `<li class="page-item${cur >= pages - 1 ? " disabled" : ""}">
            <a class="page-link" data-page="${cur + 1}" href="#">&raquo;</a></li>`;

        list.innerHTML = html;
    }

    // ═══════════════════════════════════════════════════════
    // DESPLEGABLE POR CANAL
    // ═══════════════════════════════════════════════════════
    async function abrirCanalRegistro(idRegistro, canal) {
        // Si ya está expandido el mismo registro+canal, lo cierra
        if (state.registroExpandido === idRegistro && state.canalExpandido === canal) {
            cerrarExpandido();
            return;
        }

        state.registroExpandido = idRegistro;
        state.canalExpandido    = canal;

        // Re-renderiza fila con estado expandido (para mostrar fila expandida + botón activo)
        await cargarRegistros(state.page);

        const inner = $(`com-expanded-inner-${idRegistro}`);
        if (!inner) return;

        try {
            const items = await fetchJson(`/api/comunicaciones/registros/${idRegistro}/canal/${canal}`);
            inner.innerHTML = renderDesplegable(canal, items);
            initTooltips(inner);
        } catch (e) {
            console.error("Error cargando historial canal:", e);
            inner.innerHTML = `<div class="text-danger p-3">Error al cargar el historial.</div>`;
        }
    }

    function cerrarExpandido() {
        state.registroExpandido = null;
        state.canalExpandido    = null;
        cargarRegistros(state.page);
    }

    function renderDesplegable(canal, items) {
        const titulo = {
            SMS:    "SMS enviados",
            CORREO: "Correos enviados",
            AUTO:   "Automatizaciones",
            ERROR:  "Mensajes con error"
        }[canal] || canal;

        if (!items || items.length === 0) {
            return `<div class="com-expanded-content p-3">
                <div class="com-expanded-title">
                    <i class="bi bi-${iconCanal(canal)} me-2"></i>${escapeHtml(titulo)}
                </div>
                <div class="text-muted small mt-2">
                    <i class="bi bi-inbox me-1"></i>No hay mensajes para mostrar.
                </div>
            </div>`;
        }

        const mostrarCanalCol = canal === "ERROR" || canal === "AUTO";

        let headers = `<th>Fecha</th>`;
        if (canal === "SMS")    headers += `<th>Plantilla</th>`;
        if (canal === "CORREO") headers += `<th>Asunto / Ref</th>`;
        if (canal === "AUTO")   headers += `<th>Tipo notificación</th><th>Canal</th><th>Fecha env./prog.</th>`;
        if (canal === "ERROR")  headers += `<th>Canal</th><th>Tipo</th>`;
        headers += `<th>Estado</th><th>Intentos</th><th>Preview</th><th></th>`;

        const rows = items.map(item => renderItemDesplegable(item, canal)).join("");

        return `<div class="com-expanded-content">
            <div class="com-expanded-header px-3 pt-2 pb-1 d-flex align-items-center gap-2">
                <i class="bi bi-${iconCanal(canal)} com-expanded-icon-${canal.toLowerCase()}"></i>
                <span class="com-expanded-title">${escapeHtml(titulo)}</span>
                <span class="badge bg-secondary ms-auto">${items.length}</span>
            </div>
            <div class="table-responsive">
                <table class="table table-sm com-sub-table mb-0">
                    <thead><tr>${headers}</tr></thead>
                    <tbody>${rows}</tbody>
                </table>
            </div>
        </div>`;
    }

    function renderItemDesplegable(item, canal) {
        let cols = `<td class="com-sub-td">${escapeHtml(item.fecha || "—")}</td>`;

        if (canal === "SMS") {
            cols += `<td class="com-sub-td">${escapeHtml(item.tipo || "—")}</td>`;
        } else if (canal === "CORREO") {
            cols += `<td class="com-sub-td">${escapeHtml(item.tipo || "—")}</td>`;
        } else if (canal === "AUTO") {
            cols += `<td class="com-sub-td">${escapeHtml(item.tipo || "—")}</td>`;
            cols += `<td class="com-sub-td">${escapeHtml(item.canal || "—")}</td>`;
            cols += `<td class="com-sub-td">${escapeHtml(item.fecha || "—")}</td>`;
        } else if (canal === "ERROR") {
            cols += `<td class="com-sub-td">${escapeHtml(item.canal || "—")}</td>`;
            cols += `<td class="com-sub-td">${escapeHtml(item.tipo || "—")}</td>`;
        }

        cols += `<td class="com-sub-td">${badgeEstadoEnvio(item.estado)}</td>`;
        cols += `<td class="com-sub-td text-center">${item.intentos ?? "—"}</td>`;
        cols += `<td class="com-sub-td com-preview">${escapeHtml(item.preview || "—")}</td>`;
        cols += `<td class="com-sub-td">
            <button type="button" class="btn btn-xs btn-outline-primary com-btn-detalle"
                data-origen="${escapeHtml(item.origen)}"
                data-id-origen="${item.idOrigen}">
                <i class="bi bi-eye me-1"></i>Ver detalle
            </button>
        </td>`;

        return `<tr>${cols}</tr>`;
    }

    function iconCanal(canal) {
        const map = { SMS: "phone", CORREO: "envelope", AUTO: "bell", ERROR: "exclamation-triangle", CHAT: "chat-dots" };
        return map[canal] || "circle";
    }

    // ═══════════════════════════════════════════════════════
    // MODAL DETALLE
    // ═══════════════════════════════════════════════════════
    async function abrirDetalle(origen, idOrigen) {
        const body = $("com-modal-detalle-body");
        if (!body) return;

        body.innerHTML = `<div class="text-center py-3">
            <div class="spinner-border spinner-border-sm text-primary"></div>
        </div>`;

        const modalEl = $("comModalDetalle");
        const bsModal = bootstrap.Modal.getOrCreateInstance(modalEl);
        bsModal.show();

        try {
            const d = await fetchJson(`/api/comunicaciones/mensajes/${origen}/${idOrigen}`);
            body.innerHTML = renderModalDetalle(d);
        } catch (e) {
            body.innerHTML = `<div class="text-danger"><i class="bi bi-exclamation-triangle me-2"></i>No se pudo cargar el detalle.</div>`;
        }
    }

    function renderModalDetalle(d) {
        if (!d) return `<div class="text-muted">No disponible.</div>`;

        const campo = (label, valor) => valor
            ? `<div class="com-detail-campo">
                <span class="com-detail-label">${escapeHtml(label)}</span>
                <span class="com-detail-valor">${escapeHtml(String(valor))}</span>
               </div>`
            : "";

        let html = `<div class="com-detail-header mb-3">
            <span class="badge com-badge-origen-${(d.origen || "").toLowerCase()}">${escapeHtml(d.origen || "")}</span>
            ${badgeEstadoEnvio(d.estado)}
        </div>
        <div class="com-detail-grid">`;

        html += campo("Canal", d.canal);
        html += campo("Tipo / Plantilla", d.tipo);
        html += campo("Destinatario", d.destinatario);
        html += campo("Asunto", d.asunto);
        html += campo("Intentos", d.intentos);
        html += campo("HTTP Status", d.httpStatus);
        html += campo("Proveedor", d.provider);
        html += campo("Provider ID", d.providerId);
        html += campo("Respuesta proveedor", d.respuestaProveedor);
        html += campo("Error", d.error);
        html += campo("Fecha creación", d.fechaCreacion);
        html += campo("Fecha envío", d.fechaEnvio);
        html += campo("Fecha confirmación", d.fechaConfirmacion);
        html += campo("Fecha programada", d.fechaProgramada);
        html += campo("Último intento", d.fechaUltimoIntento);
        html += `</div>`;

        // Cuerpo del mensaje (seguro — siempre como texto)
        const cuerpoTexto = d.cuerpo || d.cuerpoHtml;
        if (cuerpoTexto) {
            html += `<div class="com-detail-cuerpo mt-3">
                <div class="com-detail-label mb-1">Mensaje completo</div>
                <pre class="com-detail-pre">${escapeHtml(cuerpoTexto)}</pre>
            </div>`;
        }

        return html;
    }

    // ═══════════════════════════════════════════════════════
    // FILTROS
    // ═══════════════════════════════════════════════════════
    function leerFiltrosTop() {
        state.filtros.q            = ($("com-search")?.value || "").trim() || null;
        state.filtros.estadoRegistro = $("com-filter-estado")?.value || null;
        const camId = $("com-filter-campania")?.value;
        state.filtros.idCampania = camId ? parseInt(camId, 10) : null;
        const curId = $("com-filter-curso")?.value;
        state.filtros.idCurso = curId ? parseInt(curId, 10) : null;
    }

    function leerFiltrosAvanzados() {
        const anio = $("com-adv-anio")?.value;
        state.filtros.anio = anio ? parseInt(anio, 10) : null;

        const grupo = $("com-adv-grupo")?.value;
        state.filtros.idGrupo = grupo ? parseInt(grupo, 10) : null;

        const resp = $("com-adv-responsable")?.value;
        state.filtros.idResponsable = resp ? parseInt(resp, 10) : null;

        state.filtros.etapa      = $("com-adv-etapa")?.value      || null;
        state.filtros.procedencia = $("com-adv-procedencia")?.value || null;
        state.filtros.fechaRegistroDesde = $("com-adv-fecha-desde")?.value || null;
        state.filtros.fechaRegistroHasta = $("com-adv-fecha-hasta")?.value || null;
        state.filtros.canal      = $("com-adv-canal")?.value       || null;
        state.filtros.estadoEnvio = $("com-adv-estado-envio")?.value || null;

        state.filtros.tieneSms             = $("com-adv-tiene-sms")?.checked     || null;
        state.filtros.tieneCorreos         = $("com-adv-tiene-correos")?.checked  || null;
        state.filtros.tieneAutomatizaciones = $("com-adv-tiene-auto")?.checked    || null;
        state.filtros.tieneChat            = $("com-adv-tiene-chat")?.checked     || null;
        state.filtros.tieneErrores         = $("com-adv-tiene-errores")?.checked  || null;
        state.filtros.sinContacto          = $("com-adv-sin-contacto")?.checked   || null;

        // Convertir false a null para no enviar valores innecesarios
        const bools = ["tieneSms","tieneCorreos","tieneAutomatizaciones","tieneChat","tieneErrores","sinContacto"];
        bools.forEach(k => { if (!state.filtros[k]) state.filtros[k] = null; });
    }

    function aplicarFiltros() {
        leerFiltrosTop();
        leerFiltrosAvanzados();
        cerrarExpandidoSilencioso();
        cargarRegistros(0);
    }

    function limpiarFiltros() {
        // Limpiar campos superiores
        const searchEl = $("com-search");
        if (searchEl) searchEl.value = "";
        const estadoEl = $("com-filter-estado");
        if (estadoEl) estadoEl.value = "";
        const cursoEl = $("com-filter-curso");
        if (cursoEl) cursoEl.value = "";

        // Limpiar avanzados
        ["com-adv-anio","com-adv-grupo","com-adv-responsable","com-adv-etapa","com-adv-procedencia",
         "com-adv-fecha-desde","com-adv-fecha-hasta","com-adv-canal","com-adv-estado-envio"].forEach(id => {
            const el = $(id);
            if (el) el.value = "";
        });
        ["com-adv-tiene-sms","com-adv-tiene-correos","com-adv-tiene-auto","com-adv-tiene-chat",
         "com-adv-tiene-errores","com-adv-sin-contacto"].forEach(id => {
            const el = $(id);
            if (el) el.checked = false;
        });

        // Reset filtros a estado inicial con campaña activa
        Object.keys(state.filtros).forEach(k => { state.filtros[k] = null; });
        aplicarCampaniaActivaPorDefecto();

        cerrarExpandidoSilencioso();
        cargarRegistros(0);
    }

    function cerrarExpandidoSilencioso() {
        state.registroExpandido = null;
        state.canalExpandido    = null;
    }

    // ═══════════════════════════════════════════════════════
    // TOOLTIPS
    // ═══════════════════════════════════════════════════════
    function initTooltips(container) {
        container?.querySelectorAll('[data-bs-toggle="tooltip"]').forEach(el => {
            new bootstrap.Tooltip(el, { trigger: "hover focus" });
        });
    }

    // ═══════════════════════════════════════════════════════
    // GRUPOS DINÁMICOS
    // ═══════════════════════════════════════════════════════
    async function cargarGrupos() {
        const idCampania = state.filtros.idCampania;
        const idCurso    = state.filtros.idCurso;
        const sel = $("com-adv-grupo");
        if (!sel) return;

        if (!idCampania && !idCurso) {
            sel.innerHTML = `<option value="">Todos</option>`;
            return;
        }

        try {
            const params = new URLSearchParams();
            if (idCampania) params.set("idCampania", idCampania);
            if (idCurso)    params.set("idCurso", idCurso);
            const grupos = await fetchJson(`/api/comunicaciones/filtros/grupos?${params}`);
            sel.innerHTML = `<option value="">Todos</option>` +
                grupos.map(g => `<option value="${g.id}">${escapeHtml(g.codigo)} — ${escapeHtml(g.nombre || g.codigo)}</option>`).join("");
        } catch (e) {
            sel.innerHTML = `<option value="">Todos</option>`;
        }
    }

    // ═══════════════════════════════════════════════════════
    // BIND DE EVENTOS
    // ═══════════════════════════════════════════════════════
    function bindEventos() {
        // Buscador con debounce
        $("com-search")?.addEventListener("input", () => {
            clearTimeout(searchDebounce);
            searchDebounce = setTimeout(() => {
                state.filtros.q = ($("com-search")?.value || "").trim() || null;
                cerrarExpandidoSilencioso();
                cargarRegistros(0);
            }, 350);
        });

        // Filtros top en tiempo real
        $("com-filter-estado")?.addEventListener("change", () => {
            state.filtros.estadoRegistro = $("com-filter-estado").value || null;
            cerrarExpandidoSilencioso();
            cargarRegistros(0);
        });

        $("com-filter-campania")?.addEventListener("change", () => {
            const v = $("com-filter-campania").value;
            state.filtros.idCampania = v ? parseInt(v, 10) : null;
            cerrarExpandidoSilencioso();
            cargarGrupos();
            cargarRegistros(0);
        });

        $("com-filter-curso")?.addEventListener("change", () => {
            const v = $("com-filter-curso").value;
            state.filtros.idCurso = v ? parseInt(v, 10) : null;
            cerrarExpandidoSilencioso();
            cargarGrupos();
            cargarRegistros(0);
        });

        // Botones limpiar
        $("com-btn-limpiar")?.addEventListener("click", limpiarFiltros);
        $("com-btn-adv-limpiar")?.addEventListener("click", limpiarFiltros);

        // Filtros avanzados: aplicar
        $("com-btn-adv-aplicar")?.addEventListener("click", () => {
            aplicarFiltros();
            bootstrap.Offcanvas.getInstance($("comFiltrosAvanzados"))?.hide();
        });

        // Paginación (delegada)
        $("com-pagination-list")?.addEventListener("click", e => {
            e.preventDefault();
            const link = e.target.closest("[data-page]");
            if (!link) return;
            const pg = parseInt(link.dataset.page, 10);
            if (pg >= 0 && pg < state.totalPages) cargarRegistros(pg);
        });

        // Delegación en tbody: botones canal + ver detalle
        $("com-tbody")?.addEventListener("click", async e => {
            // Botón canal
            const btnCanal = e.target.closest(".com-channel-btn:not([disabled])");
            if (btnCanal && !btnCanal.hasAttribute("aria-disabled")) {
                const canal       = btnCanal.dataset.canal;
                const idRegistro  = parseInt(btnCanal.dataset.registro, 10);
                await abrirCanalRegistro(idRegistro, canal);
                return;
            }

            // Botón ver detalle (dentro del desplegable que está en tbody)
            const btnDetalle = e.target.closest(".com-btn-detalle");
            if (btnDetalle) {
                const origen   = btnDetalle.dataset.origen;
                const idOrigen = btnDetalle.dataset.idOrigen;
                await abrirDetalle(origen, idOrigen);
                return;
            }
        });

        // Tooltips en botones chat
        $("com-tbody")?.querySelectorAll('[data-bs-toggle="tooltip"]').forEach(el => {
            new bootstrap.Tooltip(el, { trigger: "hover focus" });
        });
    }

    // ═══════════════════════════════════════════════════════
    // EXPOSICIÓN GLOBAL
    // ═══════════════════════════════════════════════════════
    window.AdminComunicaciones = { init, refresh };
    window.initComunicaciones  = init;

})();
