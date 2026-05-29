package com.cona.capacitacion.controller.api.registro;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.cona.capacitacion.repository.IRegistroRepository;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/registro")   // prefijo para APIs
@RequiredArgsConstructor
public class RegistroController {

    private final IRegistroRepository repo;

    @GetMapping("/clientes")
    public List<Object[]> listarClientesRegistro() {
        return repo.listarClientesRegistro();
    }
}

