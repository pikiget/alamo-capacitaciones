package com.cona.capacitacion.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class MatriculaMoodleSyncService {

	private final JdbcTemplate jdbc;
	private final MoodleClient moodleClient;

	public void sincronizarMatriculaMoodle(Integer idRegistro) {
		var data = jdbc.query("""
				    SELECT
				        m.id_matricula,
				        m.estado AS estado_matricula,
				        m.moodle_enrolado,
				        u.moodle_user_id,
				        c.moodle_course_id
				    FROM tb_matricula m
				    INNER JOIN tb_registro r ON r.id_registro = m.id_registro
				    INNER JOIN tb_usuario u ON u.id_usuario = r.id_usuario
				    INNER JOIN tb_curso_campania cc ON cc.id_curso_campania = r.id_curso_campania
				    INNER JOIN tb_curso c ON c.id_curso = cc.id_curso
				    WHERE m.id_registro = ?
				    LIMIT 1
				""", rs -> {
			if (!rs.next())
				return null;

			return new MoodleMatriculaData(rs.getInt("id_matricula"), rs.getString("estado_matricula"),
					rs.getBoolean("moodle_enrolado"), (Integer) rs.getObject("moodle_user_id"),
					(Integer) rs.getObject("moodle_course_id"));
		}, idRegistro);

		if (data == null) {
			log.warn("No existe matrícula para idRegistro={}", idRegistro);
			return;
		}

		if (!"VIGENTE".equalsIgnoreCase(data.estadoMatricula())) {
			log.info("La matrícula no está VIGENTE. No se sincroniza con Moodle. idRegistro={}", idRegistro);
			return;
		}

		if (data.moodleEnrolado()) {
			log.info("La matrícula ya fue sincronizada con Moodle. idRegistro={}", idRegistro);
			return;
		}

		if (data.moodleUserId() == null || data.moodleCourseId() == null) {
			String error = "moodleUserId o moodleCourseId nulos";
			jdbc.update("""
					    UPDATE tb_matricula
					    SET moodle_error = ?, date_update = NOW()
					    WHERE id_registro = ?
					""", error, idRegistro);

			log.warn("No se pudo sincronizar matrícula con Moodle: {}", error);
			return;
		}

		try {
			moodleClient.enrolUserToCourse(data.moodleUserId(), data.moodleCourseId());

			jdbc.update("""
					    UPDATE tb_matricula
					    SET moodle_enrolado = 1,
					        moodle_fecha_sync = NOW(),
					        moodle_error = NULL,
					        date_update = NOW()
					    WHERE id_registro = ?
					""", idRegistro);

			log.info("Matrícula sincronizada con Moodle. idRegistro={}", idRegistro);

		} catch (Exception e) {
			String error = e.getMessage();
			if (error != null && error.length() > 500) {
				error = error.substring(0, 500);
			}

			jdbc.update("""
					    UPDATE tb_matricula
					    SET moodle_error = ?, date_update = NOW()
					    WHERE id_registro = ?
					""", error, idRegistro);

			log.error("Error sincronizando matrícula con Moodle. idRegistro={}", idRegistro, e);
		}
	}

	public record MoodleMatriculaData(Integer idMatricula, String estadoMatricula, boolean moodleEnrolado,
			Integer moodleUserId, Integer moodleCourseId) {
	}
}