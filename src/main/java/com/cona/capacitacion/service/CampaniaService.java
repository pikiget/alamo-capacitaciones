package com.cona.capacitacion.service;

import java.time.Year;
import java.util.List;

import org.springframework.stereotype.Service;

import com.cona.capacitacion.model.Campania;
import com.cona.capacitacion.repository.ICampaniaRepository;

@Service
public class CampaniaService {

    private final ICampaniaRepository campaniaRepo;

    public CampaniaService(ICampaniaRepository campaniaRepo) {
        this.campaniaRepo = campaniaRepo;
    }

    // Todas las campañas (por si quieres usarlo también)
    public List<Campania> listarTodas() {
        return campaniaRepo.findAll();
    }

    // Campañas activas del año actual
    public List<Campania> listarActivasAnioActual() {
        int anioActual = Year.now().getValue();
        return campaniaRepo.findActivasByAnio(anioActual);
    }

    // Campañas activas por año específico (opcional)
    public List<Campania> listarActivasPorAnio(int anio) {
        return campaniaRepo.findActivasByAnio(anio);
    }
}
