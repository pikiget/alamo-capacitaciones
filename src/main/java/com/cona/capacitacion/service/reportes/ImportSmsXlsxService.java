package com.cona.capacitacion.service.reportes;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.dao.DuplicateKeyException;

@Service
@RequiredArgsConstructor
public class ImportSmsXlsxService {

	private final JdbcTemplate jdbc;

	// ✅ reglas fijas
	private static final int YEAR_FIXED = 2026;

	public Map<String, Object> importar(MultipartFile file, boolean dryRun) {
		if (file == null || file.isEmpty()) {
			throw new IllegalArgumentException("Archivo XLSX vacío");
		}

		int totalFilas = 0, insertados = 0, omitidos = 0, duplicados = 0, errores = 0;

		List<Map<String, Object>> detalleErrores = new ArrayList<>();

		try (InputStream in = file.getInputStream(); Workbook wb = WorkbookFactory.create(in)) {

			Sheet sh = wb.getNumberOfSheets() > 0 ? wb.getSheetAt(0) : null;
			if (sh == null)
				throw new IllegalArgumentException("El XLSX no tiene hojas");

			// 1) Mapear cabeceras
			Row header = sh.getRow(sh.getFirstRowNum());
			if (header == null)
				throw new IllegalArgumentException("Falta fila de encabezados");

			Map<String, Integer> col = mapHeaders(header);

			// columnas mínimas
			requireCol(col, "dni");
			requireCol(col, "telefono");
			requireCol(col, "fecha");
			requireCol(col, "mensaje_enviado");
			requireCol(col, "canal");

			// 2) Recorrer filas
			int firstDataRow = header.getRowNum() + 1;
			int last = sh.getLastRowNum();

			for (int r = firstDataRow; r <= last; r++) {
				Row row = sh.getRow(r);
				if (row == null)
					continue;

				totalFilas++;

				try {
					String dni = getCellString(row, col.get("dni"));
					String telefono = getCellString(row, col.get("telefono"));
					String canal = getCellString(row, col.get("canal"));
					String enviado = getCellString(row, col.get("mensaje_enviado"));

					// limpiar
					dni = norm(dni);
					telefono = norm(telefono);
					canal = norm(canal).toUpperCase(Locale.ROOT);
					enviado = norm(enviado).toUpperCase(Locale.ROOT);

					// ✅ Solo SMS y solo SI
					if (!"SMS".equals(canal)) {
						omitidos++;
						continue;
					}
					if (!"SI".equals(enviado)) {
						omitidos++;
						continue;
					}

					// ✅ Normalizar DNI: completar con ceros si faltan dígitos
					dni = normalizeDni8(dni);

					if (dni == null) {
					    errores++;
					    detalleErrores.add(err(r, "", "DNI inválido (se esperaba 8 dígitos)"));
					    continue;
					}

					Integer idPersona = findIdPersonaByDni(dni);
					if (idPersona == null) {
						// no existe persona -> omitimos, pero lo registramos
						omitidos++;
						detalleErrores.add(err(r, dni, "Persona no existe en BD"));
						continue;
					}

					String msisdn = normalizeMsisdn51(telefono);
					if (msisdn == null) {
						errores++;
						detalleErrores.add(err(r, dni, "Teléfono inválido para MSISDN 51XXXXXXXXX"));
						continue;
					}

					LocalDateTime fechaEnvio = parseFechaEnvio(row, col.get("fecha"));
					if (fechaEnvio == null) {
						errores++;
						detalleErrores.add(err(r, dni, "Fecha inválida (esperado dd/MM o fecha Excel)"));
						continue;
					}

					// mensaje: si no hay columna mensaje aún, puedes fijar uno
					// (en tu excel real no se ve mensaje como columna, así que:
					String message = "SMS importado (histórico)";

					// hash dedupe
					String hash = sha256(dni + "|SMS|" + msisdn + "|" + fechaEnvio.toLocalDate() + "|" + message);

					if (!dryRun) {
						try {
							jdbc.update(
									"""
											INSERT INTO tb_sms_outbox
											  (contexto, id_persona, msisdn, message, provider, estado, intentos, date_envio, import_hash)
											VALUES
											  ('CAMPANIA_POLITICA', ?, ?, ?, 'LABSMOBILE', 'ENVIADO', 1, ?, ?)
											""",
									idPersona, msisdn, message, Timestamp.valueOf(fechaEnvio), hash);
							insertados++;
						} catch (DuplicateKeyException dup) {
							duplicados++;
						}
					} else {
						// dry run: lo contamos como “insertable”
						insertados++;
					}

				} catch (Exception exRow) {
					errores++;
					detalleErrores.add(err(r, "", "Error fila: " + safeMsg(exRow)));
				}
			}

		} catch (Exception ex) {
			throw new RuntimeException("No se pudo procesar el XLSX: " + safeMsg(ex), ex);
		}

		return Map.of("ok", true, "dryRun", dryRun, "totalFilas", totalFilas, "insertados", insertados, "omitidos",
				omitidos, "duplicados", duplicados, "errores", errores, "detalleErrores", detalleErrores);
	}

