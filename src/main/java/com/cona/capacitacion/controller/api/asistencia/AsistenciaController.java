package com.cona.capacitacion.controller.api.asistencia;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.service.asistencia.AsistenciaService;

@RestController
@RequestMapping("/api/asistencias")
public class AsistenciaController {

    @Autowired
    private AsistenciaService asistenciaService;

    @GetMapping("/campanias")
    public List<Map<String, Object>> listarCampanias() {
        return asistenciaService.listarCampanias();
    }

    @GetMapping("/campanias/{id}/cursos")
    public List<Map<String, Object>> listarCursos(@PathVariable int id) {
        return asistenciaService.listarCursosPorCampania(id);
    }

    @GetMapping("/cursos/{id}/detalle")
    public Map<String, Object> listarDetalle(
            @PathVariable int id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String q) {

        return asistenciaService.listarAsistenciasConTotal(id, page, size, q);
    }

    
    @GetMapping("/detalle/{idCursoCampania}/{dni}")
    public List<Map<String, Object>> obtenerDetalle(
            @PathVariable int idCursoCampania,
            @PathVariable String dni) {

        return asistenciaService.obtenerDetalleAlumno(idCursoCampania, dni);
    }

    @PostMapping("/detalle/guardar")
    public void guardarDetalle(@RequestBody List<Map<String, Object>> data) {
        asistenciaService.guardarDetalleAsistencia(data);
    }

}