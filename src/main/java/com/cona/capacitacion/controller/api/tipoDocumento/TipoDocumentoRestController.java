package com.cona.capacitacion.controller.api.tipoDocumento;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.repository.ITipoDocumentoRepository;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/tipos-documento")
public class TipoDocumentoRestController {

	private final ITipoDocumentoRepository tipoDocumentoRepo;
	private final WebSessionUtil web;

	public record TipoDocDTO(Integer idTipoDocumento, String descripcion) {
	}

	public TipoDocumentoRestController(ITipoDocumentoRepository tipoDocumentoRepo, WebSessionUtil web) {
		this.tipoDocumentoRepo = tipoDocumentoRepo;
		this.web = web;
	}

	@GetMapping
	public ResponseEntity<?> listar(HttpSession session) {
		
		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		var lista = tipoDocumentoRepo.findAll().stream().map(t -> new TipoDocDTO(t.getIdTipoDocumento(), t.getDescripcion())).toList();

		return ResponseEntity.ok(lista);
	}
}
