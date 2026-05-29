package com.cona.capacitacion.controller.api.reportes;

import com.cona.capacitacion.dto.correo.EmailAttachment;
import com.cona.capacitacion.model.MensajeEnvio;
import com.cona.capacitacion.service.MensajeEnvioService;
import lombok.Data;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
@RestController
@RequestMapping("/api/admin/reportes")
@RequiredArgsConstructor
public class ReportesController {

	private final JdbcTemplate jdbc;
	private final MensajeEnvioService mensajeEnvioService;

	// ✅ Paginado backend
	// GET /api/admin/reportes/resumen?page=1&size=25
	// Devuelve: { items, page, size, totalRows, totalPages }
	@GetMapping("/resumen")
	public Map<String, Object> resumen(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "25") int size, @RequestParam(required = false) String q,
			@RequestParam(required = false) String envio, @RequestParam(required = false) String canal) {
		
		if (page < 1) page = 1;
		if (size < 1) size = 25;
		if (size > 200) size = 200;

		final int pageSize = size;
		final int offset = (page - 1) * pageSize;

		String qNorm = (q == null ? null : q.trim());
		
		String envioNorm = (envio == null ? null : envio.trim().toUpperCase());
		String canalNorm = (canal == null ? "" : canal.trim().toUpperCase());
		
		// WHERE dinámico (simple y seguro)
		String where = " WHERE 1=1 ";
		List<Object> paramsCount = new ArrayList<>();
		List<Object> paramsData = new ArrayList<>();

		if (qNorm != null && !qNorm.isBlank()) {
			where += " AND (p.dni LIKE ? OR CONCAT(COALESCE(p.nombres,''),' ',COALESCE(p.apellidos,'')) LIKE ?) ";
			Object p1 = "%" + qNorm + "%";
			Object p2 = "%" + qNorm + "%";
			paramsCount.add(p1);
			paramsCount.add(p2);
			paramsData.add(p1);
			paramsData.add(p2);
		}

		if (envioNorm != null && !envioNorm.isBlank()) {

		    boolean email = "EMAIL".equals(canalNorm);
		    boolean sms = "SMS".equals(canalNorm);

		    if (email) {
		        if ("NONE".equals(envioNorm)) {
		            where += " AND me.id_mensaje IS NULL ";
		        } else {
		            where += " AND me.estado = ? ";
		            paramsCount.add(envioNorm);
		            paramsData.add(envioNorm);
		        }
		    } else if (sms) {
		        if ("NONE".equals(envioNorm)) {
		            where += " AND so.id_sms IS NULL ";
		        } else {
		            where += " AND so.estado = ? ";
		            paramsCount.add(envioNorm);
		            paramsData.add(envioNorm);
		        }
		    } else {
		        // TODOS (EMAIL o SMS)
		        if ("NONE".equals(envioNorm)) {
		            where += " AND me.id_mensaje IS NULL AND so.id_sms IS NULL ";
		        } else {
		            where += " AND (me.estado = ? OR so.estado = ?) ";
		            paramsCount.add(envioNorm);
		            paramsCount.add(envioNorm);
		            paramsData.add(envioNorm);
		            paramsData.add(envioNorm);
		        }
		    }
		}

		// total rows (con el mismo where)
		String sqlCount = """
				  SELECT COUNT(*)
				  FROM tb_persona p
				  LEFT JOIN tb_usuario u ON u.id_persona = p.id_persona
				  LEFT JOIN tb_mensaje_envio me ON me.id_mensaje = (
				    SELECT m2.id_mensaje
				    FROM tb_mensaje_envio m2
				    WHERE m2.id_usuario = u.id_usuario
				    ORDER BY m2.date_create DESC
				    LIMIT 1
				  )
				  LEFT JOIN tb_sms_outbox so ON so.id_sms = (
				    SELECT s2.id_sms
				    FROM tb_sms_outbox s2
				    WHERE s2.id_persona = p.id_persona
				    ORDER BY s2.date_create DESC
				    LIMIT 1
				  )
				""" + where;

		Long total = jdbc.queryForObject(sqlCount, paramsCount.toArray(), Long.class);
		long totalRows = (total == null ? 0L : total);

		long totalPages = (totalRows == 0L) ? 1L : (long) Math.ceil(totalRows / (double) pageSize);

		String sql = """
				  SELECT
				    p.id_persona AS idReporte,
				    p.dni,
				    COALESCE(p.nombres,'')   AS nombres,
				    COALESCE(p.apellidos,'') AS apellidos,
				    COALESCE(p.telefono,'')  AS detalle,
				    COALESCE(u.correo,'')    AS correo,
				    'USUARIOS'               AS tipo,
				    CASE
				      WHEN UPPER(COALESCE(p.estado_identidad,'')) = 'OK' THEN 'PROCESADO'
				      WHEN UPPER(COALESCE(p.estado_identidad,'')) = 'OBSERVADO' THEN 'OBSERVADO'
				      ELSE 'PENDIENTE'
				    END AS estado,
				    p.date_create AS fecha,

				    me.id_mensaje AS ultimoIdMensaje,
				    me.estado     AS ultimoEstadoEnvio,
				    me.date_envio AS ultimoDateEnvio,
				    me.error      AS ultimoError,
				    me.intentos   AS ultimoIntentos,

				    so.id_sms     AS ultimoSmsId,
				    so.estado     AS ultimoSmsEstado,
				    so.date_envio AS ultimoSmsDateEnvio,
				    so.error      AS ultimoSmsError,
				    so.intentos   AS ultimoSmsIntentos

				  FROM tb_persona p
				  LEFT JOIN tb_usuario u ON u.id_persona = p.id_persona
				  LEFT JOIN tb_mensaje_envio me ON me.id_mensaje = (
				    SELECT m2.id_mensaje
				    FROM tb_mensaje_envio m2
				    WHERE m2.id_usuario = u.id_usuario
				    ORDER BY m2.date_create DESC
				    LIMIT 1
				  )
				  LEFT JOIN tb_sms_outbox so ON so.id_sms = (
				    SELECT s2.id_sms
				    FROM tb_sms_outbox s2
				    WHERE s2.id_persona = p.id_persona
				    ORDER BY s2.date_create DESC
				    LIMIT 1
				  )
				""" + where + """
				  ORDER BY p.id_persona DESC
				  LIMIT ? OFFSET ?
				""";

		paramsData.add(pageSize);
		paramsData.add(offset);

		List<Map<String, Object>> items = jdbc.query(sql, paramsData.toArray(), (rs, i) -> {
			Map<String, Object> m = new HashMap<>();
			
			m.put("idReporte", rs.getLong("idReporte"));
			m.put("dni", rs.getString("dni"));
			m.put("nombres", rs.getString("nombres"));
			m.put("apellidos", rs.getString("apellidos"));
			m.put("detalle", rs.getString("detalle"));
			
			String correo = rs.getString("correo");
			m.put("correo", correo == null ? "" : correo.trim());
			m.put("correoValido", isEmailValid(correo));
			
			m.put("tipo", rs.getString("tipo"));
			m.put("estado", rs.getString("estado"));
			m.put("fecha", rs.getTimestamp("fecha"));

			String ult = rs.getString("ultimoEstadoEnvio");

			// ✅ nuevos
			m.put("ultimoIdMensaje", rs.getObject("ultimoIdMensaje") == null ? null : rs.getLong("ultimoIdMensaje"));
			m.put("ultimoEstadoEnvio", (ult == null || ult.isBlank()) ? "NONE" : ult);
			m.put("ultimoDateEnvio", rs.getTimestamp("ultimoDateEnvio"));
			m.put("ultimoError", rs.getString("ultimoError"));
			m.put("ultimoIntentos", rs.getObject("ultimoIntentos") == null ? 0 : rs.getInt("ultimoIntentos"));
			
			String ultSms = rs.getString("ultimoSmsEstado");
			m.put("ultimoSmsId", rs.getObject("ultimoSmsId") == null ? null : rs.getLong("ultimoSmsId"));
			m.put("ultimoSmsEstado", (ultSms == null || ultSms.isBlank()) ? "NONE" : ultSms);
			m.put("ultimoSmsDateEnvio", rs.getTimestamp("ultimoSmsDateEnvio"));
			m.put("ultimoSmsError", rs.getString("ultimoSmsError"));
			m.put("ultimoSmsIntentos", rs.getObject("ultimoSmsIntentos") == null ? 0 : rs.getInt("ultimoSmsIntentos"));
			
			return m;
		});

		Map<String, Object> resp = new HashMap<>();
		resp.put("items", items);
		resp.put("page", page);
		resp.put("size", pageSize);
		resp.put("totalRows", totalRows);
		resp.put("totalPages", totalPages);
		return resp;
	}

	private boolean isEmailValid(String email) {
		if (email == null) return false;
		String e = email.trim();
		if (e.isEmpty()) return false;
		// simple y efectivo (evita espacios, exige @ y dominio)
		return e.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
	}
	
	@Data
	public static class EnviarMensajeReq {
		private Integer idPersona; // idReporte = id_persona
		private String asunto;
		private String cuerpo;
	}

	// ✅ INSERT en tb_mensaje_envio (primer paso)
	@GetMapping("/mensajes")
	public Map<String, Object> bandeja(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "25") int size, @RequestParam(required = false) String estado, @RequestParam(required = false) String q) {
		
		if (page < 1) page = 1;
		if (size < 1) size = 25;
		if (size > 200) size = 200;

		int offset = (page - 1) * size;
		String estadoNorm = (estado == null ? null : estado.trim().toUpperCase());
		String qNorm = (q == null ? null : q.trim());

		String where = " WHERE 1=1 ";
		List<Object> paramsCount = new ArrayList<>();
		List<Object> paramsData = new ArrayList<>();

		if (estadoNorm != null && !estadoNorm.isBlank()) {
			where += " AND m.estado = ? ";
			paramsCount.add(estadoNorm);
			paramsData.add(estadoNorm);
		}
		if (qNorm != null && !qNorm.isBlank()) {
			where += " AND (m.correo LIKE ? OR COALESCE(m.asunto,'') LIKE ? OR p.dni LIKE ? OR CONCAT(COALESCE(p.nombres,''),' ',COALESCE(p.apellidos,'')) LIKE ?) ";
			for (int k = 0; k < 4; k++) {
				paramsCount.add("%" + qNorm + "%");
				paramsData.add("%" + qNorm + "%");
			}
		}

		Long total = jdbc.queryForObject("""
				  SELECT COUNT(*)
				  FROM tb_mensaje_envio m
				  JOIN tb_usuario u ON u.id_usuario = m.id_usuario
				  JOIN tb_persona p ON p.id_persona = u.id_persona
				""" + where, paramsCount.toArray(), Long.class);

		long totalRows = (total == null ? 0 : total);
		long totalPages = (totalRows == 0) ? 1 : (long) Math.ceil(totalRows / (double) size);

		String sql = """
				  SELECT
				    m.id_mensaje, m.correo, m.asunto, m.estado, m.intentos,
				    m.http_status, m.provider_id, m.error,
				    m.date_create, m.date_envio, m.date_ultimo_intento,
				    p.dni, COALESCE(p.nombres,'') nombres, COALESCE(p.apellidos,'') apellidos
				  FROM tb_mensaje_envio m
				  JOIN tb_usuario u ON u.id_usuario = m.id_usuario
				  JOIN tb_persona p ON p.id_persona = u.id_persona
				""" + where + """
				  ORDER BY m.id_mensaje DESC
				  LIMIT ? OFFSET ?
				""";

		paramsData.add(size);
		paramsData.add(offset);

		List<Map<String, Object>> items = jdbc.query(sql, paramsData.toArray(), (rs, i) -> {
			Map<String, Object> r = new HashMap<>();
			r.put("idMensaje", rs.getLong("id_mensaje"));
			r.put("correo", rs.getString("correo"));
			r.put("asunto", rs.getString("asunto"));
			r.put("estado", rs.getString("estado"));
			r.put("intentos", rs.getInt("intentos"));
			r.put("httpStatus", rs.getObject("http_status") == null ? null : rs.getInt("http_status"));
			r.put("providerId", rs.getString("provider_id"));
			r.put("error", rs.getString("error"));
			r.put("dateCreate", rs.getTimestamp("date_create"));
			r.put("dateEnvio", rs.getTimestamp("date_envio"));
			r.put("dateUltimoIntento", rs.getTimestamp("date_ultimo_intento"));
			r.put("dni", rs.getString("dni"));
			r.put("nombre", (rs.getString("nombres") + " " + rs.getString("apellidos")).trim());
			return r;
		});

		return Map.of("items", items, "page", page, "size", size, "totalRows", totalRows, "totalPages", totalPages);
	}

	@PostMapping("/mensajes/{idMensaje}/enviar")
	public Map<String, Object> enviarMensaje(@PathVariable Long idMensaje) {
		mensajeEnvioService.enviarAhoraReturnEstado(idMensaje);
		return Map.of("ok", true, "idMensaje", idMensaje);
	}
	
	
	@Data
	public static class BulkReq {
		private List<Integer> idsPersona;
		private String asunto;
		private String cuerpo;
		private Boolean enviarAhora; // true/false
	}

	@PostMapping("/mensajes/bulk")
	public Map<String, Object> bulk(@RequestBody BulkReq req) {
		if (req == null || req.getIdsPersona() == null || req.getIdsPersona().isEmpty()) {
			throw new IllegalArgumentException("idsPersona es obligatorio");
		}
		if (req.getCuerpo() == null || req.getCuerpo().trim().isEmpty()) {
			throw new IllegalArgumentException("cuerpo es obligatorio");
		}

		boolean enviar = Boolean.TRUE.equals(req.getEnviarAhora());

		int creados = 0, enviados = 0, errores = 0;
		List<Long> idsMensaje = new ArrayList<>();

		for (Integer idPersona : req.getIdsPersona()) {
			try {
				MensajeEnvio m = mensajeEnvioService.crearMensaje(idPersona,
						req.getAsunto() == null ? null : req.getAsunto().trim(), req.getCuerpo().trim());
				creados++;
				idsMensaje.add(m.getIdMensaje());

				if (enviar) {
					String st = mensajeEnvioService.enviarAhoraReturnEstado(m.getIdMensaje());
					if ("ENVIADO".equalsIgnoreCase(st)) enviados++;
					else errores++;
				}

			} catch (Exception ex) {
				errores++;
			}
		}

		return Map.of("ok", true, "creados", creados, "enviados", enviados, "errores", errores, "idsMensaje", idsMensaje);
	}

	@PostMapping(value = "/mensajes/bulk-attach", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public Map<String, Object> bulkAttach(@RequestParam("idsPersona") List<Integer> idsPersona,
			@RequestParam(value = "asunto", required = false) String asunto, @RequestParam("cuerpo") String cuerpo,
			@RequestParam(value = "enviarAhora", defaultValue = "true") boolean enviarAhora,
			@RequestPart(value = "files", required = false) List<org.springframework.web.multipart.MultipartFile> files) {

		if (idsPersona == null || idsPersona.isEmpty())
			throw new IllegalArgumentException("idsPersona es obligatorio");
		if (cuerpo == null || cuerpo.trim().isEmpty())
			throw new IllegalArgumentException("cuerpo es obligatorio");

		// ✅ validaciones de adjuntos (recomendado)
		int maxFiles = 3;
		long maxEachBytes = 5L * 1024 * 1024; // 5MB c/u (ajusta)
		long totalBytes = 0;

		List<EmailAttachment> attachments = new java.util.ArrayList<>();
		if (files != null) {
			if (files.size() > maxFiles)
				throw new IllegalArgumentException("Máximo " + maxFiles + " archivos.");
			for (var f : files) {
				if (f == null || f.isEmpty())
					continue;

				long sz = f.getSize();
				if (sz > maxEachBytes)
					throw new IllegalArgumentException("Archivo muy grande: " + f.getOriginalFilename());
				totalBytes += sz;
				if (totalBytes > 10L * 1024 * 1024)
					throw new IllegalArgumentException("Adjuntos exceden 10MB en total.");

				String filename = (f.getOriginalFilename() == null || f.getOriginalFilename().isBlank()) ? "adjunto"
						: f.getOriginalFilename();

				String ct = (f.getContentType() == null || f.getContentType().isBlank()) ? "application/octet-stream"
						: f.getContentType();

				try {
					attachments.add(new EmailAttachment(filename, ct, f.getBytes(), "attachment", null));
				} catch (Exception e) {
					throw new IllegalArgumentException("No se pudo leer adjunto: " + filename);
				}
			}
		}

		// ✅ Reutilizamos tu flujo existente: crear -> enviar
		int creados = 0, enviados = 0, errores = 0;
		List<Long> idsMensaje = new java.util.ArrayList<>();

		for (Integer idPersona : idsPersona) {
			try {
				var m = mensajeEnvioService.crearMensaje(idPersona, asunto == null ? null : asunto.trim(),
						cuerpo.trim());
				creados++;
				idsMensaje.add(m.getIdMensaje());

				if (enviarAhora) {
					String st = mensajeEnvioService.enviarAhoraReturnEstadoConAdjuntos(m.getIdMensaje(), attachments);
					if ("ENVIADO".equalsIgnoreCase(st))
						enviados++;
					else
						errores++;
				}
			} catch (Exception ex) {
				errores++;
			}
		}

		return Map.of("ok", true, "creados", creados, "enviados", enviados, "errores", errores, "idsMensaje",
				idsMensaje);
	}

	@GetMapping(value = "/export/historico.xlsx", produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
	public ResponseEntity<byte[]> exportHistoricoXlsx() throws Exception {

		String sql = """
				(
				  SELECT
				    p.dni,
				    COALESCE(p.nombres,'') nombres,
				    COALESCE(p.apellidos,'') apellidos,
				    COALESCE(p.telefono,'') telefono,
				    COALESCE(u.correo,'') correo,
				    'EMAIL' canal,
				    'ENVIADO' estado_envio,
				    MAX(me.date_envio) fecha_envio
				  FROM tb_mensaje_envio me
				  JOIN tb_usuario u ON u.id_usuario = me.id_usuario
				  JOIN tb_persona p ON p.id_persona = u.id_persona
				  WHERE me.estado = 'ENVIADO'
				  GROUP BY p.id_persona, p.dni, p.nombres, p.apellidos, p.telefono, u.correo
				)
				UNION ALL
				(
				  SELECT
				    p.dni,
				    COALESCE(p.nombres,'') nombres,
				    COALESCE(p.apellidos,'') apellidos,
				    COALESCE(p.telefono,'') telefono,
				    COALESCE(u.correo,'') correo,
				    'SMS' canal,
				    'ENVIADO' estado_envio,
				    MAX(so.date_envio) fecha_envio
				  FROM tb_sms_outbox so
				  JOIN tb_persona p ON p.id_persona = so.id_persona
				  LEFT JOIN tb_usuario u ON u.id_persona = p.id_persona
				  WHERE so.estado = 'ENVIADO'
				  GROUP BY p.id_persona, p.dni, p.nombres, p.apellidos, p.telefono, u.correo
				)
				ORDER BY fecha_envio DESC;
								""";

		List<Map<String, Object>> rows = jdbc.queryForList(sql);

		try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook()) {

			var sh = wb.createSheet("Historico");
			int r = 0;

			// Header
			var header = sh.createRow(r++);
			String[] cols = { "dni", "nombres", "apellidos", "telefono", "correo", "canal", "estado_envio", "fecha_envio" };
			for (int i = 0; i < cols.length; i++) header.createCell(i).setCellValue(cols[i]);

			// Data
			for (Map<String, Object> row : rows) {
				var rr = sh.createRow(r++);

				rr.createCell(0).setCellValue(String.valueOf(row.getOrDefault("dni", "")));
				rr.createCell(1).setCellValue(String.valueOf(row.getOrDefault("nombres", "")));
				rr.createCell(2).setCellValue(String.valueOf(row.getOrDefault("apellidos", "")));
				rr.createCell(3).setCellValue(String.valueOf(row.getOrDefault("telefono", "")));
				rr.createCell(4).setCellValue(String.valueOf(row.getOrDefault("correo", "")));
				rr.createCell(5).setCellValue(String.valueOf(row.getOrDefault("canal", "")));
				rr.createCell(6).setCellValue(String.valueOf(row.getOrDefault("estado_envio", "")));

				Object f = row.get("fecha_envio");
				rr.createCell(7).setCellValue(f == null ? "" : String.valueOf(f));
			}

			// Auto-size (opcional)
			for (int i = 0; i < cols.length; i++) sh.autoSizeColumn(i);

			// to bytes
			java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
			wb.write(bos);

			String filename = "historico_envios.xlsx";
			return ResponseEntity.ok().header("Content-Disposition", "attachment; filename=\"" + filename + "\"").body(bos.toByteArray());
		}
	}
}
