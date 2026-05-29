package com.cona.capacitacion.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.cona.capacitacion.controller.admin.sse.AdminSseBus;
import com.cona.capacitacion.controller.admin.sse.AdminSseEvent;
import com.cona.capacitacion.service.grupo.RegistroGrupoAssignService;

import org.springframework.transaction.annotation.Transactional;

@Service
public class ImportPreregistroService {

	private final JdbcTemplate jdbc;
	private final AdminSseBus sse;
	private final RegistroGrupoAssignService assignService;
	
	public ImportPreregistroService(JdbcTemplate jdbc, AdminSseBus sse, RegistroGrupoAssignService assignService) {
		this.jdbc = jdbc;
	    this.sse = sse;
	    this.assignService = assignService;
	}

	public record ImportResumenRow(String estado, int cantidad) {
	}

	public record ImportErrorRow(String dni, String campania, String anio, String curso, String procedencia,
			String msgError) {
	}

	public record ImportDuplicadoRow(String dni, String nombres, String apellidos, String campania, String anio,
			String curso, String procedencia, String msgError) {
	}

	public record ImportProcessResult(int registrosCreados, int seguimientosCreados) {
	}

	public record CrearYCargarResult(long idLote, int insertadas) {
		
	}

	public record LoteRow(long idLote, String estado, Integer filasInsertadas, String dateCreate, String dateUpdate) {
	}

	/** Representa un curso encontrado en el staging con su estado de match. */
	public record CursoLoteRow(
		String cursoStaging,    // nombre normalizado que trae el CSV
		String cursoCanónico,   // nombre real en tb_curso (null = sería curso nuevo)
		Integer idCurso,        // id_curso en tb_curso (null = sin match)
		boolean esNuevo         // true si no existe en tb_curso ni por alias
	) {}

	/** Entrada de la tabla tb_import_curso_alias. */
	public record AliasRow(int idAlias, String patron, int idCurso, String nombreCurso) {}

	// ── Cursos del lote ───────────────────────────────────────────────────────

	/**
	 * Devuelve todos los cursos distintos que aparecen en el staging del lote,
	 * indicando si ya existen en tb_curso (match AI/CI) o serían cursos nuevos.
	 * Útil para que el admin detecte alias que debe registrar antes de procesar.
	 */
	public List<CursoLoteRow> getCursosDelLote(long idLote) {
		final String sql = """
				SELECT
				    stg.curso_norm                                    AS curso_staging,
				    c.nombre_curso                                    AS curso_canonico,
				    c.id_curso                                        AS id_curso
				FROM (
				    SELECT DISTINCT
				        TRIM(REGEXP_REPLACE(
				            REGEXP_REPLACE(REPLACE(TRIM(curso), '_', ' '), '[.,:;!?()-]', ' '),
				            '\\s+', ' ')) AS curso_norm
				    FROM tb_import_preregistro
				    WHERE id_lote = ?
				      AND estado_validacion <> 'ERROR'
				      AND curso IS NOT NULL
				      AND TRIM(curso) <> ''
				) stg
				LEFT JOIN tb_curso c
				    ON TRIM(c.nombre_curso) COLLATE utf8mb4_0900_ai_ci
				     = stg.curso_norm       COLLATE utf8mb4_0900_ai_ci
				ORDER BY (c.id_curso IS NULL) DESC, stg.curso_norm
				""";
		return jdbc.query(sql,
				(rs, i) -> new CursoLoteRow(
						rs.getString("curso_staging"),
						rs.getString("curso_canonico"),
						(Integer) rs.getObject("id_curso"),
						rs.getObject("id_curso") == null),
				idLote);
	}

	// ── Gestión de aliases ────────────────────────────────────────────────────

	/** Lista todos los aliases registrados con el nombre canónico del curso. */
	public List<AliasRow> listarAliases() {
		return jdbc.query("""
				SELECT a.id_alias, a.patron, a.id_curso, c.nombre_curso
				FROM tb_import_curso_alias a
				JOIN tb_curso c ON c.id_curso = a.id_curso
				ORDER BY c.nombre_curso, a.patron
				""",
				(rs, i) -> new AliasRow(
						rs.getInt("id_alias"),
						rs.getString("patron"),
						rs.getInt("id_curso"),
						rs.getString("nombre_curso")));
	}

