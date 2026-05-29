/**
 * bandeja-correo.js
 * Lógica del panel "Contacto con el trabajador" dentro del modal de seguimiento.
 * Se monta cuando se abre el modal (evento bandejaInit) o al hacer click en la pestaña.
 */

(function() {
	"use strict";

	// ── Estado interno del módulo ─────────────────────────────────────────────
	let _idRegistroActual = null;
	let _idChatActual = null;
	let _chatActualData = null;

	// ── Helpers DOM ───────────────────────────────────────────────────────────
	const $ = id => document.getElementById(id);

	function escHtml(str) {
		if (!str) return "";
		return String(str)
			.replace(/&/g, "&amp;").replace(/</g, "&lt;")
			.replace(/>/g, "&gt;").replace(/"/g, "&quot;");
	}

	function fmtFecha(iso) {
		if (!iso) return "";
		const d = new Date(iso);
		const pad = n => String(n).padStart(2, "0");
		return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
	}

	function fmtFechaCorta(iso) {
		if (!iso) return "";
		const d = new Date(iso);
		const pad = n => String(n).padStart(2, "0");
		const hoy = new Date();
		if (d.toDateString() === hoy.toDateString())
			return `${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}`;
		return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}`;
	}

	// ── API calls ─────────────────────────────────────────────────────────────
	const BASE = "/api/admin/chat-correo";

	async function apiGet(url) {
		const r = await fetch(url);
		if (!r.ok) { const t = await r.text().catch(() => ""); throw new Error(t || r.statusText); }
		return r.json();
	}

	async function apiPost(url, body) {
		const r = await fetch(url, { method: "POST", body });
		if (!r.ok) { const t = await r.text().catch(() => ""); throw new Error(t || r.statusText); }
		return r.json().catch(() => ({}));
	}

	// ── Carga lista de chats ──────────────────────────────────────────────────
	async function cargarChats(idRegistro) {
		const list = $("bandejaListChats");
		if (!list) return;
		list.innerHTML = `<div class="bandeja-loading"><i class="bi bi-arrow-repeat"></i> Cargando...</div>`;

		try {
			const chats = await apiGet(`${BASE}/registro/${idRegistro}`);
			renderizarListaChats(chats);
		} catch (e) {
			list.innerHTML = `<div class="bandeja-empty text-danger">Error cargando chats</div>`;
		}
	}

	function renderizarListaChats(chats) {
		const list = $("bandejaListChats");
		if (!list) return;

		if (!chats || chats.length === 0) {
			list.innerHTML = `<div class="bandeja-empty">
        <i class="bi bi-envelope-open" style="font-size:1.5rem;opacity:.3"></i>
        <div>Sin conversaciones aún</div>
      </div>`;
			return;
		}

		list.innerHTML = chats.map(c => {
			const unread = c.noLeidosAdmin > 0
				? `<span class="bandeja-badge-unread">${c.noLeidosAdmin}</span>` : "";
			const adj = c.totalAdjuntos > 0
				? `<span class="bandeja-badge-adj"><i class="bi bi-paperclip"></i>${c.totalAdjuntos}</span>` : "";
			const estadoClass = estadoBadgeClass(c.estado);
			const estadoLabel = estadoLabel_(c.estado);

			return `<div class="bandeja-chat-item ${_idChatActual === c.idChat ? 'selected' : ''}"
	              data-id="${c.idChat}"
	              data-estado="${escHtml(c.estado || '')}"
	              onclick="BandejaCorreo.seleccionarChat(${c.idChat})">
	    <div class="bandeja-chat-item__proceso">${escHtml(c.tipoProcesLabel)}</div>
	    <div class="bandeja-chat-item__preview">${escHtml(c.ultimoMensajePreview || '—')}</div>
	    <div class="bandeja-chat-item__meta">
	      <span class="bandeja-chat-item__fecha">${fmtFechaCorta(c.fechaUltimoMensaje)}</span>
	      <div class="bandeja-chat-item__right">
	        ${adj}
	        <span class="bandeja-badge-estado ${estadoClass}">${estadoLabel}</span>
	        ${unread}
	      </div>
	    </div>
	  </div>`;
		}).join("");
	}

	function estadoBadgeClass(estado) {
		switch (estado) {
			case "PENDIENTE_ADMIN": return "bandeja-badge-estado--pendiente-admin";
			case "PENDIENTE_USUARIO": return "bandeja-badge-estado--pendiente-usuario";
			case "ABIERTO": return "bandeja-badge-estado--abierto";
			case "CERRADO": return "bandeja-badge-estado--cerrado";
			default: return "";
		}
	}

	function estadoLabel_(estado) {
		switch (estado) {
			case "PENDIENTE_ADMIN": return "Pendiente admin";
			case "PENDIENTE_USUARIO": return "Pendiente usuario";
			case "ABIERTO": return "Abierto";
			case "CERRADO": return "Cerrado";
			default: return estado;
		}
	}

	// ── Seleccionar chat → mostrar detalle ────────────────────────────────────
	async function seleccionarChat(idChat) {
		_idChatActual = idChat;

		// Resaltar en lista
		document.querySelectorAll(".bandeja-chat-item").forEach(el => {
			el.classList.toggle("selected", parseInt(el.dataset.id) === idChat);
		});

		const detalle = $("bandejaDetalle");
		if (!detalle) return;
		detalle.innerHTML = `<div class="bandeja-loading">Cargando mensajes...</div>`;

		try {
			const chat = await apiGet(`${BASE}/${idChat}`);
			_chatActualData = chat;
			renderizarDetalle(chat);

			// Actualizar badge en la lista
			const item = document.querySelector(`.bandeja-chat-item[data-id="${idChat}"]`);
			if (item) {
				item.querySelector(".bandeja-badge-unread")?.remove();
				const estadoEl = item.querySelector(".bandeja-badge-estado");
				if (estadoEl) {
					estadoEl.className = `bandeja-badge-estado ${estadoBadgeClass(chat.estado)}`;
					estadoEl.textContent = estadoLabel_(chat.estado);
				}
			}
		} catch (e) {
			detalle.innerHTML = `<div class="bandeja-empty text-danger">Error cargando mensajes</div>`;
		}
	}

	function renderizarDetalle(chat) {
		const detalle = $("bandejaDetalle");
		if (!detalle) return;

		const esCerrado = chat.estado === "CERRADO";
		const btnAccion = esCerrado
			? `<button class="btn btn-sm btn-outline-success py-0" onclick="BandejaCorreo.reabrirChat(${chat.idChat})">
           <i class="bi bi-arrow-counterclockwise"></i> Reabrir
         </button>`
			: `<button class="btn btn-sm btn-outline-secondary py-0" onclick="BandejaCorreo.cerrarChat(${chat.idChat})">
           <i class="bi bi-x-circle"></i> Cerrar chat
         </button>`;

		const mensajesHtml = (chat.mensajes || []).map(renderMensaje).join("");

		detalle.innerHTML = `
		<div class="bandeja-detail__header">
		  <div class="bandeja-detail__header-main">
		    <div class="bandeja-detail__header-title">
		      <i class="bi bi-chat-left-dots me-1"></i>${escHtml(chat.tipoProcesLabel)} | 
			  <span class="bandeja-detail__header-subject">
			    ${escHtml(chat.asuntoHilo || "Sin asunto")}
			  </span>
		    </div>

		  </div>

		  <div class="bandeja-detail__actions">
		    ${btnAccion}
		  </div>
		</div>
      <div class="bandeja-mensajes" id="bandejaMensajesBody">
        ${mensajesHtml || '<div class="bandeja-empty">Sin mensajes</div>'}
      </div>
      ${esCerrado ? '' : `
		<div class="bandeja-reply">
		  <div class="bandeja-reply__header">
		    <span><i class="bi bi-reply me-1"></i>Responder a ${escHtml(chat.correoUsuario)}</span>
		  </div>

		  <textarea id="bandejaReplyCuerpo"
		            class="form-control bandeja-reply__textarea"
		            rows="4"
		            placeholder="Escribe tu respuesta..."></textarea>

		  <div class="bandeja-reply__footer">
		    <div class="bandeja-reply__files">
		      <input type="file"
		             id="bandejaReplyFiles"
		             class="form-control form-control-sm"
		             multiple
		             accept=".pdf,.jpg,.jpeg,.png,.docx">
		    </div>

		    <button class="btn btn-sm btn-primary bandeja-btn-primary"
		            id="btnBandejaResponder"
		            onclick="BandejaCorreo.enviarRespuesta(${chat.idChat})">
		      <i class="bi bi-send me-1"></i> Enviar respuesta
		    </button>
		  </div>
		</div>
	  `}
    `;

		// Scroll al final
		setTimeout(() => {
			const body = $("bandejaMensajesBody");
			if (body) body.scrollTop = body.scrollHeight;
		}, 50);
	}

	function renderMensaje(m) {
		const dir = m.direccion === "SALIENTE" ? "saliente" : "entrante";
		const remitenteLabel = m.direccion === "SALIENTE" ? "Admin" : escHtml(m.remitente || "Usuario");

		const estadoEnvio = m.estadoEnvio === "ERROR"
			? `<div class="bandeja-msg__estado-error"><i class="bi bi-exclamation-circle"></i> Error: ${escHtml(m.errorEnvio)}</div>`
			: "";

		const adjuntosHtml = (m.adjuntos || []).map(a =>
			`<a href="/api/admin/chat-correo/adjunto/${a.idAdjunto}"
          class="bandeja-adj-link" download="${escHtml(a.filename)}" target="_blank">
         <i class="bi bi-paperclip"></i>${escHtml(a.filename)}
       </a>`
		).join("");

		const cuerpo = escHtml(m.cuerpoTexto || "").replace(/\n/g, "<br>");

		return `
      <div class="bandeja-msg bandeja-msg--${dir}">
        <div class="bandeja-msg__meta">
          <span>${remitenteLabel}</span>
          <span>${fmtFecha(m.fechaMensaje)}</span>
          ${m.estadoEnvio === "ENVIADO" ? '<i class="bi bi-check2 text-success"></i>' : ''}
        </div>
        <div class="bandeja-msg__bubble">${cuerpo}</div>
        ${estadoEnvio}
        ${adjuntosHtml ? `<div class="bandeja-msg__adjuntos">${adjuntosHtml}</div>` : ''}
      </div>`;
	}

	// ── Enviar respuesta ──────────────────────────────────────────────────────
	async function enviarRespuesta(idChat) {
		const cuerpo = $("bandejaReplyCuerpo")?.value?.trim();
		if (!cuerpo) { alert("Escribe un mensaje antes de enviar."); return; }

		const btn = $("btnBandejaResponder");
		if (btn) btn.disabled = true;

		const fd = new FormData();
		fd.append("cuerpo", cuerpo);
		const filesInput = $("bandejaReplyFiles");
		if (filesInput?.files?.length) {
			Array.from(filesInput.files).forEach(f => fd.append("files", f));
		}

		try {
			await apiPost(`${BASE}/${idChat}/responder`, fd);
			if ($("bandejaReplyCuerpo")) $("bandejaReplyCuerpo").value = "";
			if (filesInput) filesInput.value = "";
			// Recargar detalle
			await seleccionarChat(idChat);
			// Actualizar lista
			if (_idRegistroActual) await cargarChats(_idRegistroActual);
		} catch (e) {
			alert("Error al enviar: " + e.message);
		} finally {
			if (btn) btn.disabled = false;
		}
	}

	// ── Cerrar / reabrir chat ─────────────────────────────────────────────────
	async function cerrarChat(idChat) {
		if (!confirm("¿Cerrar esta conversación?")) return;
		try {
			await apiPost(`${BASE}/${idChat}/cerrar`, new FormData());
			await seleccionarChat(idChat);
			if (_idRegistroActual) await cargarChats(_idRegistroActual);
		} catch (e) { alert("Error: " + e.message); }
	}

	async function reabrirChat(idChat) {
		try {
			await apiPost(`${BASE}/${idChat}/reabrir`, new FormData());
			await seleccionarChat(idChat);
			if (_idRegistroActual) await cargarChats(_idRegistroActual);
		} catch (e) { alert("Error: " + e.message); }
	}

	// ── Sincronización IMAP ───────────────────────────────────────────────────
	async function sincronizar() {
		const btn = $("btnBandejaSincronizar");
		if (btn) { btn.disabled = true; btn.innerHTML = '<i class="bi bi-arrow-repeat"></i> Sincronizando...'; }

		try {
			const r = await apiPost(`${BASE}/sincronizar`, new FormData());
			const msg = `Sincronizado: ${r.procesados} procesados, ${r.vinculados} vinculados, ${r.noVinculados} no vinculados.`;
			mostrarToastBandeja(msg, "success");

			if (_idRegistroActual) await cargarChats(_idRegistroActual);
			if (_idChatActual) await seleccionarChat(_idChatActual);
		} catch (e) {
			mostrarToastBandeja("Error en sincronización: " + e.message, "danger");
		} finally {
			if (btn) { btn.disabled = false; btn.innerHTML = '<i class="bi bi-arrow-clockwise me-1"></i>Actualizar'; }
		}
	}

	// ── Toast simple ──────────────────────────────────────────────────────────
	function mostrarToastBandeja(mensaje, tipo) {
		const id = "toastBandeja_" + Date.now();
		const div = document.createElement("div");
		div.id = id;
		div.innerHTML = `
      <div class="alert alert-${tipo} alert-dismissible py-2 px-3 shadow-sm" role="alert"
           style="position:fixed;bottom:1rem;right:1rem;z-index:9999;font-size:.8rem;min-width:220px">
        ${escHtml(mensaje)}
        <button type="button" class="btn-close btn-sm" onclick="this.closest('.alert').remove()"></button>
      </div>`;
		document.body.appendChild(div);
		setTimeout(() => div.remove(), 4000);
	}

	// ── Inicializar para un registro ──────────────────────────────────────────
	function init(idRegistro) {
		if (!idRegistro || idRegistro === _idRegistroActual) return;
		_idRegistroActual = idRegistro;
		_idChatActual = null;
		_chatActualData = null;

		// Reset detalle
		const detalle = $("bandejaDetalle");
		if (detalle) {
			detalle.innerHTML = `
        <div class="bandeja-detail__placeholder">
          <i class="bi bi-envelope"></i>
          <span>Selecciona una conversación</span>
        </div>`;
		}

		cargarChats(idRegistro);
	}

	// ── API pública del módulo ────────────────────────────────────────────────
	window.BandejaCorreo = {
		init,
		seleccionarChat,
		enviarRespuesta,
		cerrarChat,
		reabrirChat,
		sincronizar,
		recargarChats: () => { if (_idRegistroActual) cargarChats(_idRegistroActual); }
	};

	
	document.addEventListener("DOMContentLoaded", () => {
	  const btnSeg = document.getElementById("segMainBtnSeg");
	  const btnContacto = document.getElementById("segMainBtnContacto");
	  const btnGuardar = document.querySelector(".modal-seg-footer-guardar");

	  function actualizarVisibilidadGuardar() {
	    if (!btnGuardar) return;

	    const contactoActivo = btnContacto?.classList.contains("active");
	    btnGuardar.classList.toggle("d-none", !!contactoActivo);
	  }

	  btnSeg?.addEventListener("shown.bs.tab", actualizarVisibilidadGuardar);
	  btnContacto?.addEventListener("shown.bs.tab", actualizarVisibilidadGuardar);

	  const modal = document.getElementById("modalSeguimiento");
	  modal?.addEventListener("shown.bs.modal", actualizarVisibilidadGuardar);

	  actualizarVisibilidadGuardar();
	});
	
})();
