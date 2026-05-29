package com.cona.capacitacion.repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ResultadoAcademicoRepository {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    public Map<String, Object> obtenerResultado(int idMatricula) {

        List<Map<String, Object>> result =
            jdbcTemplate.queryForList(
                "CALL sp_obtener_resultado_academico(?)",
                idMatricula
            );

        return result.isEmpty() ? new HashMap<>() : result.get(0);

    }

    public void guardarResultado(Map<String, Object> data) {

        jdbcTemplate.update(
            "CALL sp_guardar_resultado_academico(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",

            data.get("id_matricula"),
            data.get("condicion_final"),
            data.get("observacion_final"),
            data.get("indicador"),
            data.get("motivo_especifico"),
            data.get("cant_asistencias"),
            data.get("cant_faltas"),
            data.get("sesiones_totales"),
            data.get("porcentaje_inasistencia"),
            data.get("dpi"),
            data.get("inicio_dpi"),    
            data.get("termino_dpi"),     
            data.get("examen_final"),
            data.get("nota_final"),
            data.get("examen_sustitutorio"),
            data.get("nota_sustitutorio"),
            data.get("contexto_academico"),
            data.get("estado_academico")
        );
    }
}