	/**
	 * Registra un alias para un curso existente.
	 *
	 * @param patron   texto tal como llega en el CSV (se normaliza automáticamente)
	 * @param idCurso  id del curso canónico en tb_curso
	 * @param adminId  usuario que lo crea
	 */
	@Transactional
	public void crearAlias(String patron, int idCurso, int adminId) {
		String patronNorm = patron == null ? "" :
				patron.strip().replace('_', ' ').replaceAll("\\s+", " ").strip();
		if (patronNorm.isBlank()) throw new IllegalArgumentException("El patrón del alias no puede estar vacío.");
		jdbc.update("""
				INSERT INTO tb_import_curso_alias (patron, id_curso, user_create)
				VALUES (?, ?, ?)
				ON DUPLICATE KEY UPDATE id_curso = VALUES(id_curso), user_create = VALUES(user_create)
				""", patronNorm, idCurso, adminId);
	}

	/** Elimina un alias por su id. */
	@Transactional
	public void eliminarAlias(int idAlias) {
		int affected = jdbc.update("DELETE FROM tb_import_curso_alias WHERE id_alias = ?", idAlias);
		if (affected == 0) throw new IllegalArgumentException("Alias no encontrado: " + idAlias);
	}

	@Transactional
	private long crearLote(int adminId) {
		jdbc.update("""
				  INSERT INTO tb_import_lote(tipo, estado, user_create)
				  VALUES ('PREREGISTRO','CREADO',?)
				""", adminId);

		// MySQL: LAST_INSERT_ID()
		Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
		return id != null ? id : 0L;
	}

