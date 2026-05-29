package com.cona.capacitacion.controller.admin.imports;

import java.io.IOException;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.cona.capacitacion.service.ImportPreregistroService;
import com.cona.capacitacion.service.ImportPreregistroService.ImportProcessResult;
import com.cona.capacitacion.web.util.WebSessionUtil;
import org.springframework.http.MediaType;

import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/admin/import")
public class AdminImportController {

	private final ImportPreregistroService service;
	private final WebSessionUtil sessionUtil;

	public AdminImportController(ImportPreregistroService service, WebSessionUtil sessionUtil) {
		this.service = service;
		this.sessionUtil = sessionUtil;
	}

	public record ApiResp(boolean ok, String message, Object data) {
		public static ApiResp ok(String msg, Object data) {
			return new ApiResp(true, msg, data);
		}

		public static ApiResp fail(String msg, Object data) {
			return new ApiResp(false, msg, data);
		}
	}

	
	@PostMapping(value = "/staging", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ApiResp uploadToStaging(@RequestParam("file") MultipartFile file, HttpSession session) throws IOException {

	  if (!sessionUtil.isAdmin(session)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
	  Integer adminId = sessionUtil.getUserId(session);
	  if (adminId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);

	  var r = service.crearLoteYCargarStaging(adminId, file);

	  return ApiResp.ok("Staging cargado correctamente.", Map.of(
	      "idLote", r.idLote(),
	      "insertadas", r.insertadas()
	  ));
	}

	
	@GetMapping("/lotes/{idLote}/resumen")
	public ApiResp resumen(@PathVariable long idLote, HttpSession session) {
		
		if (!sessionUtil.isAdmin(session)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		return ApiResp.ok("Resumen obtenido.", service.getResumen(idLote));
	}

	@GetMapping("/lotes/{idLote}/errores")
	public ApiResp errores(@PathVariable long idLote, HttpSession session) {
		
		if (!sessionUtil.isAdmin(session)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		return ApiResp.ok("Errores obtenidos.", service.getErrores(idLote, 200));
	}

	
	@GetMapping("/lotes/{idLote}/duplicados")
	public ApiResp duplicados(@PathVariable long idLote, HttpSession session) {

		if (!sessionUtil.isAdmin(session)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		return ApiResp.ok("Duplicados obtenidos.", service.getDuplicados(idLote, 500));
	}

	@PostMapping("/lotes/{idLote}/procesar")
	public ApiResp procesar(@PathVariable long idLote, HttpSession session) {
		
		if (!sessionUtil.isAdmin(session)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);

		Integer adminId = sessionUtil.getUserId(session);
		if (adminId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);

		ImportProcessResult r = service.procesarLote(idLote, adminId);

		return ApiResp.ok("Lote procesado correctamente.", Map.of("idLote", idLote, "registrosCreados", r.registrosCreados(), "seguimientosCreados", r.seguimientosCreados()));
	}
	
	
	@GetMapping(value = "/plantilla.csv", produces = "text/csv")
	public String plantilla(HttpSession session) {
		
	  if (!sessionUtil.isAdmin(session)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);

	  return "created_time;procedencia;boleta_pago;curso;cargo;nombres;apellidos;dni;correo;telefono;province;city;campania;anio\n";
	}
	
	
	@GetMapping("/lotes")
	public ApiResp lotes(@RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "true") boolean soloCargados, HttpSession session) {
		if (!sessionUtil.isAdmin(session)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		return ApiResp.ok("Lotes obtenidos.", service.listarLotes(limit, soloCargados));
	}

	// ── Cursos del lote ───────────────────────────────────────────────────────

	/**
	 * Devuelve los cursos distintos del staging de un lote, indicando si ya
	 * existen en tb_curso o serían cursos nuevos.
	 * El admin puede usarlo para detectar qué aliases necesita registrar
	 * antes de llamar a /procesar.
	 */
	@GetMapping("/lotes/{idLote}/cursos")
	public ApiResp cursosDelLote(@PathVariable long idLote, HttpSession session) {
		if (!sessionUtil.isAdmin(session)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		return ApiResp.ok("Cursos del lote obtenidos.", service.getCursosDelLote(idLote));
	}

	// ── Gestión de aliases ────────────────────────────────────────────────────

	/** Lista todos los aliases de cursos registrados. */
	@GetMapping("/cursos-alias")
	public ApiResp listarAliases(HttpSession session) {
		if (!sessionUtil.isAdmin(session)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		return ApiResp.ok("Aliases obtenidos.", service.listarAliases());
	}

	/**
	 * Crea (o actualiza) un alias de curso.
	 * Body: { "patron": "lect planos", "idCurso": 7 }
	 */
	@PostMapping("/cursos-alias")
	public ApiResp crearAlias(@RequestBody Map<String, Object> body, HttpSession session) {
		if (!sessionUtil.isAdmin(session)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		Integer adminId = sessionUtil.getUserId(session);
		if (adminId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);

		String patron = (String) body.get("patron");
		Integer idCurso = body.get("idCurso") instanceof Number n ? n.intValue() : null;
		if (patron == null || idCurso == null)
			return ApiResp.fail("Faltan campos: patron, idCurso.", null);

		service.crearAlias(patron, idCurso, adminId);
		return ApiResp.ok("Alias registrado correctamente.", null);
	}

	/** Elimina un alias por su id. */
	@DeleteMapping("/cursos-alias/{idAlias}")
	public ApiResp eliminarAlias(@PathVariable int idAlias, HttpSession session) {
		if (!sessionUtil.isAdmin(session)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		service.eliminarAlias(idAlias);
		return ApiResp.ok("Alias eliminado.", null);
	}

}
