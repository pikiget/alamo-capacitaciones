// ═══════════════════════════════════════════════════════════════════════════
// AVATAR — SUBIDA DE FOTO DE PERFIL (funciona en inicio.html y miPerfil.html)
// ═══════════════════════════════════════════════════════════════════════════
document.getElementById("inputFotoPerfil")?.addEventListener("change", async (e) => {
	const file = e.target.files[0];
	if (!file) return;

	const wrap    = document.getElementById("avatarWrap");
	const content = document.getElementById("avatarOverlayContent");

	wrap?.classList.add("avatar-uploading");
	if (content) content.innerHTML = '<div class="avatar-spinner"></div>';

	const fd = new FormData();
	fd.append("foto", file);

	try {
		const res  = await fetch("/api/perfil/foto", { method: "POST", body: fd });
		const data = await res.json();

		if (data.ok) {
			const initials = document.getElementById("avatarInitials");
			if (initials) initials.remove();

			let img = document.getElementById("avatarImg");
			if (!img) {
				img = document.createElement("img");
				img.id        = "avatarImg";
				img.className = "avatar-img";
				img.alt       = "Foto de perfil";
				wrap?.prepend(img);
			}
			img.src = "/api/perfil/foto/ver?t=" + Date.now();
		} else {
			console.error("Error al subir foto:", data.message);
		}
	} catch (err) {
		console.error("Error al subir foto:", err);
	} finally {
		wrap?.classList.remove("avatar-uploading");
		if (content) content.innerHTML = "📷";
		e.target.value = "";
	}
});

