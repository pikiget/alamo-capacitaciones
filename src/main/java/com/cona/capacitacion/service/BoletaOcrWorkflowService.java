package com.cona.capacitacion.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.cona.capacitacion.model.BoletaDato;
import com.cona.capacitacion.model.Documento;
import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.model.TipoDocumento;
import com.cona.capacitacion.repository.IBoletaDatoRepository;
import com.cona.capacitacion.repository.IDocumentoRepository;
import com.cona.capacitacion.repository.IPersonaRepository;
import com.cona.capacitacion.repository.ITipoDocumentoRepository;
import com.cona.capacitacion.service.RucConsultaService.RucApiResp;

import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BoletaOcrWorkflowService {

	private final OcrClientService ocr;
	private final DocumentoService documentoService;

	private final IPersonaRepository personaRepo;
	private final ITipoDocumentoRepository tipoDocumentoRepo;
	private final IDocumentoRepository documentoRepo;
	private final RucConsultaService rucConsultaService;

	// NUEVO:
	private final IBoletaDatoRepository boletaDatoRepo; // <-- tu repo para tb_boleta_dato

	@Transactional
	public Map<String, Object> uploadBoletaConOcr(MultipartFile file, Integer adminId) throws IOException {

		String originalFilename = file.getOriginalFilename();

		// 1) Resolver DNI primero sin OCR
		String effectiveDni = null;
		String dniFuente = null;

		String fromFolder = extractDniFromParentFolder(originalFilename);
		if (fromFolder != null) {
			effectiveDni = fromFolder;
			dniFuente = "NOMBRE_CARPETA";
		}

		if (effectiveDni == null) {
			String fromFile = extractDniFromSegment(fileNameWithoutExt(originalFilename));
			if (fromFile != null) {
				effectiveDni = fromFile;
				dniFuente = "NOMBRE_ARCHIVO";
			}
		}

		// 2) OCR seguro
		Map<String, Object> ocrRes = null;
		OcrBoletaData data = null;
		String ocrError = null;

		try {
			ocrRes = ocr.analyze(file);
			data = OcrBoletaData.from(ocrRes);

			if (effectiveDni == null && data != null && data.dni != null && data.dni.matches("\\d{8}")) {
				effectiveDni = data.dni;
				dniFuente = "OCR";
			}
		} catch (Exception e) {
			ocrError = e.getMessage();
		}

		// 3) Si no hubo DNI por ningún lado, recién error
		if (effectiveDni == null) {
			throw new IllegalArgumentException(
				"No se encontró un DNI válido ni en carpeta, ni en nombre de archivo, ni por OCR."
			);
		}

		final String dniBuscar = effectiveDni;
		final String fuenteFinal = dniFuente;

		Persona persona = personaRepo.findByDni(dniBuscar)
			.orElseThrow(() -> new IllegalArgumentException(
				"No existe persona en BD con DNI: " + dniBuscar +
				("OCR".equals(fuenteFinal) ? "" : " (detectado desde " + fuenteFinal + ")")
			));

		boolean esBoleta = esBoleta(data);

		TipoDocumento tipo;

		if (esBoleta) {
			tipo = tipoDocumentoRepo.findByDescripcion("BOLETA DE PAGO")
					.orElseThrow(() -> new IllegalStateException("No existe tipo BOLETA"));
		} else {
			// 🔥 TODO lo demás entra como DNI provisional
			tipo = tipoDocumentoRepo.findById(4) // DNI
					.orElseThrow(() -> new IllegalStateException("No existe tipo DNI"));
		}
		
		// 4) Preparar datos base OCR
		String ruc = data != null ? cleanRuc(data.ruc) : null;
		LocalDate fechaBoleta = data != null ? parseDateSafe(data.boletaFecha) : null;
		LocalDate periodoInicio = data != null ? parseDateSafe(data.boletaPeriodoInicio) : null;
		LocalDate periodoFin = data != null ? parseDateSafe(data.boletaPeriodoFin) : null;

		if (periodoInicio != null && periodoFin != null && periodoInicio.isAfter(periodoFin)) {
			throw new IllegalArgumentException("Periodo inválido: la fecha de inicio no puede ser mayor que la fecha fin.");
		}

		if (esBoleta && ruc != null && fechaBoleta != null) {
			long dup = boletaDatoRepo.countDuplicado(persona.getIdPersona(), ruc, fechaBoleta);
			if (dup > 0) {
				throw new IllegalArgumentException("Boleta duplicada: ya existe una boleta registrada para ese RUC y fecha.");
			}
		}

		DocumentoService.StoredFile stored = null;
		java.nio.file.Path absStored = null;

		try {
			// 5) Guardar archivo físico
			stored = documentoService.storeDocumento(file, persona, tipo);
			absStored = documentoService.resolveFromRelative(stored.relativePath());

			// 6) Crear tb_documento
			Documento doc = new Documento();
			doc.setPersona(persona);
			doc.setTipoDocumento(tipo);
			doc.setArchivoPath(stored.relativePath());
			doc.setEstadoRevision("SUBIDO");
			doc.setObservacion(null);
			doc.setFechaVencimiento(null);
			doc.setUserCreate(adminId);
			doc.setDateCreate(java.time.LocalDateTime.now());
			documentoRepo.save(doc);

			// 7) Preparar datos de empresa (OCR + enriquecimiento RUC)
			String empresaNombre = data != null ? trimOrNull(data.empresaNombre) : null;
			String empresaDireccion = data != null ? trimOrNull(data.empresaDireccion) : null;

			String empresaNombreComercial = null;
			String empresaEstado = null;
			String empresaCondicion = null;
			String empresaDepartamento = null;
			String empresaProvincia = null;
			String empresaDistrito = null;
			String empresaUbigeo = null;

			String observacionExtra = null;
			boolean enriquecido = false;

			if (ruc != null) {
				try {
					RucConsultaService.RucApiResp rucInfo = rucConsultaService.consultarRuc(ruc);

					if (empresaNombre == null && trimOrNull(rucInfo.razonSocial()) != null) {
						empresaNombre = trimOrNull(rucInfo.razonSocial());
						enriquecido = true;
					}

					if (empresaDireccion == null && trimOrNull(rucInfo.direccion()) != null) {
						empresaDireccion = trimOrNull(rucInfo.direccion());
						enriquecido = true;
					}

					empresaNombreComercial = trimOrNull(rucInfo.nombreComercial());
					empresaEstado = trimOrNull(rucInfo.estado());
					empresaCondicion = trimOrNull(rucInfo.condicion());
					empresaDepartamento = trimOrNull(rucInfo.departamento());
					empresaProvincia = trimOrNull(rucInfo.provincia());
					empresaDistrito = trimOrNull(rucInfo.distrito());
					empresaUbigeo = trimOrNull(rucInfo.ubigeo());

					if (empresaNombreComercial != null || empresaEstado != null || empresaCondicion != null
							|| empresaDepartamento != null || empresaProvincia != null || empresaDistrito != null || empresaUbigeo != null) {
						enriquecido = true;
					}

					if (enriquecido) {
						observacionExtra = "Datos de empresa enriquecidos por API RUC.";
					}
				} catch (Exception ignored) {
					// No se interrumpe la carga OCR por falla de la API externa
				}
			}
			
			// 8) Crear tb_boleta_dato
			BoletaDato bd = null;
			
			if (esBoleta) {
				bd = new BoletaDato();
				
				bd.setDocumento(doc); // @MapsId -> id_documento desde doc
				bd.setOrigenCarga(BoletaDato.OrigenCarga.IA);
				bd.setUserCreate(adminId);
				bd.setDateCreate(java.time.LocalDateTime.now());

				bd.setEmpresaRuc(ruc);
				bd.setEmpresaNombre(empresaNombre);
				bd.setEmpresaNombreComercial(empresaNombreComercial);
				bd.setEmpresaDireccion(empresaDireccion);
				bd.setEmpresaEstado(empresaEstado);
				bd.setEmpresaCondicion(empresaCondicion);
				bd.setEmpresaDepartamento(empresaDepartamento);
				bd.setEmpresaProvincia(empresaProvincia);
				bd.setEmpresaDistrito(empresaDistrito);
				bd.setEmpresaUbigeo(empresaUbigeo);

				bd.setBoletaFecha(fechaBoleta);
				bd.setBoletaPeriodoInicio(periodoInicio);
				bd.setBoletaPeriodoFin(periodoFin);

				bd.setTrabajadorCargo(data != null ? normalizeCargo(data.trabajadorCargo) : null);
				bd.setMontoAporteCona(data != null ? parseMoneySafe(data.montoAporteCona) : null);

				bd.setIaConfianza((data != null && data.iaConfianza != null)
						? new BigDecimal(String.valueOf(data.iaConfianza)).setScale(2, RoundingMode.HALF_UP) : null);
				
				bd.setRawText(data != null ? data.rawJson : null);
				bd.setObservacion(observacionExtra);

				// 9 Calcular estado_datos al final, con datos ya enriquecidos
				boolean completo = (bd.getEmpresaRuc() != null && bd.getEmpresaRuc().length() == 11 && bd.getBoletaFecha() != null);

				bd.setEstadoDatos(completo ? BoletaDato.EstadoDatos.COMPLETO : BoletaDato.EstadoDatos.INCOMPLETO);

				boletaDatoRepo.save(bd);
			}
			
			// 10) Respuesta final
			var result = new java.util.LinkedHashMap<String, Object>();
			result.put("ok", true);
			result.put("idDocumento", doc.getIdDocumento());
			result.put("idPersona", persona.getIdPersona());
			result.put("dni", persona.getDni());
			result.put("dniFuente", dniFuente);
			result.put("estadoDatos", esBoleta ? bd.getEstadoDatos().name() : "NO_APLICA");
			result.put("path", stored.relativePath());
			result.put("ocr", ocrRes);

			
			List<String> advertencias = new ArrayList<>();

			if (!"OCR".equals(dniFuente)) {
				advertencias.add(
					"El DNI usado para validar el documento fue tomado del " +
					("NOMBRE_ARCHIVO".equals(dniFuente) ? "nombre del archivo" : "nombre de la carpeta") +
					"."
				);
			}

			if (observacionExtra != null) {
				result.put("observacion", observacionExtra);
			}

			if (ocrError != null) {
				advertencias.add(
					"El OCR falló, pero el documento fue registrado usando el DNI detectado desde " + dniFuente + "."
				);
			}
			
			if (!advertencias.isEmpty()) {
				result.put("advertencias", advertencias);
				result.put("advertencia", String.join(" | ", advertencias));
			}
			
			result.put("ocrError", ocrError);
			result.put("ocrDisponible", data != null);
			
			return result;

		} catch (Exception e) {
			if (absStored != null) {
				try {
					java.nio.file.Files.deleteIfExists(absStored);
				} catch (Exception ignored) {
				}
			}
			throw e;
		}
	}
	
	private boolean esBoleta(OcrBoletaData data) {
		return data != null && (data.ruc != null || data.boletaFecha != null);
	}
	
	// helpers
	private static String trimOrNull(String s) {
		if (s == null)
			return null;
		String t = s.trim();
		return t.isBlank() ? null : t;
	}

	private static String cleanRuc(String ruc) {
		if (ruc == null)
			return null;
		String x = ruc.replaceAll("\\D", "");
		return x.length() == 11 ? x : null;
	}

	private static java.time.LocalDate parseDateSafe(String s) {
		if (s == null || s.isBlank())
			return null;
		String t = s.trim();
		// soporta "yyyy-MM-dd" y "dd/MM/yyyy"
		try {
			return java.time.LocalDate.parse(t);
		} catch (Exception ignored) {
		}
		try {
			var f = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
			return java.time.LocalDate.parse(t, f);
		} catch (Exception ignored) {
		}
		return null;
	}

	private static java.math.BigDecimal parseMoneySafe(String s) {
		if (s == null || s.isBlank())
			return null;
		try {
			String t = s.replaceAll("[^0-9.,]", "").replace(",", ".");
			return new java.math.BigDecimal(t);
		} catch (Exception e) {
			return null;
		}
	}

	// ── Helpers: extracción de DNI desde nombre de archivo / carpeta ─────────

	/**
	 * Busca el primer número de exactamente 8 dígitos en {@code segment}
	 * que NO forme parte de un número más largo (ni precedido ni seguido de otro dígito).
	 * Retorna {@code null} si no se encuentra ninguno.
	 */
	private static String extractDniFromSegment(String segment) {
		if (segment == null || segment.isBlank()) return null;
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{8})").matcher(segment);
		while (m.find()) {
			int start = m.start();
			int end   = m.end();
			boolean prevDigit = start > 0 && Character.isDigit(segment.charAt(start - 1));
			boolean nextDigit = end < segment.length() && Character.isDigit(segment.charAt(end));
			if (!prevDigit && !nextDigit) return m.group(1);
		}
		return null;
	}

	/**
	 * Devuelve el nombre del archivo sin extensión a partir del nombre original
	 * de un {@link org.springframework.web.multipart.MultipartFile}.
	 * Soporta separadores {@code /} y {@code \}.
	 */
	private static String fileNameWithoutExt(String originalFilename) {
		if (originalFilename == null || originalFilename.isBlank()) return null;
		String normalized = originalFilename.replace('\\', '/');
		int lastSlash = normalized.lastIndexOf('/');
		String name = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
		int dot = name.lastIndexOf('.');
		return dot > 0 ? name.substring(0, dot) : name;
	}

	/**
	 * Extrae un DNI de 8 dígitos del segmento de carpeta más cercano al archivo
	 * dentro del path original.
	 * <p>
	 * Ejemplos:
	 * <ul>
	 * <li>{@code "12345678/boleta_marzo.pdf"} → {@code "12345678"}</li>
	 * <li>{@code "documentos/12345678/boleta.pdf"} → {@code "12345678"}</li>
	 * </ul>
	 * Retorna {@code null} si no hay carpeta padre o no contiene 8 dígitos válidos.
	 */
	private static String extractDniFromParentFolder(String originalFilename) {
		if (originalFilename == null || originalFilename.isBlank())
			return null;
		String normalized = originalFilename.replace('\\', '/');
		int lastSlash = normalized.lastIndexOf('/');
		if (lastSlash <= 0)
			return null; // sin carpeta padre
		String pathWithoutFile = normalized.substring(0, lastSlash);
		int prevSlash = pathWithoutFile.lastIndexOf('/');
		String folderName = prevSlash >= 0 ? pathWithoutFile.substring(prevSlash + 1) : pathWithoutFile;
		return extractDniFromSegment(folderName);
	}

	private static final Set<String> CARGOS_VALIDOS = Set.of("CAPATAZ", "MAESTRO", "OFICIAL", "OPERARIO", "PEÓN");

	private static String normalizeCargo(String cargo) {
		String val = trimOrNull(cargo);
		if (val == null)
			return null;

		val = val.toUpperCase();

		// normalización opcional básica
		if ("PEON".equals(val))
			val = "PEÓN";

		return CARGOS_VALIDOS.contains(val) ? val : null;
	}

	static class OcrBoletaData {
		String dni;
		String ruc;
		String empresaNombre;
		String empresaDireccion;
		String boletaFecha;
		String boletaPeriodoInicio;
		String boletaPeriodoFin;
		String trabajadorCargo;
		String montoAporteCona;
		Double iaConfianza;
		String rawJson;

		static OcrBoletaData from(Map<String, Object> m) {
			OcrBoletaData d = new OcrBoletaData();
			d.rawJson = safeJson(m);

			d.dni = pickStr(m, "dni", "documento", "documento_detectado");
			d.ruc = pickStr(m, "ruc", "empresa_ruc");
			d.empresaNombre = pickStr(m, "empresa", "empresa_nombre", "razon_social");
			d.empresaDireccion = pickStr(m, "empresa_direccion", "direccion_empresa", "direccion");

			d.boletaFecha = pickStr(m, "fecha", "boleta_fecha", "fecha_boleta");

			// Nuevos campos
			d.boletaPeriodoInicio = pickStr(m, "boleta_periodo_inicio", "periodo_inicio", "fecha_inicio", "periodo_desde");

			d.boletaPeriodoFin = pickStr(m, "boleta_periodo_fin", "periodo_fin", "fecha_fin", "periodo_hasta");

			d.trabajadorCargo = pickStr(m, "cargo", "trabajador_cargo");
			d.montoAporteCona = pickStr(m, "monto_aporte_cona", "aporte_cona", "monto_aporte");

			d.iaConfianza = pickDouble(m, "ia_confianza", "confidence", "confianza");

			if (d.dni != null)
				d.dni = d.dni.replaceAll("\\D", "");
			return d;
		}

		static String pickStr(Map<String, Object> m, String... keys) {
			for (String k : keys) {
				Object v = m.get(k);
				if (v != null) {
					String s = String.valueOf(v).trim();
					if (!s.isBlank() && !"NO_ENCONTRADO".equalsIgnoreCase(s) && !"NO_ENCONTRADA".equalsIgnoreCase(s)) {
						return s;
					}
				}
			}
			return null;
		}

		static Double pickDouble(Map<String, Object> m, String... keys) {
			for (String k : keys) {
				Object v = m.get(k);
				if (v == null)
					continue;
				try {
					return Double.valueOf(String.valueOf(v));
				} catch (Exception ignored) {
				}
			}
			return null;
		}

		static String safeJson(Map<String, Object> m) {
			try {
				return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(m);
			} catch (Exception e) {
				return "{}";
			}
		}
	}
}