	@Transactional
	public CrearYCargarResult crearLoteYCargarStaging(int adminId, MultipartFile file) throws IOException {
		long idLote = crearLote(adminId);
		int insertadas = cargarStagingCsv(idLote, file);

		jdbc.update("""
				  UPDATE tb_import_lote
				  SET estado='STAGING_CARGADO', filas_insertadas=?, date_update=NOW(), user_update=?
				  WHERE id_lote=?
				""", insertadas, adminId, idLote);

		
		
		sse.publish(new AdminSseEvent(
			    "import.staging",
			    "IMPORT",
			    "STAGING_CARGADO",
			    OffsetDateTime.now(),
			    adminId,
			    Map.of("idLote", idLote, "insertadas", insertadas)
		));

		
		return new CrearYCargarResult(idLote, insertadas);
	}
	
	
	public List<LoteRow> listarLotes(int limit, boolean soloStagingCargado) {

		String sql = soloStagingCargado ? """
				  SELECT id_lote, estado, filas_insertadas,
				         DATE_FORMAT(date_create, '%Y-%m-%d %H:%i') AS date_create,
				         DATE_FORMAT(date_update, '%Y-%m-%d %H:%i') AS date_update
				  FROM tb_import_lote
				  WHERE tipo='PREREGISTRO' AND estado IN ('STAGING_CARGADO','PROCESADO','FALLIDO')
				  ORDER BY id_lote DESC
				  LIMIT ?
				""" : """
				  SELECT id_lote, estado, filas_insertadas,
				         DATE_FORMAT(date_create, '%Y-%m-%d %H:%i') AS date_create,
				         DATE_FORMAT(date_update, '%Y-%m-%d %H:%i') AS date_update
				  FROM tb_import_lote
				  WHERE tipo='PREREGISTRO'
				  ORDER BY id_lote DESC
				  LIMIT ?
				""";

		return jdbc.query(sql, (rs, i) -> new LoteRow(rs.getLong("id_lote"), rs.getString("estado"),
				(Integer) rs.getObject("filas_insertadas"), rs.getString("date_create"), rs.getString("date_update")),
				limit);
	}
	
	
	public int cargarStagingCsv(long idLote, MultipartFile file) throws IOException {
		if (file == null || file.isEmpty()) return 0;

		byte[] raw = file.getBytes();

		// 1) Intento UTF-8
		String textUtf8 = new String(raw, StandardCharsets.UTF_8);
		// Si hay caracteres de reemplazo, reintenta Windows-1252 (Excel clásico)
		String text = textUtf8.contains("\uFFFD") ? new String(raw, Charset.forName("Windows-1252")) : textUtf8;

		try (BufferedReader br = new BufferedReader(new StringReader(text))) {

			String header = br.readLine();
			if (header == null) return 0;

			// Limpia BOM + CRLF
			header = header.replace("\uFEFF", "").trim().replace("\r", "");

			// 2) Detecta delimitador (Excel puede exportar con coma)
			String delimiter = header.contains(";") ? ";" : (header.contains(",") ? "," : ";");

			// 3) Valida por columnas (más robusto)
			String[] h = header.split(java.util.regex.Pattern.quote(delimiter), -1);
			for (int i = 0; i < h.length; i++) h[i] = h[i].trim();

			String[] expected = { "created_time", "procedencia", "boleta_pago", "curso", "cargo", "nombres",
					"apellidos", "dni", "correo", "telefono", "province", "city", "campania", "anio" };

			if (h.length < expected.length) {
				throw new IllegalArgumentException( "Plantilla CSV inválida (faltan columnas). Descarga /api/admin/import/plantilla.csv");
			}
			for (int i = 0; i < expected.length; i++) {
				if (!expected[i].equalsIgnoreCase(h[i])) {
					throw new IllegalArgumentException("Plantilla CSV inválida (columna " + (i + 1) + "). Descarga /api/admin/import/plantilla.csv");
				}
			}

			final List<String[]> rows = new ArrayList<>();
			String line;

			while ((line = br.readLine()) != null) {
				line = line.replace("\r", "");
				if (line.isBlank()) continue;

				String[] parts = line.split(java.util.regex.Pattern.quote(delimiter), -1);

				if (parts.length < expected.length) continue;

				for (int i = 0; i < expected.length; i++) {
					parts[i] = parts[i] == null ? null : parts[i].trim();
					if (parts[i] != null && parts[i].isBlank()) parts[i] = null;
				}
				rows.add(parts);
			}

			if (rows.isEmpty()) return 0;

			final String sql = """
					  INSERT INTO tb_import_preregistro
					  (id_lote, created_time, procedencia, boleta_pago, curso, cargo, nombres, apellidos, dni, correo, telefono, province, city, campania, anio)
					  VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
					""";

			int[] counts = jdbc.batchUpdate(sql, new BatchPreparedStatementSetter() {
				@Override
				public void setValues(PreparedStatement ps, int i) throws SQLException {
					String[] a = rows.get(i);
					ps.setLong(1, idLote);
					ps.setString(2, a[0]); // created_time
					ps.setString(3, a[1]); // procedencia
					ps.setString(4, a[2]); // boleta_pago
					ps.setString(5, a[3]); // curso
					ps.setString(6, a[4]); // cargo
					ps.setString(7, a[5]); // nombres
					ps.setString(8, a[6]); // apellidos
					ps.setString(9, a[7]); // dni
					ps.setString(10, a[8]); // correo
					ps.setString(11, a[9]); // telefono
					ps.setString(12, a[10]); // province
					ps.setString(13, a[11]); // city
					ps.setString(14, a[12]); // campania
					ps.setString(15, a[13]); // anio
				}

				@Override
				public int getBatchSize() {
					return rows.size();
				}
			});

			int inserted = 0;
			for (int c : counts)
				if (c > 0) inserted += c;
			return inserted;
		}
	}
	
	public List<ImportResumenRow> getResumen(long idLote) {
		final String q = """
					SELECT estado_validacion AS estado, COUNT(*) AS cantidad
					FROM tb_import_preregistro
					WHERE id_lote=?
					GROUP BY estado_validacion
					ORDER BY estado_validacion
				""";
		return jdbc.query(q, (rs, i) -> new ImportResumenRow(rs.getString("estado"), rs.getInt("cantidad")), idLote);
	}

	public List<ImportErrorRow> getErrores(long idLote, int limit) {
		final String q = """
					SELECT dni,campania,anio,curso,procedencia,msg_error
					FROM tb_import_preregistro
					WHERE id_lote=? AND estado_validacion='ERROR'
					ORDER BY id_row DESC
					LIMIT ?
				""";
		return jdbc.query(q, (rs, i) -> new ImportErrorRow(rs.getString("dni"), rs.getString("campania"),
				rs.getString("anio"), rs.getString("curso"), rs.getString("procedencia"), rs.getString("msg_error")),
				idLote, limit);
	}

