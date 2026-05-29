package com.cona.capacitacion.controller.api.curso;

import java.util.List;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.model.Curso;
import com.cona.capacitacion.repository.ICursoRepository;

@RestController
@RequestMapping("/api/cursos")
@CrossOrigin(origins = "*")
public class CursoController {
    private final ICursoRepository cursosRepo;

    public CursoController(ICursoRepository cursosRepo) {
        this.cursosRepo = cursosRepo;
    }

    @GetMapping("/listar")
    public List<Curso> listar(
        @RequestParam(name = "idCampania", required = false, defaultValue = "0") Integer idCampania
    ) {
        return cursosRepo.listarCursos(idCampania);
    }
}
