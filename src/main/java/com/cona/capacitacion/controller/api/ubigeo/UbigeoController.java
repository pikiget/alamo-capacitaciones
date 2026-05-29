package com.cona.capacitacion.controller.api.ubigeo;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.repository.IDepartamentoRepository;
import com.cona.capacitacion.repository.IDistritoRepository;
import com.cona.capacitacion.repository.IProvinciaRepository;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/ubigeo")
@RequiredArgsConstructor
public class UbigeoController {

	private final WebSessionUtil web;
	private final IDepartamentoRepository depRepo;
	private final IProvinciaRepository provRepo;
	private final IDistritoRepository distRepo;

	public record DepDTO(Integer idDepartamento, String codigoUbigeo, String nombre) {
	}

	public record ProvDTO(Integer idProvincia, String codigoUbigeo, String nombre, Integer idDepartamento,
			String departamento) {
	}

	public record DistDTO(Integer idDistrito, String codigoUbigeo, String nombre, Integer idProvincia) {
	}

	@GetMapping("/departamentos")
	public ResponseEntity<?> departamentos(HttpSession session) {
		if (!web.isAdmin(session))
			return ResponseEntity.status(403).body("No autorizado");

		var list = depRepo.listarDepartamentos().stream()
				.map(d -> new DepDTO(d.getIdDepartamento(), d.getCodigoUbigeo(), d.getNombreDepartamento())).toList();

		return ResponseEntity.ok(list);
	}

	// Para el combo encadenado (ADMIN)
	@GetMapping("/departamentos/{idDepartamento}/provincias")
	public ResponseEntity<?> provinciasPorDep(@PathVariable Integer idDepartamento, HttpSession session) {
		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		var rows = provRepo.listarPorDepartamentoRaw(idDepartamento);

		var list = rows.stream().map(r -> new ProvDTO(((Number) r[0]).intValue(), // id_provincia
				(String) r[1], // codigo_ubigeo
				(String) r[2], // nombre_provincia
				((Number) r[3]).intValue(), // id_departamento
				null // departamento (no necesario aquí)
		)).toList();

		return ResponseEntity.ok(list);
	}

	@GetMapping("/provincias/{idProvincia}/distritos")
	public ResponseEntity<?> distritosPorProv(@PathVariable Integer idProvincia, HttpSession session) {
		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		var rows = distRepo.listarPorProvinciaRaw(idProvincia);

		var list = rows.stream().map(r -> new DistDTO(((Number) r[0]).intValue(), // id_distrito
				(String) r[1], // codigo_ubigeo
				(String) r[2], // nombre_distrito
				((Number) r[3]).intValue() // id_provincia
		)).toList();

		return ResponseEntity.ok(list);
	}

	// Útil para buscador rápido (trae provincia + departamento)
	@GetMapping("/provincias")
	public ResponseEntity<?> provinciasConDep(HttpSession session) {

		if (!web.isAdmin(session))
			return ResponseEntity.status(403).body("No autorizado");

		var rows = provRepo.listarProvinciasConDepartamento();
		var list = rows.stream().map(r -> new ProvDTO(((Number) r[0]).intValue(), // id_provincia
				(String) r[1], // codigo_ubigeo
				(String) r[2], // nombre_provincia
				((Number) r[3]).intValue(), // id_departamento
				(String) r[4] // nombre_departamento
		)).toList();

		return ResponseEntity.ok(list);
	}

	// =============================
	// ✅ PUBLIC UBIGEO (login/registro)
	// =============================
	@GetMapping("/public/departamentos")
	public ResponseEntity<?> publicDepartamentos() {
		var list = depRepo.listarDepartamentos().stream()
				.map(d -> new DepDTO(d.getIdDepartamento(), d.getCodigoUbigeo(), d.getNombreDepartamento())).toList();
		return ResponseEntity.ok(list);
	}

	@GetMapping("/public/departamentos/{idDepartamento}/provincias")
	public ResponseEntity<?> publicProvinciasPorDep(@PathVariable Integer idDepartamento) {

		var rows = provRepo.listarPorDepartamentoRaw(idDepartamento);

		var list = rows.stream().map(r -> new ProvDTO(((Number) r[0]).intValue(), // id_provincia
				(String) r[1], // codigo_ubigeo
				(String) r[2], // nombre_provincia
				((Number) r[3]).intValue(), // id_departamento
				null // departamento (no necesario en public)
		)).toList();

		return ResponseEntity.ok(list);
	}

	@GetMapping("/public/provincias/{idProvincia}/distritos")
	public ResponseEntity<?> publicDistritosPorProv(@PathVariable Integer idProvincia) {

		var rows = distRepo.listarPorProvinciaRaw(idProvincia);

		var list = rows.stream().map(r -> new DistDTO(((Number) r[0]).intValue(), // id_distrito
				(String) r[1], // codigo_ubigeo
				(String) r[2], // nombre_distrito
				((Number) r[3]).intValue() // id_provincia
		)).toList();

		return ResponseEntity.ok(list);
	}

}