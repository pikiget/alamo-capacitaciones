(function initCertificacion() {

	const dropZone = document.getElementById("certDropZone");
	const fileInput = document.getElementById("certFileInput");
	const fileInfo = document.getElementById("certFileInfo");
	const fileName = document.getElementById("certFileName");
	const btnCargar = document.getElementById("btnCargarCert");
	const progress = document.getElementById("certProgress");
	const resultado = document.getElementById("certResultado");

	const dniIndividual = document.getElementById("certDniIndividual");
	const fileIndividual = document.getElementById("certFileIndividual");
	
	
	const btnIndividual = document.getElementById("btnCargarCertIndividual");
	const progressIndividual = document.getElementById("certProgressIndividual");
	const resultadoIndividual = document.getElementById("certResultadoIndividual");

	const campaniaMasiva = document.getElementById("certCampaniaMasiva");
	
	const campaniaIndividual = document.getElementById("certCampaniaIndividual");
	

	if (!dropZone) return;

	let archivoSeleccionado = null;

	cargarCampanias();

	async function cargarCampanias() {
		try {
			const resp = await fetch("/api/certificacion/campanias");
			if (!resp.ok) throw new Error("No se pudieron cargar las campañas.");

			const data = await resp.json();
			pintarCampanias(campaniaMasiva, data);
			pintarCampanias(campaniaIndividual, data);
		} catch (err) {
			console.error("Error cargando campañas:", err);
		}
	}

	function pintarCampanias(select, items) {
		if (!select) return;

		select.innerHTML = `<option value="">Seleccione una campaña</option>`;
		(items || []).forEach(item => {
			const option = document.createElement("option");
			option.value = item.id;
			option.textContent = item.nombre;
			select.appendChild(option);
		});
	}

	// =========================
	// CARGA MASIVA
	// =========================
	dropZone.addEventListener("click", () => fileInput.click());

	dropZone.addEventListener("dragover", e => {
		e.preventDefault();
		dropZone.style.borderColor = "#f0ad00";
		dropZone.style.background = "rgba(255,193,7,0.05)";
	});

	dropZone.addEventListener("dragleave", () => {
		dropZone.style.borderColor = "#ccc";
		dropZone.style.background = "";
	});

	dropZone.addEventListener("drop", e => {
		e.preventDefault();
		dropZone.style.borderColor = "#ccc";
		dropZone.style.background = "";
		const file = e.dataTransfer.files[0];
		if (file) setFile(file);
	});

	fileInput.addEventListener("change", () => {
		if (fileInput.files[0]) setFile(fileInput.files[0]);
	});

	function setFile(file) {
		const fname = file.name.toLowerCase();
		if (!fname.endsWith(".zip") && !fname.endsWith(".rar")) {
			alert("Solo se permiten archivos ZIP o RAR.");
			return;
		}

		archivoSeleccionado = file;
		fileName.textContent = `${file.name} (${(file.size / 1024 / 1024).toFixed(2)} MB)`;
		fileInfo.classList.remove("d-none");
		btnCargar.removeAttribute("disabled");
		resultado.classList.add("d-none");
	}

	btnCargar.addEventListener("click", async () => {
		if (!archivoSeleccionado) return;

		const idCampania = campaniaMasiva?.value;
		if (!idCampania) {
			alert("Seleccione una campaña.");
			return;
		}
		
		btnCargar.setAttribute("disabled", true);
		progress.classList.remove("d-none");
		resultado.classList.add("d-none");

		const formData = new FormData();
		formData.append("archivo", archivoSeleccionado);
		formData.append("idCampania", idCampania);

		try {
			const resp = await fetch("/api/certificacion/cargar-zip", {
				method: "POST",
				body: formData
			});

			const data = await resp.json();

			if (!resp.ok) {
				alert("Error: " + (data.error || "Error desconocido"));
				return;
			}

			mostrarResultadoMasivo(data);

		} catch (err) {
			alert("Error de conexión: " + err.message);
		} finally {
			progress.classList.add("d-none");
			btnCargar.removeAttribute("disabled");
		}
	});

	function mostrarResultadoMasivo(data) {
		document.getElementById("certTotalNum").textContent = data.totalArchivos ?? 0;
		document.getElementById("certOkNum").textContent = data.guardados ?? 0;
		document.getElementById("certErrNum").textContent = data.errores ?? 0;
		document.getElementById("certLoteId").textContent = data.idLote ?? "-";

		resultado.classList.remove("d-none");

		const tablaErrores = document.getElementById("certTablaErrores");
		const alertOk = document.getElementById("certAlertOk");
		const tbody = document.getElementById("certErrorBody");

		tbody.innerHTML = "";

		if (data.errores > 0 && data.detalleErrores?.length) {
			tablaErrores.classList.remove("d-none");
			alertOk.classList.add("d-none");

			data.detalleErrores.forEach(e => {
				const tr = document.createElement("tr");
				tr.innerHTML = `
                    <td>${e.bloque || "-"}</td>
                    <td><code>${e.dni || "-"}</code></td>
                    <td class="text-truncate" style="max-width:200px;">${e.archivo || ""}</td>
                    <td><span class="badge bg-danger">${e.estado || "ERROR"}</span></td>
                    <td class="text-muted small">${e.motivo || ""}</td>
                `;
				tbody.appendChild(tr);
			});

			document.getElementById("btnExportCertErr").onclick = () => exportarCSV(data.detalleErrores, data.idLote);

		} else {
			tablaErrores.classList.add("d-none");
			alertOk.classList.remove("d-none");
		}
	}

	function exportarCSV(errores, lote) {
		const header = "Bloque,DNI,Archivo,Estado,Motivo\n";
		const rows = errores.map(e =>
			`"${e.bloque || ""}","${e.dni || ""}","${e.archivo || ""}","${e.estado || ""}","${(e.motivo || "").replace(/"/g, "'")}"`
		).join("\n");

		const blob = new Blob([header + rows], { type: "text/csv;charset=utf-8;" });
		const url = URL.createObjectURL(blob);
		const a = document.createElement("a");
		a.href = url;
		a.download = "errores_cert_" + lote + ".csv";
		a.click();
		URL.revokeObjectURL(url);
	}

	// =========================
	// CARGA INDIVIDUAL
	// =========================
	dniIndividual?.addEventListener("input", () => {
		dniIndividual.value = dniIndividual.value.replace(/\D/g, "").slice(0, 8);
	});

	btnIndividual?.addEventListener("click", async () => {
		const dni = (dniIndividual?.value || "").trim();
		const file = fileIndividual?.files?.[0];

		const idCampania = (campaniaIndividual?.value || "").trim();
		if (!idCampania) {
			alert("Seleccione una campaña.");
			return;
		}
		
		if (!/^\d{8}$/.test(dni)) {
			alert("Ingrese un DNI válido de 8 dígitos.");
			return;
		}

		if (!file) {
			alert("Seleccione un archivo PDF.");
			return;
		}

		const fname = file.name.toLowerCase();
		if (!fname.endsWith(".pdf")) {
			alert("Solo se permite un archivo PDF.");
			return;
		}

		btnIndividual.setAttribute("disabled", true);
		progressIndividual.classList.remove("d-none");
		resultadoIndividual.classList.add("d-none");
		resultadoIndividual.innerHTML = "";

		const formData = new FormData();
		formData.append("dni", dni);
		formData.append("archivo", file);
		formData.append("idCampania", idCampania);
		
		try {
			const resp = await fetch("/api/certificacion/cargar-individual", {
				method: "POST",
				body: formData
			});

			const data = await resp.json();

			if (!resp.ok) {
				resultadoIndividual.className = "mt-3 alert alert-danger";
				resultadoIndividual.innerHTML = `<i class="bi bi-x-circle me-1"></i>${data.error || "Error procesando carga individual."}`;
				resultadoIndividual.classList.remove("d-none");
				return;
			}

			resultadoIndividual.className = "mt-3 alert alert-success";
			resultadoIndividual.innerHTML = `
                <i class="bi bi-check-circle me-1"></i>
                Certificado cargado correctamente para el DNI <strong>${data.dni}</strong>.
                <br>
                <span class="small text-muted">Archivo: ${data.archivo}</span>
            `;
			resultadoIndividual.classList.remove("d-none");

			dniIndividual.value = "";
			fileIndividual.value = "";

		} catch (err) {
			resultadoIndividual.className = "mt-3 alert alert-danger";
			resultadoIndividual.innerHTML = `<i class="bi bi-x-circle me-1"></i>Error de conexión: ${err.message}`;
			resultadoIndividual.classList.remove("d-none");
		} finally {
			progressIndividual.classList.add("d-none");
			btnIndividual.removeAttribute("disabled");
		}
	});

})();