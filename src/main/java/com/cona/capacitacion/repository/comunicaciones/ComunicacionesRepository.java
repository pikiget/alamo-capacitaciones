package com.cona.capacitacion.repository.comunicaciones;

import com.cona.capacitacion.dto.comunicaciones.*;
import com.cona.capacitacion.dto.comunicaciones.ComunicacionesFiltrosDto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class ComunicacionesRepository {

    private final JdbcTemplate jdbc;

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter D_FMT  = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private String fmtDt(Timestamp ts) {
        if (ts == null) return null;
        return ts.toLocalDateTime().format(DT_FMT);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // LISTADO PRINCIPAL
    // ─────────────────────────────────────────────────────────────────────────

    private static final String BASE_JOINS = """
            FROM tb_registro r
            JOIN tb_usuario u ON u.id_usuario = r.id_usuario
            JOIN tb_persona p ON p.id_persona = u.id_persona
            JOIN tb_curso_campania cc ON cc.id_curso_campania = r.id_curso_campania
            JOIN tb_curso c ON c.id_curso = cc.id_curso
            JOIN tb_campania ca ON ca.id_campania = r.id_campania
            LEFT JOIN tb_grupo g ON g.id_grupo = r.id_grupo
            LEFT JOIN tb_seguimiento s ON s.id_registro = r.id_registro
            LEFT JOIN (
                SELECT id_registro,
                       COUNT(*) AS total_sms,
                       SUM(CASE WHEN UPPER(estado) = 'ERROR' THEN 1 ELSE 0 END) AS sms_error,
                       MAX(COALESCE(date_envio, date_create)) AS ultimo_sms
                FROM tb_seg_sms_envio
                GROUP BY id_registro
            ) sms ON sms.id_registro = r.id_registro
            LEFT JOIN (
                SELECT id_registro,
                       COUNT(*) AS total_correos,
                       SUM(CASE WHEN UPPER(estado) = 'ERROR' THEN 1 ELSE 0 END) AS correo_error,
                       MAX(COALESCE(date_envio, date_create)) AS ultimo_correo
                FROM tb_seg_correo_envio
                GROUP BY id_registro
            ) cor ON cor.id_registro = r.id_registro
            LEFT JOIN (
                SELECT COALESCE(n.id_registro, m2.id_registro) AS id_registro,
                       COUNT(*) AS total_auto,
                       SUM(CASE WHEN UPPER(n.estado) IN ('ERROR', 'FALLO') THEN 1 ELSE 0 END) AS auto_error,
                       MAX(COALESCE(n.fecha_envio, n.fecha_programada, n.date_create)) AS ultimo_auto
                FROM tb_notificacion_envio n
                LEFT JOIN tb_matricula m2 ON m2.id_matricula = n.id_matricula
                WHERE COALESCE(n.id_registro, m2.id_registro) IS NOT NULL
                GROUP BY COALESCE(n.id_registro, m2.id_registro)
            ) aut ON aut.id_registro = r.id_registro
            LEFT JOIN (
                SELECT id_registro,
                       COUNT(*) AS total_chats,
                       MAX(fecha_ultimo_mensaje) AS ultimo_chat
                FROM tb_chat_correo
                GROUP BY id_registro
            ) cha ON cha.id_registro = r.id_registro
            LEFT JOIN (
                SELECT id_registro,
                       MAX(fecha_evento) AS ultimo_evento
                FROM tb_evento_seguimiento
                WHERE categoria = 'CONTACTO'
                   OR canal IN ('WSP', 'SMS', 'CORREO', 'LLAMADA', 'PRESENCIAL')
                GROUP BY id_registro
            ) evt ON evt.id_registro = r.id_registro
            """;

    public ComunicacionRegistroPageDto listarRegistros(ComunicacionRegistroFiltroRequest f) {
        int page = f.page() != null && f.page() >= 0 ? f.page() : 0;
        int size = f.size() != null && f.size() > 0 ? Math.min(f.size(), 100) : 45;

        List<Object> params = new ArrayList<>();
        String where = buildWhere(f, params);

        String countSql = "SELECT COUNT(*) " + BASE_JOINS + where;
        Long total = jdbc.queryForObject(countSql, Long.class, params.toArray());
        if (total == null) total = 0L;

        int totalPages = (int) Math.ceil((double) total / size);

        String dataSql = """
                SELECT r.id_registro,
                       r.date_create,
                       p.dni,
                       CONCAT(COALESCE(p.nombres,''), ' ', COALESCE(p.apellidos,'')) AS nombre_completo,
                       p.telefono,
                       u.correo,
                       c.nombre_curso,
                       ca.codigo_campania,
                       g.nombre_grupo,
                       r.estado,
                       s.etapa,
                       NULLIF(GREATEST(
                           COALESCE(sms.ultimo_sms, '1970-01-01 00:00:00'),
                           COALESCE(cor.ultimo_correo, '1970-01-01 00:00:00'),
                           COALESCE(aut.ultimo_auto, '1970-01-01 00:00:00'),
                           COALESCE(cha.ultimo_chat, '1970-01-01 00:00:00'),
                           COALESCE(evt.ultimo_evento, '1970-01-01 00:00:00')
                       ), '1970-01-01 00:00:00') AS ultimo_contacto,
                       CASE
                           WHEN GREATEST(
                               COALESCE(sms.ultimo_sms, '1970-01-01 00:00:00'),
                               COALESCE(cor.ultimo_correo, '1970-01-01 00:00:00'),
                               COALESCE(aut.ultimo_auto, '1970-01-01 00:00:00'),
                               COALESCE(cha.ultimo_chat, '1970-01-01 00:00:00'),
                               COALESCE(evt.ultimo_evento, '1970-01-01 00:00:00')
                           ) = COALESCE(sms.ultimo_sms, '1970-01-01 00:00:00')
                               AND sms.ultimo_sms IS NOT NULL THEN 'SMS'
                           WHEN GREATEST(
                               COALESCE(sms.ultimo_sms, '1970-01-01 00:00:00'),
                               COALESCE(cor.ultimo_correo, '1970-01-01 00:00:00'),
                               COALESCE(aut.ultimo_auto, '1970-01-01 00:00:00'),
                               COALESCE(cha.ultimo_chat, '1970-01-01 00:00:00'),
                               COALESCE(evt.ultimo_evento, '1970-01-01 00:00:00')
                           ) = COALESCE(cor.ultimo_correo, '1970-01-01 00:00:00')
                               AND cor.ultimo_correo IS NOT NULL THEN 'CORREO'
                           WHEN GREATEST(
                               COALESCE(sms.ultimo_sms, '1970-01-01 00:00:00'),
                               COALESCE(cor.ultimo_correo, '1970-01-01 00:00:00'),
                               COALESCE(aut.ultimo_auto, '1970-01-01 00:00:00'),
                               COALESCE(cha.ultimo_chat, '1970-01-01 00:00:00'),
                               COALESCE(evt.ultimo_evento, '1970-01-01 00:00:00')
                           ) = COALESCE(aut.ultimo_auto, '1970-01-01 00:00:00')
                               AND aut.ultimo_auto IS NOT NULL THEN 'AUTO'
                           WHEN GREATEST(
                               COALESCE(sms.ultimo_sms, '1970-01-01 00:00:00'),
                               COALESCE(cor.ultimo_correo, '1970-01-01 00:00:00'),
                               COALESCE(aut.ultimo_auto, '1970-01-01 00:00:00'),
                               COALESCE(cha.ultimo_chat, '1970-01-01 00:00:00'),
                               COALESCE(evt.ultimo_evento, '1970-01-01 00:00:00')
                           ) = COALESCE(cha.ultimo_chat, '1970-01-01 00:00:00')
                               AND cha.ultimo_chat IS NOT NULL THEN 'CHAT'
                           WHEN evt.ultimo_evento IS NOT NULL THEN 'EVENTO'
                           ELSE NULL
                       END AS ultimo_contacto_canal,
                       NULL AS ultimo_contacto_tipo,
                       COALESCE(sms.total_sms, 0)     AS total_sms,
                       COALESCE(cor.total_correos, 0)  AS total_correos,
                       COALESCE(aut.total_auto, 0)     AS total_auto,
                       COALESCE(cha.total_chats, 0)    AS total_chats,
                       (COALESCE(sms.sms_error, 0) + COALESCE(cor.correo_error, 0) + COALESCE(aut.auto_error, 0)) AS total_errores
                """ + BASE_JOINS + where + " ORDER BY r.date_create DESC LIMIT ? OFFSET ?";

        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(size);
        dataParams.add(page * size);

        List<ComunicacionRegistroRowDto> rows = jdbc.query(dataSql, (rs, i) -> mapRow(rs), dataParams.toArray());

        return new ComunicacionRegistroPageDto(rows, page, size, total, totalPages);
    }

    private ComunicacionRegistroRowDto mapRow(ResultSet rs) throws SQLException {
        return new ComunicacionRegistroRowDto(
                rs.getInt("id_registro"),
                fmtDt(rs.getTimestamp("date_create")),
                rs.getString("dni"),
                rs.getString("nombre_completo"),
                rs.getString("telefono"),
                rs.getString("correo"),
                rs.getString("nombre_curso"),
                rs.getString("codigo_campania"),
                rs.getString("nombre_grupo"),
                rs.getString("estado"),
                rs.getString("etapa"),
                fmtDt(rs.getTimestamp("ultimo_contacto")),
                rs.getString("ultimo_contacto_canal"),
                rs.getString("ultimo_contacto_tipo"),
                rs.getInt("total_sms"),
                rs.getInt("total_correos"),
                rs.getInt("total_auto"),
                rs.getInt("total_chats"),
                rs.getInt("total_errores")
        );
    }

    private String buildWhere(ComunicacionRegistroFiltroRequest f, List<Object> params) {
        StringBuilder sb = new StringBuilder(" WHERE 1=1 ");

        if (hasText(f.q())) {
            String like = "%" + f.q().trim() + "%";
            sb.append(" AND (p.dni LIKE ? OR p.nombres LIKE ? OR p.apellidos LIKE ? OR p.telefono LIKE ? OR u.correo LIKE ? OR CONCAT(p.nombres,' ',p.apellidos) LIKE ?) ");
            params.add(like); params.add(like); params.add(like);
            params.add(like); params.add(like); params.add(like);
        }

        if (f.idCampania() != null) {
            sb.append(" AND r.id_campania = ? ");
            params.add(f.idCampania());
        }

        if (f.idCurso() != null) {
            sb.append(" AND c.id_curso = ? ");
            params.add(f.idCurso());
        }

        if (hasText(f.estadoRegistro())) {
            sb.append(" AND r.estado = ? ");
            params.add(f.estadoRegistro());
        }

        if (f.anio() != null) {
            sb.append(" AND ca.anio = ? ");
            params.add(f.anio());
        }

        if (f.idGrupo() != null) {
            sb.append(" AND r.id_grupo = ? ");
            params.add(f.idGrupo());
        }

        if (f.idResponsable() != null) {
            sb.append("""
                    AND EXISTS (
                        SELECT 1 FROM tb_grupo_responsable gr
                        WHERE gr.id_grupo = r.id_grupo
                          AND gr.id_usuario_admin = ?
                          AND gr.activo = 1
                    ) """);
            params.add(f.idResponsable());
        }

        if (hasText(f.etapa())) {
            sb.append(" AND s.etapa = ? ");
            params.add(f.etapa());
        }

        if (hasText(f.procedencia())) {
            sb.append(" AND s.procedencia = ? ");
            params.add(f.procedencia());
        }

        if (hasText(f.fechaRegistroDesde())) {
            sb.append(" AND DATE(r.date_create) >= ? ");
            params.add(f.fechaRegistroDesde());
        }

        if (hasText(f.fechaRegistroHasta())) {
            sb.append(" AND DATE(r.date_create) <= ? ");
            params.add(f.fechaRegistroHasta());
        }

        // Canal filter
        if (hasText(f.canal())) {
            switch (f.canal().toUpperCase()) {
                case "SMS"    -> sb.append(" AND COALESCE(sms.total_sms, 0) > 0 ");
                case "CORREO" -> sb.append(" AND COALESCE(cor.total_correos, 0) > 0 ");
                case "AUTO"   -> sb.append(" AND COALESCE(aut.total_auto, 0) > 0 ");
                case "CHAT"   -> sb.append(" AND COALESCE(cha.total_chats, 0) > 0 ");
            }
        }

        // Estado envío filter (with or without canal)
        if (hasText(f.estadoEnvio())) {
            String canalUp = f.canal() != null ? f.canal().toUpperCase() : "";
            String estadoUp = f.estadoEnvio().toUpperCase();
            if ("SMS".equals(canalUp)) {
                sb.append(" AND EXISTS (SELECT 1 FROM tb_seg_sms_envio se WHERE se.id_registro = r.id_registro AND UPPER(se.estado) = ?) ");
                params.add(estadoUp);
            } else if ("CORREO".equals(canalUp)) {
                sb.append(" AND EXISTS (SELECT 1 FROM tb_seg_correo_envio ce WHERE ce.id_registro = r.id_registro AND UPPER(ce.estado) = ?) ");
                params.add(estadoUp);
            } else if ("AUTO".equals(canalUp)) {
                sb.append(" AND EXISTS (SELECT 1 FROM tb_notificacion_envio ne WHERE ne.id_registro = r.id_registro AND UPPER(ne.estado) = ?) ");
                params.add(estadoUp);
            } else {
                sb.append("""
                        AND (
                            EXISTS (SELECT 1 FROM tb_seg_sms_envio se WHERE se.id_registro = r.id_registro AND UPPER(se.estado) = ?)
                            OR EXISTS (SELECT 1 FROM tb_seg_correo_envio ce WHERE ce.id_registro = r.id_registro AND UPPER(ce.estado) = ?)
                            OR EXISTS (SELECT 1 FROM tb_notificacion_envio ne WHERE ne.id_registro = r.id_registro AND UPPER(ne.estado) = ?)
                        ) """);
                params.add(estadoUp); params.add(estadoUp); params.add(estadoUp);
            }
        }

        if (Boolean.TRUE.equals(f.tieneSms()))             sb.append(" AND COALESCE(sms.total_sms, 0) > 0 ");
        if (Boolean.TRUE.equals(f.tieneCorreos()))         sb.append(" AND COALESCE(cor.total_correos, 0) > 0 ");
        if (Boolean.TRUE.equals(f.tieneAutomatizaciones())) sb.append(" AND COALESCE(aut.total_auto, 0) > 0 ");
        if (Boolean.TRUE.equals(f.tieneChat()))            sb.append(" AND COALESCE(cha.total_chats, 0) > 0 ");
        if (Boolean.TRUE.equals(f.tieneErrores())) {
            sb.append(" AND (COALESCE(sms.sms_error,0) + COALESCE(cor.correo_error,0) + COALESCE(aut.auto_error,0)) > 0 ");
        }
        if (Boolean.TRUE.equals(f.sinContacto())) {
            sb.append("""
                    AND COALESCE(sms.total_sms, 0) = 0
                    AND COALESCE(cor.total_correos, 0) = 0
                    AND COALESCE(aut.total_auto, 0) = 0
                    AND COALESCE(cha.total_chats, 0) = 0
                    AND evt.ultimo_evento IS NULL
                    """);
        }

        return sb.toString();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // FILTROS INICIALES
    // ─────────────────────────────────────────────────────────────────────────

    public Integer campaniaActivaId() {
        List<Integer> rows = jdbc.queryForList(
                "SELECT id_campania FROM tb_campania WHERE estado = 'ACTIVA' ORDER BY date_create DESC LIMIT 1",
                Integer.class);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public List<CampaniaOptionDto> listarCampanias() {
        return jdbc.query(
                "SELECT id_campania, COALESCE(codigo_campania,'Sin código') AS codigo_campania, anio, estado FROM tb_campania ORDER BY anio DESC, id_campania DESC",
                (rs, i) -> new CampaniaOptionDto(rs.getInt("id_campania"), rs.getString("codigo_campania"), rs.getInt("anio"), rs.getString("estado")));
    }

    public List<CursoOptionDto> listarCursos() {
        return jdbc.query(
                "SELECT id_curso, nombre_curso FROM tb_curso WHERE activo = 1 ORDER BY nombre_curso",
                (rs, i) -> new CursoOptionDto(rs.getInt("id_curso"), rs.getString("nombre_curso")));
    }

    public List<Integer> listarAnios() {
        return jdbc.queryForList("SELECT DISTINCT anio FROM tb_campania ORDER BY anio DESC", Integer.class);
    }

    public List<String> listarEtapas() {
        return jdbc.queryForList(
                "SELECT DISTINCT etapa FROM tb_seguimiento WHERE etapa IS NOT NULL ORDER BY etapa",
                String.class);
    }

    public List<String> listarProcedencias() {
        List<String> result = new ArrayList<>();
        result.add("FB"); result.add("IG"); result.add("WHATSAPP");
        result.add("INDETERMINADO"); result.add("SINDICATO"); result.add("PLATAFORMA");
        return result;
    }

    public List<ResponsableOptionDto> listarResponsables() {
        return jdbc.query("""
                SELECT DISTINCT u.id_usuario,
                       CONCAT(COALESCE(a.nombres,''), ' ', COALESCE(a.apellidos,'')) AS nombre
                FROM tb_grupo_responsable gr
                JOIN tb_usuario u ON u.id_usuario = gr.id_usuario_admin
                LEFT JOIN tb_admin a ON a.id_usuario = u.id_usuario
                WHERE gr.activo = 1
                ORDER BY nombre
                """,
                (rs, i) -> new ResponsableOptionDto(rs.getInt("id_usuario"), rs.getString("nombre")));
    }

    public List<GrupoOptionDto> listarGrupos(Integer idCampania, Integer idCurso) {
        StringBuilder sql = new StringBuilder("""
                SELECT g.id_grupo, g.codigo_grupo, COALESCE(g.nombre_grupo, g.codigo_grupo) AS nombre_grupo
                FROM tb_grupo g
                JOIN tb_curso_campania cc ON cc.id_curso_campania = g.id_curso_campania
                WHERE 1=1
                """);
        List<Object> p = new ArrayList<>();
        if (idCampania != null) { sql.append(" AND cc.id_campania = ?"); p.add(idCampania); }
        if (idCurso    != null) { sql.append(" AND cc.id_curso = ?");    p.add(idCurso); }
        sql.append(" ORDER BY g.codigo_grupo");
        return jdbc.query(sql.toString(), (rs, i) -> new GrupoOptionDto(rs.getInt("id_grupo"), rs.getString("codigo_grupo"), rs.getString("nombre_grupo")), p.toArray());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // HISTORIAL POR CANAL
    // ─────────────────────────────────────────────────────────────────────────

    public List<ComunicacionItemResumenDto> historialSms(Integer idRegistro) {
        return jdbc.query("""
                SELECT 'SMS' AS origen, id_sms_envio AS id_origen,
                       COALESCE(date_envio, date_create) AS fecha,
                       'SMS' AS canal,
                       plantilla AS tipo,
                       estado,
                       intentos,
                       LEFT(mensaje, 180) AS preview
                FROM tb_seg_sms_envio
                WHERE id_registro = ?
                ORDER BY COALESCE(date_envio, date_create) DESC
                """,
                (rs, i) -> mapItem(rs),
                idRegistro);
    }

    public List<ComunicacionItemResumenDto> historialCorreo(Integer idRegistro) {
        return jdbc.query("""
                SELECT 'CORREO' AS origen, id_correo AS id_origen,
                       COALESCE(date_envio, date_create) AS fecha,
                       'CORREO' AS canal,
                       COALESCE(asunto, ref, 'Correo') AS tipo,
                       estado,
                       intentos,
                       LEFT(cuerpo, 180) AS preview
                FROM tb_seg_correo_envio
                WHERE id_registro = ?
                ORDER BY COALESCE(date_envio, date_create) DESC
                """,
                (rs, i) -> mapItem(rs),
                idRegistro);
    }

    public List<ComunicacionItemResumenDto> historialAuto(Integer idRegistro) {
        return jdbc.query("""
                SELECT 'NOTIFICACION' AS origen, id_notificacion_envio AS id_origen,
                       COALESCE(fecha_envio, fecha_programada, date_create) AS fecha,
                       canal,
                       tipo_notificacion AS tipo,
                       estado,
                       intentos,
                       LEFT(cuerpo, 180) AS preview
                FROM tb_notificacion_envio
                WHERE id_registro = ?
                   OR id_matricula IN (SELECT id_matricula FROM tb_matricula WHERE id_registro = ?)
                ORDER BY COALESCE(fecha_envio, fecha_programada, date_create) DESC
                """,
                (rs, i) -> mapItem(rs),
                idRegistro, idRegistro);
    }

    public List<ComunicacionItemResumenDto> historialError(Integer idRegistro) {
        return jdbc.query("""
                SELECT 'SMS' AS origen, id_sms_envio AS id_origen,
                       COALESCE(date_envio, date_create) AS fecha,
                       'SMS' AS canal, plantilla AS tipo, estado, intentos, LEFT(mensaje, 180) AS preview
                FROM tb_seg_sms_envio
                WHERE id_registro = ? AND UPPER(estado) = 'ERROR'
                UNION ALL
                SELECT 'CORREO', id_correo,
                       COALESCE(date_envio, date_create),
                       'CORREO', COALESCE(asunto, ref, 'Correo'), estado, intentos, LEFT(cuerpo, 180)
                FROM tb_seg_correo_envio
                WHERE id_registro = ? AND UPPER(estado) = 'ERROR'
                UNION ALL
                SELECT 'NOTIFICACION', id_notificacion_envio,
                       COALESCE(fecha_envio, fecha_programada, date_create),
                       canal, tipo_notificacion, estado, intentos, LEFT(cuerpo, 180)
                FROM tb_notificacion_envio
                WHERE (id_registro = ?
                       OR id_matricula IN (SELECT id_matricula FROM tb_matricula WHERE id_registro = ?))
                  AND UPPER(estado) IN ('ERROR', 'FALLO')
                ORDER BY fecha DESC
                """,
                (rs, i) -> mapItem(rs),
                idRegistro, idRegistro, idRegistro, idRegistro);
    }

    private ComunicacionItemResumenDto mapItem(ResultSet rs) throws SQLException {
        String estado = rs.getString("estado");
        String origen = rs.getString("origen");
        boolean esError = "ERROR".equalsIgnoreCase(estado) || "FALLO".equalsIgnoreCase(estado);
        boolean puedeReintentar = esError && ("SMS".equals(origen) || "CORREO".equals(origen));
        return new ComunicacionItemResumenDto(
                origen,
                rs.getLong("id_origen"),
                fmtDt(rs.getTimestamp("fecha")),
                rs.getString("canal"),
                rs.getString("tipo"),
                estado,
                rs.getInt("intentos"),
                rs.getString("preview"),
                true,
                puedeReintentar
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // DETALLE DE MENSAJE
    // ─────────────────────────────────────────────────────────────────────────

    public ComunicacionDetalleDto detalleSms(Long id) {
        return jdbc.queryForObject("""
                SELECT id_sms_envio, numero, plantilla, mensaje, imagen,
                       estado, intentos, http_status, n8n_response, error,
                       date_create, date_envio, date_confirmado
                FROM tb_seg_sms_envio WHERE id_sms_envio = ?
                """,
                (rs, i) -> new ComunicacionDetalleDto(
                        "SMS", rs.getLong("id_sms_envio"),
                        "SMS", rs.getString("plantilla"), rs.getString("estado"),
                        rs.getString("numero"), null,
                        rs.getString("mensaje"), null,
                        rs.getInt("intentos"), rs.getInt("http_status"),
                        null, null,
                        rs.getString("n8n_response"), rs.getString("error"),
                        fmtDt(rs.getTimestamp("date_create")),
                        fmtDt(rs.getTimestamp("date_envio")),
                        fmtDt(rs.getTimestamp("date_confirmado")),
                        null, null
                ), id);
    }

    public ComunicacionDetalleDto detalleCorreo(Long id) {
        return jdbc.queryForObject("""
                SELECT id_correo, correo, sender_key, asunto, cuerpo, ref,
                       estado, intentos, http_status, provider_id, error,
                       date_create, date_envio, date_ultimo_intento
                FROM tb_seg_correo_envio WHERE id_correo = ?
                """,
                (rs, i) -> new ComunicacionDetalleDto(
                        "CORREO", rs.getLong("id_correo"),
                        "CORREO", rs.getString("asunto"), rs.getString("estado"),
                        rs.getString("correo"), rs.getString("asunto"),
                        rs.getString("cuerpo"), rs.getString("cuerpo"),
                        rs.getInt("intentos"), rs.getInt("http_status"),
                        "SENDGRID", rs.getString("provider_id"),
                        rs.getString("sender_key"), rs.getString("error"),
                        fmtDt(rs.getTimestamp("date_create")),
                        fmtDt(rs.getTimestamp("date_envio")),
                        null, null,
                        fmtDt(rs.getTimestamp("date_ultimo_intento"))
                ), id);
    }

    public ComunicacionDetalleDto detalleNotificacion(Long id) {
        return jdbc.queryForObject("""
                SELECT id_notificacion_envio, destinatario, asunto, cuerpo, es_html,
                       canal, tipo_notificacion, estado, sender_key,
                       provider, provider_id, http_status, intentos, ultimo_error,
                       fecha_programada, fecha_envio, date_create
                FROM tb_notificacion_envio WHERE id_notificacion_envio = ?
                """,
                (rs, i) -> {
                    boolean esHtml = rs.getBoolean("es_html");
                    String cuerpo = rs.getString("cuerpo");
                    return new ComunicacionDetalleDto(
                            "NOTIFICACION", rs.getLong("id_notificacion_envio"),
                            rs.getString("canal"), rs.getString("tipo_notificacion"), rs.getString("estado"),
                            rs.getString("destinatario"), rs.getString("asunto"),
                            esHtml ? null : cuerpo, esHtml ? cuerpo : null,
                            rs.getInt("intentos"), rs.getInt("http_status"),
                            rs.getString("provider"), rs.getString("provider_id"),
                            rs.getString("sender_key"), rs.getString("ultimo_error"),
                            fmtDt(rs.getTimestamp("date_create")),
                            fmtDt(rs.getTimestamp("fecha_envio")),
                            null,
                            fmtDt(rs.getTimestamp("fecha_programada")),
                            null
                    );
                }, id);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // HELPERS
    // ─────────────────────────────────────────────────────────────────────────

    private boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
