// ── Abre el modal de inscripción para un curso ──────────────────────────────
function openInscripcion(cursoId, cursoNombre) {
	const contenedor = document.getElementById("contenedor-cursos");
	const campaniaId = contenedor?.dataset.campaniaId || "";
	const campaniaCode = contenedor?.dataset.campaniaCode || "—";

	document.getElementById("miModalCursoNombre").textContent = cursoNombre;
	document.getElementById("miModalCampania").textContent = campaniaCode;
	document.getElementById("miModalCampaniaId").value = campaniaId;
	document.getElementById("miModalForm").action = `/curso/${cursoId}/inscripcion/confirmar`;

	miResetForm();

	const modalEl = document.getElementById("modalInscripcion");
	const modal = bootstrap.Modal.getOrCreateInstance(modalEl);
	modal.show();
}

// ── Resetea el formulario del modal ─────────────────────────────────────────
function miResetForm() {
	document.querySelectorAll(".mi-opt-card").forEach(c => c.classList.remove("selected"));
	document.querySelectorAll("#miModalForm input[type='radio']").forEach(r => r.checked = false);

	const chkConducta = document.getElementById("miChkConducta");
	if (chkConducta) chkConducta.checked = false;

	const btn = document.getElementById("miBtnConfirm");
	if (btn) {
		btn.disabled = true;
		btn.textContent = "Confirmar inscripción";
	}

	miSyncBtn();
}

// ── Sincroniza el estado del botón "Confirmar" ──────────────────────────────
function miSyncBtn() {
	const chkC = document.getElementById("miChkConducta");
	const btn = document.getElementById("miBtnConfirm");
	if (!btn) return;

	const allOk =
		!!chkC?.checked &&
		!!document.querySelector("#miModalForm input[name='declaraAportante']:checked");

	btn.disabled = !allOk;
}

// ── Selección de aportante ──────────────────────────────────────────────────
function miSelectOpt(labelEl, key) {
	document.querySelectorAll(".mi-opt-card").forEach(c => c.classList.remove("selected"));
	labelEl.classList.add("selected");

	const radio = labelEl.querySelector("input[type='radio']");
	if (radio) {
		radio.checked = true;
		radio.dispatchEvent(new Event("change", { bubbles: true }));
	}

	miSyncBtn();
}

// ── DOM Ready ───────────────────────────────────────────────────────────────
document.addEventListener("DOMContentLoaded", () => {
	const chkConducta = document.getElementById("miChkConducta");
	const formModal = document.getElementById("miModalForm");
	const modalEl = document.getElementById("modalInscripcion");
	const contenedor = document.getElementById("contenedor-cursos");

	chkConducta?.addEventListener("change", miSyncBtn);

	document.querySelectorAll("#miModalForm input[name='declaraAportante']").forEach(radio => {
		radio.addEventListener("change", () => {
			document.querySelectorAll(".mi-opt-card").forEach(c => c.classList.remove("selected"));
			radio.closest(".mi-opt-card")?.classList.add("selected");
			miSyncBtn();
		});
	});

	formModal?.addEventListener("submit", () => {
		const btn = document.getElementById("miBtnConfirm");
		if (btn) {
			btn.disabled = true;
			btn.textContent = "Confirmando...";
		}
	});

	modalEl?.addEventListener("hidden.bs.modal", () => {
		miResetForm();
	});

	// Delegación de eventos: se registra una sola vez
	contenedor?.addEventListener("click", (e) => {
		const btn = e.target.closest("button[data-curso-id]");
		if (!btn) return;

		const cursoId = btn.dataset.cursoId;
		const cursoNombre = btn.dataset.cursoNombre || "Curso";

		openInscripcion(cursoId, cursoNombre);
	});

	const idCampania = contenedor ? parseInt(contenedor.dataset.campaniaId, 10) || 0 : 0;
	cargarCursos(idCampania);
});

// ── Render de tarjetas de cursos ────────────────────────────────────────────
async function cargarCursos(idCampania = 0) {
	const contenedor = document.getElementById("contenedor-cursos");
	if (!contenedor) return;

	contenedor.innerHTML = `
		<div class="d-flex justify-content-center align-items-center courses-loader-wrapper">
			<div class="spinner-border" role="status">
				<span class="visually-hidden">Cargando...</span>
			</div>
		</div>
	`;

	try {
		const res = await fetch(`/api/cursos/listar?idCampania=${idCampania}`);
		if (!res.ok) throw new Error(`Error HTTP: ${res.status}`);

		const data = await res.json();

		if (!Array.isArray(data) || data.length === 0) {
			contenedor.innerHTML = `
				<div class="text-center py-5">
					<h5 class="text-muted mb-2">No hay capacitaciones disponibles en este momento.</h5>
					<p class="text-secondary small">
						Vuelve a revisar pronto, estamos preparando nuevos contenidos para ti.
					</p>
				</div>
			`;
			return;
		}

		contenedor.innerHTML = "";

		data.forEach((curso, i) => {
			const id = curso.idCurso || 0;
			const nombre = curso.nombreCurso || "Curso";
			const imgSrc = `/img/${id}.png`;
			const nombreSafe = nombre.replace(/"/g, "&quot;");

			const card = document.createElement("div");
			card.className = "col-xl-3 col-lg-4 col-md-6 col-sm-6 fade-in";
			card.style.animationDelay = `${i * 0.08}s`;

			card.innerHTML = `
				<article class="course-card h-100">
					<div class="course-card__image-wrapper">
						<img src="${imgSrc}"
							 alt="Imagen del curso ${nombreSafe}"
							 class="course-card__image"
							 onerror="this.onerror=null;this.src='/img/curso-default.png';">
					</div>
					<div class="course-card__body">
						<h5 class="course-card__title">${nombre}</h5>
						<div class="course-card__footer">
							<span class="course-badge">Capacitación</span>
							<button class="btn btn-accent w-100 mt-2"
									type="button"
									data-curso-id="${id}"
									data-curso-nombre="${nombreSafe}">
								Inscribirme
							</button>
						</div>
					</div>
				</article>
			`;

			contenedor.appendChild(card);
		});

	} catch (error) {
		console.error("Error al cargar cursos:", error);
		contenedor.innerHTML = `
			<div class="alert alert-danger text-center mt-4" role="alert">
				<strong>¡Ups!</strong> No se pudieron cargar las capacitaciones. <br>
				<span class="small text-muted">Verifica tu conexión o el servidor API.</span>
			</div>
		`;
	}
}