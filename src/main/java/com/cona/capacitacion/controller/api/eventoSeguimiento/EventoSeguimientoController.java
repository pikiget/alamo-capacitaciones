package com.cona.capacitacion.controller.api.eventoSeguimiento;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.dto.EventoSeguimientoCreateRequest;
import com.cona.capacitacion.dto.EventoSeguimientoDTO;
import com.cona.capacitacion.service.EventoSeguimientoService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/seguimiento")

public class EventoSeguimientoController {

	private final EventoSeguimientoService eventoService;

	@GetMapping("/{idRegistro}/eventos")
	public List<EventoSeguimientoDTO> listar(@PathVariable Integer idRegistro) {
		return eventoService.listarPorRegistro(idRegistro);
	}

	@PostMapping("/{idRegistro}/eventos")
	public EventoSeguimientoDTO crear(@PathVariable Integer idRegistro, @Valid @RequestBody EventoSeguimientoCreateRequest req) {

		Integer idAdmin = null;
		// TODO: reemplazar por SecurityContext cuando lo tengas
		return eventoService.crearEvento(idRegistro, req, idAdmin);
	}
}
