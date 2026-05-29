package com.cona.capacitacion.service.asistencia;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cona.capacitacion.repository.AsistenciaRepository;

@Service
public class AsistenciaService {

    @Autowired
    private AsistenciaRepository repo;

    public List<Map<String, Object>> listarCampanias() {
        return repo.listarCampanias();
    }

    public List<Map<String, Object>> listarCursosPorCampania(int idCampania) {
        return repo.listarCursosPorCampania(idCampania);
    }

    public List<Map<String, Object>> listarAsistenciasPaginado(
            int idCursoCampania,
            int page,
            int size) {

        int offset = page * size;
        return repo.listarAsistencias(idCursoCampania, offset, size, null);
    }

    public Map<String, Object> listarAsistenciasConTotal(
            int idCursoCampania,
            int page,
            int size,
            String q) {

        String filtro = normalizarFiltro(q);

        int offset = page * size;

        List<Map<String, Object>> data =
                repo.listarAsistencias(idCursoCampania, offset, size, filtro);

        int totalRegistros = repo.contarAsistencias(idCursoCampania, filtro);
        int totalPages = (int) Math.ceil((double) totalRegistros / size);

        Map<String, Object> result = new HashMap<>();
        result.put("content", data);
        result.put("page", page);
        result.put("size", size);
        result.put("totalElements", totalRegistros);
        result.put("totalPages", totalPages);
        result.put("q", filtro);

        return result;
    }

    private String normalizarFiltro(String q) {
        if (q == null) {
            return null;
        }

        String filtro = q.trim();

        if (filtro.isEmpty()) {
            return null;
        }

        return filtro;
    }
    
    public List<Map<String, Object>> obtenerDetalleAlumno(
            int idCursoCampania,
            String dni) {

        return repo.obtenerAsistenciaDetalle(idCursoCampania, dni);
    }

    public void guardarDetalleAsistencia(List<Map<String, Object>> data) {
        repo.guardarDetalleAsistencia(data);
    }

}
