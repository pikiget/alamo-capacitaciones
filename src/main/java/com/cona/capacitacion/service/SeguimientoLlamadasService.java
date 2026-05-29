package com.cona.capacitacion.service;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.cona.capacitacion.repository.SeguimientoLlamadasRepository;

@Service
public class SeguimientoLlamadasService {

    @Autowired
    private SeguimientoLlamadasRepository repo;

    public List<Map<String, Object>> obtenerLlamadasPorAsistencia(int idAsistencia) {
        return repo.obtenerLlamadasPorAsistencia(idAsistencia);
    }

    public void guardarLlamadas(List<Map<String, Object>> data) {
        repo.guardarLlamadas(data);
    }
}