document.addEventListener("DOMContentLoaded", () => {

	// ═══════════════════════════════════════════════════════════════
	// 1. PERFIL — MODO VISTA / EDICIÓN
	// ═══════════════════════════════════════════════════════════════

	const form = document.getElementById("perfilInlineForm");
	const btnEditar = document.getElementById("btnEditarDatos");
	const btnGuardar = document.getElementById("btnPerfilGuardar");
	const btnCancelar = document.getElementById("btnPerfilCancelar");

	if (form && btnEditar) {

		// Devuelve todos los inputs editables en el momento de llamarlo
		const getEditableInputs = () =>
			Array.from(form.querySelectorAll(".editable-input"));

		// Snapshot de valores para poder cancelar
		const snapshot = new Map();

		const captureSnapshot = () => {
			getEditableInputs().forEach(el => snapshot.set(el.name || el.id, el.value));
		};

		const restoreSnapshot = () => {
			getEditableInputs().forEach(el => {
				const key = el.name || el.id;
				if (snapshot.has(key)) el.value = snapshot.get(key);
			});
		};

		const enterEditMode = () => {
			captureSnapshot();
			form.classList.remove("form--view");
			form.classList.add("form--edit");
			getEditableInputs().forEach(el => el.removeAttribute("disabled"));
			// Abrir "Ver más datos" automáticamente para que dep/prov/dist sean visibles
			setExtraOpen(true);
			// Cargar ubigeo la primera vez
			initUbigeo();
		};

		const exitEditMode = () => {
			form.classList.remove("form--edit");
			form.classList.add("form--view");
			getEditableInputs().forEach(el => el.setAttribute("disabled", ""));
		};

		btnEditar.addEventListener("click", enterEditMode);

		btnCancelar?.addEventListener("click", () => {
			restoreSnapshot();
			exitEditMode();
		});

		// Bloquear doble submit
		form.addEventListener("submit", () => {
			if (btnGuardar) {
				btnGuardar.disabled = true;
				btnGuardar.textContent = "Guardando...";
			}
		});
	}


	// ═══════════════════════════════════════════════════════════════
	// 2. VER MÁS DATOS (toggle campos extra)
	// ═══════════════════════════════════════════════════════════════

	const btnToggleExtra = document.getElementById("btnToggleExtra");
	const perfilExtra = document.getElementById("perfilExtra");

	const setExtraOpen = (open) => {
		if (!btnToggleExtra || !perfilExtra) return;

		btnToggleExtra.setAttribute("aria-expanded", open ? "true" : "false");
		btnToggleExtra.textContent = open ? "Ocultar datos" : "Ver más datos";

		if (open) {
			perfilExtra.hidden = false;
			requestAnimationFrame(() => perfilExtra.classList.add("is-open"));
		} else {
			perfilExtra.classList.remove("is-open");
			setTimeout(() => { perfilExtra.hidden = true; }, 220);
		}
	};

	btnToggleExtra?.addEventListener("click", () => {
		const open = btnToggleExtra.getAttribute("aria-expanded") === "true";
		setExtraOpen(!open);
	});


	// ═══════════════════════════════════════════════════════════════
	// 3. UBIGEO — SELECTS ENCADENADOS
	// ═══════════════════════════════════════════════════════════════

	const selDep = document.getElementById("pfDepartamento");
	const selProv = document.getElementById("pfProvincia");
	const selDist = document.getElementById("pfDistrito");

	let ubigeoLoaded = false;

	function fillSelect(sel, items, valueKey, labelKey, selectedId, placeholder = "— Selecciona —") {
		if (!sel) return;

		sel.innerHTML = "";

		const first = document.createElement("option");
		first.value = "";
		first.textContent = placeholder;
		first.disabled = true;
		first.selected = !selectedId;
		sel.appendChild(first);

		items.forEach(item => {
			const opt = document.createElement("option");
			opt.value = item[valueKey] ?? "";
			opt.textContent = item[labelKey] ?? "—";
			if (selectedId != null && String(item[valueKey]) === String(selectedId)) {
				opt.selected = true;
				first.selected = false;
			}
			sel.appendChild(opt);
		});
	}

	async function loadDeps(selectedDepId) {
		try {
			const res = await fetch("/api/ubigeo/public/departamentos");
			if (!res.ok) return;
			const data = await res.json();
			fillSelect(selDep, data, "idDepartamento", "nombre", selectedDepId, "— Selecciona un departamento —");
		} catch (e) {
			console.error("Error cargando departamentos", e);
		}
	}

	async function loadProvs(depId, selectedProvId) {
		if (!depId) {
			selProv.innerHTML = '<option value="" disabled selected>Selecciona una provincia</option>';
			selProv.disabled = true;
			selDist.innerHTML = '<option value="" disabled selected>Selecciona un distrito</option>';
			selDist.disabled = true;
			return;
		}
		try {
			const res = await fetch(`/api/ubigeo/public/departamentos/${depId}/provincias`);
			if (!res.ok) return;
			const data = await res.json();
			fillSelect(selProv, data, "idProvincia", "nombre", selectedProvId, "— Selecciona una provincia —");
			selProv.disabled = false;
		} catch (e) {
			console.error("Error cargando provincias", e);
		}
	}

	async function loadDists(provId, selectedDistId) {
		if (!provId) {
			selDist.innerHTML = '<option value="" disabled selected>Selecciona un distrito</option>';
			selDist.disabled = true;
			return;
		}
		try {
			const res = await fetch(`/api/ubigeo/public/provincias/${provId}/distritos`);
			if (!res.ok) return;
			const data = await res.json();
			fillSelect(selDist, data, "idDistrito", "nombre", selectedDistId, "— Selecciona un distrito —"); selDist.disabled = false;
		} catch (e) {
			console.error("Error cargando distritos", e);
		}
	}

	async function initUbigeo() {
		if (ubigeoLoaded) return;   // solo cargar una vez
		ubigeoLoaded = true;

		if (!selDep || !selProv || !selDist) return;

		const ubigeoData = document.getElementById("pfUbigeoData");
		const depId = ubigeoData?.dataset.depId || null;
		const provId = ubigeoData?.dataset.provId || null;
		const distId = ubigeoData?.dataset.distId || null;

		await loadDeps(depId);
		if (depId) {
			await loadProvs(depId, provId);
			if (provId) {
				await loadDists(provId, distId);
			}
		}
	}

	// Cascading al cambiar selects
	selDep?.addEventListener("change", () => {
		loadProvs(selDep.value, null);
		if (selDist) {
			selDist.innerHTML = '<option value="" disabled selected>Selecciona un distrito</option>';
			selDist.disabled = true;
		}
	});

	selProv?.addEventListener("change", () => {
		loadDists(selProv.value, null);
	});


	// ═══════════════════════════════════════════════════════════════
	// 4. CAMBIAR CONTRASEÑA
	// ═══════════════════════════════════════════════════════════════

	const btnAbrirPw = document.getElementById('btnAbrirCambioPassword');
	const btnCancelarPw = document.getElementById('btnCancelarCambioPassword');
	const btnGuardarPw = document.getElementById('btnGuardarPassword');
	const btnPwVolver = document.getElementById('btnPwVolver');
	const pwChangeForm = document.getElementById('pwChange-form');
	const pwChangeIdle = document.getElementById('pwChange-idle');
	const pwStep1 = document.getElementById('pwStep1');
	const pwStep2 = document.getElementById('pwStep2');
	const pwError = document.getElementById('pwError');

	function pwMostrarError(msg) {
		if (!pwError) return;
		pwError.textContent = '⚠️ ' + msg;
		pwError.hidden = false;
	}
	function pwLimpiarError() {
		if (!pwError) return;
		pwError.textContent = '';
		pwError.hidden = true;
	}
	function pwReset() {
		const pwActual = document.getElementById('pwActual');
		const pwNueva = document.getElementById('pwNueva');
		const pwConfirmar = document.getElementById('pwConfirmar');
		if (pwActual) pwActual.value = '';
		if (pwNueva) pwNueva.value = '';
		if (pwConfirmar) pwConfirmar.value = '';
		pwLimpiarError();
		if (pwStep1) pwStep1.hidden = false;
		if (pwStep2) pwStep2.hidden = true;
		if (pwChangeForm) pwChangeForm.hidden = true;
		if (pwChangeIdle) pwChangeIdle.hidden = false;
	}

	btnAbrirPw?.addEventListener('click', () => {
		if (pwChangeIdle) pwChangeIdle.hidden = true;
		if (pwChangeForm) pwChangeForm.hidden = false;
	});

	btnCancelarPw?.addEventListener('click', pwReset);
	btnPwVolver?.addEventListener('click', pwReset);

	document.querySelectorAll('.pw-eye').forEach(btn => {
		btn.addEventListener('click', () => {
			const input = document.getElementById(btn.getAttribute('data-target'));
			if (!input) return;
			input.type = input.type === 'password' ? 'text' : 'password';
			btn.textContent = input.type === 'password' ? 'Mostrar' : 'Ocultar';
		});
	});

	btnGuardarPw?.addEventListener('click', async () => {
		pwLimpiarError();

		const actual = document.getElementById('pwActual')?.value || '';
		const nueva = document.getElementById('pwNueva')?.value || '';
		const confirmar = document.getElementById('pwConfirmar')?.value || '';

		if (!actual) { pwMostrarError('Ingresa tu contraseña actual'); return; }
		if (nueva.length < 8) { pwMostrarError('La nueva contraseña debe tener mínimo 8 caracteres'); return; }
		if (nueva !== confirmar) { pwMostrarError('Las contraseñas no coinciden'); return; }
		if (actual === nueva) { pwMostrarError('La nueva contraseña debe ser diferente a la actual'); return; }

		btnGuardarPw.disabled = true;
		btnGuardarPw.textContent = 'Guardando...';

		try {
			const fd = new FormData();
			fd.append('passwordActual', actual);
			fd.append('passwordNueva', nueva);
			fd.append('confirmar', confirmar);

			const resp = await fetch('/api/perfil/cambiar-password', { method: 'POST', body: fd });
			const data = await resp.json();

			if (data.ok) {
				if (pwStep1) pwStep1.hidden = true;
				if (pwStep2) pwStep2.hidden = false;
			} else {
				pwMostrarError(data.message || 'Error al cambiar la contraseña');
			}
		} catch (err) {
			pwMostrarError('Error de conexión. Intenta nuevamente.');
		} finally {
			btnGuardarPw.disabled = false;
			btnGuardarPw.textContent = 'Guardar contraseña';
		}
	});

});
