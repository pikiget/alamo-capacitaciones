package com.cona.capacitacion.service;

import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.cona.capacitacion.repository.ResultadoAcademicoRepository;

@Service
public class ResultadoAcademicoService {

    @Autowired
    private ResultadoAcademicoRepository repo;

    public Map<String, Object> obtenerResultado(int idMatricula) {
        return repo.obtenerResultado(idMatricula);
    }

    public void guardarResultado(Map<String, Object> data) {
        repo.guardarResultado(data);
    }
}
