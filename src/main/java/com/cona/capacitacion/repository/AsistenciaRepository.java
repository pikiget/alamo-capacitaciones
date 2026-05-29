package com.cona.capacitacion.repository;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AsistenciaRepository {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	public List<Map<String, Object>> listarCampanias() {
		return jdbcTemplate.queryForList("CALL sp_listar_campanias()");
	}

	public List<Map<String, Object>> listarCursosPorCampania(int idCampania) {
		return jdbcTemplate.queryForList("CALL sp_listar_cursos_por_campania(?)", idCampania);
	}

	public List<Map<String, Object>> listarAsistencias(
	        int idCursoCampania,
	        int offset,
	        int limit,
	        String q) {

	    return jdbcTemplate.queryForList(
	        "CALL sp_listar_asistencias(?, ?, ?, ?)",
	        idCursoCampania,
	        offset,
	        limit,
	        q
	    );
	}

	public int contarAsistencias(int idCursoCampania, String q) {
	    Integer total = jdbcTemplate.queryForObject(
	        "CALL sp_contar_asistencias(?, ?)",
	        Integer.class,
	        idCursoCampania,
	        q
	    );

	    return total != null ? total : 0;
	}
	
    public List<Map<String, Object>> obtenerAsistenciaDetalle(
            int idCursoCampania,
            String dni) {

        return jdbcTemplate.queryForList(
            "CALL sp_obtener_asistencia_detalle(?, ?)",
            idCursoCampania,
            dni
        );
    }
    

    public void guardarDetalleAsistencia(List<Map<String, Object>> data) {

        for (Map<String, Object> d : data) {

            jdbcTemplate.update(
                "CALL sp_guardar_asistencia(?, ?, ?, ?, ?)",
                d.get("id_matricula"),
                d.get("id_sesion"),
                d.get("estado"),
                d.get("condicion"),
                d.get("observacion")
            );
        }
    }

}
