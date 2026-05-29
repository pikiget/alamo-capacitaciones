package com.cona.capacitacion.controller.api.grupo;

import com.cona.capacitacion.dto.grupo.*;
import com.cona.capacitacion.service.grupo.GrupoService;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/grupos")
public class GrupoController {

	private final GrupoService service;

	public GrupoController(GrupoService service) {
		this.service = service;
	}

	@GetMapping("/meta")
	public GrupoMetaResponse meta() {
		return service.meta();
	}

	@GetMapping
	public GrupoListResponse list(@RequestParam(required = false) Integer campania,
			@RequestParam(required = false) Integer curso, @RequestParam(required = false) String estado,
			@RequestParam(required = false) String q, @RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "10") int size) {
		return service.list(campania, curso, estado, q, page, size);
	}

	@PostMapping
	public GrupoCreateResponse create(@Valid @RequestBody GrupoUpsertRequest req) {
		return service.create(req);
	}

	@PutMapping("/{idGrupo}")
	public void update(@PathVariable Integer idGrupo, @Valid @RequestBody GrupoUpsertRequest req) {
		service.update(idGrupo, req);
	}

	@PutMapping("/{idGrupo}/responsables")
	public void setResponsables(@PathVariable Integer idGrupo, @Valid @RequestBody GrupoResponsablesRequest req) {
		service.setResponsables(idGrupo, req);
	}

	@PostMapping("/rebalanceo")
	public GrupoRebalanceoResponse rebalanceo(@Valid @RequestBody GrupoRebalanceoRequest req) {
		return service.rebalanceo(req);
	}
}