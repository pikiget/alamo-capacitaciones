package com.cona.capacitacion.repository;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SeguimientoLlamadasRepository {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    public List<Map<String, Object>> obtenerLlamadasPorAsistencia(int idAsistencia) {

        return jdbcTemplate.queryForList(
            "CALL sp_obtener_seguimiento_llamadas(?)",
            idAsistencia
        );
    }
    
    public void guardarLlamadas(List<Map<String, Object>> data) {

        if (data == null || data.isEmpty()) {
            return;
        }

        for (Map<String, Object> d : data) {

            jdbcTemplate.update(
                "CALL sp_guardar_seguimiento_llamada(?, ?, ?, ?, ?, ?)",

                d.get("id_llamada"),
                d.get("id_asistencia"),
                d.get("fecha_llamada"),
                d.get("resultado"),
                d.get("observacion"),
                d.get("user_create")
            );
        }
    }
}