	public List<ImportDuplicadoRow> getDuplicados(long idLote, int limit) {
		final String q = """
					SELECT dni,nombres,apellidos,campania,anio,curso,procedencia,msg_error
					FROM tb_import_preregistro
					WHERE id_lote=? AND estado_validacion='DUPLICADO'
					ORDER BY id_row DESC
					LIMIT ?
				""";
		return jdbc.query(q,
				(rs, i) -> new ImportDuplicadoRow(rs.getString("dni"), rs.getString("nombres"),
						rs.getString("apellidos"), rs.getString("campania"), rs.getString("anio"),
						rs.getString("curso"), rs.getString("procedencia"), rs.getString("msg_error")),
				idLote, limit);
	}

	@Transactional
	public ImportProcessResult procesarLote(long idLote, int adminId) {

		Integer regAntes = jdbc.queryForObject("SELECT COUNT(*) FROM tb_registro", Integer.class);
		Integer segAntes = jdbc.queryForObject("SELECT COUNT(*) FROM tb_seguimiento", Integer.class);

		try {
			jdbc.update("CALL sp_import_preregistros_lote_v2(?,?)", idLote, adminId);

			asignarGruposPostImport(idLote);
			
			jdbc.update("""
					  UPDATE tb_import_lote
					  SET estado='PROCESADO', date_update=NOW(), user_update=?
					  WHERE id_lote=?
					""", adminId, idLote);

		} catch (RuntimeException ex) {

			jdbc.update("""
					  UPDATE tb_import_lote
					  SET estado='FALLIDO', date_update=NOW(), user_update=?, nota=LEFT(?,255)
					  WHERE id_lote=?
					""", adminId, String.valueOf(ex.getMessage()), idLote);

			// ✅ SSE FAIL (acá sí va)
			sse.publish(new AdminSseEvent("import.procesado", "IMPORT", "PROCESADO_FAIL", OffsetDateTime.now(), adminId,
					Map.of("idLote", idLote, "error", String.valueOf(ex.getMessage()))));

			throw ex;
		}

		Integer regDesp = jdbc.queryForObject("SELECT COUNT(*) FROM tb_registro", Integer.class);
		Integer segDesp = jdbc.queryForObject("SELECT COUNT(*) FROM tb_seguimiento", Integer.class);

		int registrosCreados = (regDesp == null || regAntes == null) ? 0 : (regDesp - regAntes);
		int seguimientosCreados = (segDesp == null || segAntes == null) ? 0 : (segDesp - segAntes);

		// ✅ SSE OK (ya con números calculados)
		sse.publish(new AdminSseEvent("import.procesado", "IMPORT", "PROCESADO_OK", OffsetDateTime.now(), adminId,
				Map.of("idLote", idLote, "registrosCreados", registrosCreados, "seguimientosCreados",
						seguimientosCreados)));

		return new ImportProcessResult(registrosCreados, seguimientosCreados);
	}
	
	
	
	private void asignarGruposPostImport(long idLote) {

		// 1) Obtener los id_curso_campania que el lote realmente trajo (desde staging)
		// OJO: aquí asumimos que en tb_import_preregistro tienes "curso", "campania",
		// "anio"
		// y que "curso" corresponde a tb_curso.nombre_curso
		// y "campania" corresponde a tb_campania.codigo_campania

		final String q = """
				  SELECT DISTINCT cc.id_curso_campania
				  FROM tb_import_preregistro ip
				  JOIN tb_curso cu ON cu.nombre_curso = ip.curso
				  JOIN tb_campania ca ON ca.codigo_campania = ip.campania AND ca.anio = CAST(ip.anio AS UNSIGNED)
				  JOIN tb_curso_campania cc ON cc.id_curso = cu.id_curso AND cc.id_campania = ca.id_campania
				  WHERE ip.id_lote = ?
				    AND ip.estado_validacion <> 'ERROR'
				""";

		List<Integer> idsCc = jdbc.query(q, (rs, i) -> rs.getInt(1), idLote);

		// 2) Backfill de pendientes (least-loaded) por cada curso-campaña
		for (Integer idCursoCampania : idsCc) {
			assignService.assignPendientesByCursoCampania(idCursoCampania);
		}
	}
}