	public byte[] generarPlantilla() {
		try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {

			Sheet sh = wb.createSheet("IMPORT_SMS");
			Row h = sh.createRow(0);

			String[] cols = { "nombres", "apellidos", "dni", "telefono", "fecha", "mensaje_enviado", "canal" };
			for (int i = 0; i < cols.length; i++)
				h.createCell(i).setCellValue(cols[i]);

			// ejemplo (fila 2)
			Row ex = sh.createRow(1);
			ex.createCell(0).setCellValue("Juan");
			ex.createCell(1).setCellValue("Pérez");
			ex.createCell(2).setCellValue("12345678");
			ex.createCell(3).setCellValue("987654321");
			ex.createCell(4).setCellValue("21/02");
			ex.createCell(5).setCellValue("SI");
			ex.createCell(6).setCellValue("SMS");

			for (int i = 0; i < cols.length; i++)
				sh.autoSizeColumn(i);

			wb.write(out);
			return out.toByteArray();
		} catch (Exception e) {
			throw new RuntimeException("No se pudo generar plantilla: " + safeMsg(e), e);
		}
	}

	// ================= helpers =================

	private Integer findIdPersonaByDni(String dni) {
		List<Integer> ids = jdbc.query("""
				    SELECT id_persona
				    FROM tb_persona
				    WHERE dni = ?
				    LIMIT 1
				""", (rs, i) -> rs.getInt(1), dni);

		return ids.isEmpty() ? null : ids.get(0);
	}

	private Map<String, Integer> mapHeaders(Row header) {
		Map<String, Integer> m = new HashMap<>();
		for (Cell c : header) {
			String key = norm(getCellRawString(c)).toLowerCase(Locale.ROOT);
			if (!key.isBlank())
				m.put(key, c.getColumnIndex());
		}
		return m;
	}

	private void requireCol(Map<String, Integer> col, String name) {
		if (!col.containsKey(name)) {
			throw new IllegalArgumentException("Falta columna requerida: " + name);
		}
	}

	private String getCellString(Row row, int idx) {
		Cell c = row.getCell(idx);
		return getCellRawString(c);
	}

	private String getCellRawString(Cell c) {
		if (c == null)
			return "";
		return switch (c.getCellType()) {
		case STRING -> c.getStringCellValue();

		case NUMERIC -> {
			if (DateUtil.isCellDateFormatted(c)) {
				yield new DataFormatter().formatCellValue(c);
			} else {
				// evita 1.23E7
				BigDecimal bd = BigDecimal.valueOf(c.getNumericCellValue());
				String plain = bd.toPlainString();
				// si termina en .0, quitarlo
				if (plain.endsWith(".0")) plain = plain.substring(0, plain.length() - 2);
				yield plain;
			}
		}

		case BOOLEAN -> String.valueOf(c.getBooleanCellValue());
		case FORMULA -> new DataFormatter().formatCellValue(c);
		
		default -> "";
		};
	}

	private LocalDateTime parseFechaEnvio(Row row, int idx) {
		Cell c = row.getCell(idx);
		if (c == null)
			return null;

		// Si viene como fecha excel
		if (c.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
			Date d = c.getDateCellValue();
			if (d == null)
				return null;
			LocalDate ld = d.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
			// ✅ forzar año 2026
			ld = LocalDate.of(YEAR_FIXED, ld.getMonthValue(), ld.getDayOfMonth());
			return ld.atStartOfDay();
		}

		// Si viene como dd/MM o dd/MM/yyyy texto
		String s = norm(getCellRawString(c));

		// ✅ acepta: "21/02", "21/02/2026", "21/02/26"
		Matcher mt = Pattern.compile("^(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?$").matcher(s);
		if (!mt.find()) return null;

		int day = Integer.parseInt(mt.group(1));
		int mon = Integer.parseInt(mt.group(2));

		// (opcional) si quieres validar rango básico antes de LocalDate:
		if (mon < 1 || mon > 12 || day < 1 || day > 31) return null;

		// ✅ forzar año 2026 SIEMPRE (aunque venga /2026)
		return LocalDate.of(YEAR_FIXED, mon, day).atStartOfDay();
}

	private String normalizeMsisdn51(String raw) {
		String s = norm(raw);
		if (s.isBlank())
			return null;

		// limpia símbolos
		s = s.replaceAll("[^0-9+]", "");
		if (s.startsWith("+"))
			s = s.substring(1);

		if (s.matches("^51\\d{9}$"))
			return s;
		if (s.matches("^\\d{9}$") && s.startsWith("9"))
			return "51" + s;

		// si viene 11 dígitos y empieza con 51 ok (ya cubierto)
		return null;
	}

	private String sha256(String input) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] b = md.digest((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
			StringBuilder sb = new StringBuilder();
			for (byte x : b)
				sb.append(String.format("%02x", x));
			return sb.toString();
		} catch (Exception e) {
			throw new RuntimeException("No se pudo generar SHA-256", e);
		}
	}

	private Map<String, Object> err(int rowIndex0, String dni, String motivo) {
		// Excel visual = +1 (y además +1 por header)
		return Map.of("fila", rowIndex0 + 1, "dni", dni == null ? "" : dni, "motivo", motivo);
	}

	private String norm(String s) {
		return (s == null) ? "" : s.trim();
	}

	private String safeMsg(Exception e) {
		String m = e.getMessage();
		if (m == null)
			return e.getClass().getSimpleName();
		return m.length() > 200 ? m.substring(0, 200) : m;
	}
	
	private String normalizeDni8(String raw) {
		String s = norm(raw);
		if (s.isBlank()) return null;

		// quedarnos solo con dígitos (por si viene con espacios, comillas, etc.)
		s = s.replaceAll("\\D", "");

		// si excede 8, ya no es DNI estándar
		if (s.length() > 8) return null;

		// ✅ si falta, completar con ceros a la izquierda
		if (s.length() < 8) {
			s = String.format("%08d", Long.parseLong(s.isBlank() ? "0" : s));
		}

		// validación final estricta
		return s.matches("^\\d{8}$") ? s : null;
	}
}