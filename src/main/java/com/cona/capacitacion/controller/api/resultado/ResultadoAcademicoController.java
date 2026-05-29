package com.cona.capacitacion.controller.api.resultado;

import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.cona.capacitacion.service.ResultadoAcademicoService;

@RestController
@RequestMapping("/api/resultados")
public class ResultadoAcademicoController {

    @Autowired
    private ResultadoAcademicoService resultadoService;

    @GetMapping("/{idMatricula}")
    public Map<String, Object> obtenerResultado(@PathVariable int idMatricula) {
        return resultadoService.obtenerResultado(idMatricula);
    }

    @PostMapping("/guardar")
    public void guardarResultado(@RequestBody Map<String, Object> data) {
        resultadoService.guardarResultado(data);
    }
}
