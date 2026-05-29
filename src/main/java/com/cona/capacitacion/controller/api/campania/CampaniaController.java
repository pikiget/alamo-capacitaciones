package com.cona.capacitacion.controller.api.campania;

import java.util.List;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.model.Campania;
import com.cona.capacitacion.service.CampaniaService;

@RestController
@RequestMapping("/api/campanias")
@CrossOrigin(origins = "*")
public class CampaniaController {

    private final CampaniaService campaniaService;

    public CampaniaController(CampaniaService campaniaService) {
        this.campaniaService = campaniaService;
    }

    // 👉 Todas las campañas
    @GetMapping("/listar")
    public List<Campania> listarTodas() {
        return campaniaService.listarTodas();
    }

    // 👉 Campañas activas del año actual
    @GetMapping("/activas")
    public List<Campania> listarActivasAnioActual() {
        return campaniaService.listarActivasAnioActual();
    }

    // 👉 Campañas activas de un año concreto (opcional)
    @GetMapping("/activas-por-anio")
    public List<Campania> listarActivasPorAnio(@RequestParam int anio) {
        return campaniaService.listarActivasPorAnio(anio);
    }
}
