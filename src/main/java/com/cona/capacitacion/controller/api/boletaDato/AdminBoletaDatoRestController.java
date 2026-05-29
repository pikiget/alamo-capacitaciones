package com.cona.capacitacion.controller.api.boletaDato;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.cona.capacitacion.model.BoletaDato;
import com.cona.capacitacion.repository.IBoletaDatoRepository;
import com.cona.capacitacion.repository.IDocumentoRepository;
import com.cona.capacitacion.service.RucConsultaService;
import com.cona.capacitacion.service.RucConsultaService.RucApiResp;
import com.cona.capacitacion.service.alamo.AlamoWebhookService;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import java.util.Set;

@RestController
@RequestMapping("/admin/documentos/boleta")
public class AdminBoletaDatoRestController {

	private static final String TIPO_BOLETA = "BOLETA DE PAGO";

	private static final Set<String> CARGOS_VALIDOS = Set.of(
			"CAPATAZ", "MAESTRO", "OFICIAL", "OPERARIO", "PEÓN"
	);

	private final WebSessionUtil web;
	private final IDocumentoRepository documentoRepo;
	private final IBoletaDatoRepository boletaDatoRepo;
	private final RucConsultaService rucConsultaService;
	private final AlamoWebhookService alamoWebhook;

	public AdminBoletaDatoRestController(WebSessionUtil web, IDocumentoRepository documentoRepo,
			IBoletaDatoRepository boletaDatoRepo, RucConsultaService rucConsultaService,
			AlamoWebhookService alamoWebhook) {
		this.web = web;
		this.documentoRepo = documentoRepo;
		this.boletaDatoRepo = boletaDatoRepo;
		this.rucConsultaService = rucConsultaService;
		this.alamoWebhook = alamoWebhook;
	}

	public record BoletaDatoReq(String empresaNombre, String empresaNombreComercial, String empresaRuc,
			String empresaDireccion, String empresaEstado, String empresaCondicion, String empresaDepartamento,
			String empresaProvincia, String empresaDistrito, String empresaUbigeo, String empresaTelefono,
			String empresaCorreo, String empresaRepresentanteLegal, String boletaFecha, String boletaPeriodoInicio,
			String boletaPeriodoFin, BigDecimal montoAporteCona, String trabajadorCargo, String observacion) {
	}

	public record BoletaDatoResp(Integer idDocumento, boolean exists, String estadoDatos, String origenCarga,
			BigDecimal iaConfianza, String empresaNombre, String empresaNombreComercial, String empresaRuc,
			String empresaDireccion, String empresaEstado, String empresaCondicion, String empresaDepartamento,
			String empresaProvincia, String empresaDistrito, String empresaUbigeo, String empresaTelefono,
			String empresaCorreo, String empresaRepresentanteLegal, String boletaFecha, String boletaPeriodoInicio,
			String boletaPeriodoFin, BigDecimal montoAporteCona, String trabajadorCargo, String observacion,
			String dateCreate, String dateUpdate) {
	}

	@GetMapping("/{idDocumento}/datos")
	public ResponseEntity<?> getDatos(@PathVariable Integer idDocumento, HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		var doc = documentoRepo.findById(idDocumento).orElse(null);
		if (doc == null) return ResponseEntity.notFound().build();

		if (doc.getTipoDocumento() == null
				|| doc.getTipoDocumento().getDescripcion() == null
				|| !TIPO_BOLETA.equalsIgnoreCase(doc.getTipoDocumento().getDescripcion())) {
			return ResponseEntity.badRequest().body("El documento no es BOLETA DE PAGO");
		}

		var opt = boletaDatoRepo.findById(idDocumento);
		if (opt.isEmpty()) {
			return ResponseEntity.ok(new BoletaDatoResp(
					idDocumento,
					false,
					"INCOMPLETO",
					"MANUAL",
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null,
					null
			));
		}

		var bd = opt.get();
		return ResponseEntity.ok(toResp(bd, true));
	}

	@Transactional
	@PostMapping("/{idDocumento}/datos")
	public ResponseEntity<?> upsertDatos(@PathVariable Integer idDocumento, @RequestBody BoletaDatoReq req, HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

		Integer adminId = web.getUserId(session);
		if (adminId == null) return ResponseEntity.status(401).body("No autenticado");

		var doc = documentoRepo.findById(idDocumento).orElse(null);
		if (doc == null) return ResponseEntity.notFound().build();

		if (doc.getTipoDocumento() == null
				|| doc.getTipoDocumento().getDescripcion() == null
				|| !TIPO_BOLETA.equalsIgnoreCase(doc.getTipoDocumento().getDescripcion())) {
			return ResponseEntity.badRequest().body("El documento no es BOLETA DE PAGO");
		}

		BoletaDato bd = boletaDatoRepo.findById(idDocumento).orElseGet(() -> {
			BoletaDato x = new BoletaDato();
			x.setDocumento(doc);
			x.setOrigenCarga(BoletaDato.OrigenCarga.MANUAL);
			x.setUserCreate(adminId);
			return x;
		});

		String ruc = cleanDigits(req.empresaRuc());
		if (ruc != null && !ruc.isBlank() && !ruc.matches("\\d{11}")) {
			return ResponseEntity.badRequest().body("RUC inválido (debe tener 11 dígitos)");
		}

		LocalDate fecha = parseDate(req.boletaFecha(), "boletaFecha");
		if (fecha == null && hasText(req.boletaFecha())) {
			return ResponseEntity.badRequest().body("boletaFecha inválida (usa yyyy-MM-dd)");
		}

		LocalDate periodoInicio = parseDate(req.boletaPeriodoInicio(), "boletaPeriodoInicio");
		if (periodoInicio == null && hasText(req.boletaPeriodoInicio())) {
			return ResponseEntity.badRequest().body("boletaPeriodoInicio inválido (usa yyyy-MM-dd)");
		}

		LocalDate periodoFin = parseDate(req.boletaPeriodoFin(), "boletaPeriodoFin");
		if (periodoFin == null && hasText(req.boletaPeriodoFin())) {
			return ResponseEntity.badRequest().body("boletaPeriodoFin inválido (usa yyyy-MM-dd)");
		}

		if (periodoInicio != null && periodoFin != null && periodoInicio.isAfter(periodoFin)) {
			return ResponseEntity.badRequest().body("El periodo es inválido: la fecha de inicio no puede ser mayor que la fecha fin");
		}

		String cargo = normalizeCargo(req.trabajadorCargo());
		if (cargo != null && !CARGOS_VALIDOS.contains(cargo)) {
			return ResponseEntity.badRequest().body("Cargo inválido. Valores permitidos: CAPATAZ, MAESTRO, OFICIAL, OPERARIO, PEÓN");
		}

		String correo = trimOrNull(req.empresaCorreo());
		if (correo != null && !correo.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$")) {
			return ResponseEntity.badRequest().body("Correo inválido.");
		}
		
		bd.setEmpresaNombre(trimOrNull(req.empresaNombre()));

		bd.setEmpresaNombreComercial(trimOrNull(req.empresaNombreComercial()));
		bd.setEmpresaRuc(trimOrNull(ruc));
		bd.setEmpresaDireccion(trimOrNull(req.empresaDireccion()));
		bd.setEmpresaEstado(trimOrNull(req.empresaEstado()));
		bd.setEmpresaCondicion(trimOrNull(req.empresaCondicion()));
		bd.setEmpresaDepartamento(trimOrNull(req.empresaDepartamento()));
		bd.setEmpresaProvincia(trimOrNull(req.empresaProvincia()));
		bd.setEmpresaDistrito(trimOrNull(req.empresaDistrito()));
		bd.setEmpresaUbigeo(trimOrNull(req.empresaUbigeo()));
		
		bd.setEmpresaTelefono(trimOrNull(req.empresaTelefono()));
		bd.setEmpresaCorreo(trimOrNull(req.empresaCorreo()));
		bd.setEmpresaRepresentanteLegal(trimOrNull(req.empresaRepresentanteLegal()));
		
		bd.setBoletaFecha(fecha);
		bd.setBoletaPeriodoInicio(periodoInicio);
		bd.setBoletaPeriodoFin(periodoFin);

		bd.setMontoAporteCona(req.montoAporteCona());
		bd.setTrabajadorCargo(cargo);

		bd.setObservacion(trimOrNull(req.observacion()));
		bd.setUserUpdate(adminId);

		bd.setEstadoDatos(calcularEstadoDatos(bd));

		boletaDatoRepo.save(bd);

		alamoWebhook.enviarEvento(
				adminId, "BOLETA", null,
				bd.getEstadoDatos().name(),
				"Boleta doc#" + idDocumento + (bd.getEmpresaNombre() != null ? " – " + bd.getEmpresaNombre() : ""),
				null
		);

		return ResponseEntity.ok(Map.of("ok", true, "data", toResp(bd, true)));
	}

	
	@GetMapping("/consultar-ruc/{ruc}")
	public ResponseEntity<?> consultarRuc(@PathVariable String ruc, HttpSession session) {
		
		if (!web.isAdmin(session)) {
			return ResponseEntity.status(403).body("No autorizado");
		}

		try {
			RucApiResp data = rucConsultaService.consultarRuc(ruc);
			return ResponseEntity.ok(data);
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(e.getMessage());
		} catch (Exception e) {
			return ResponseEntity.internalServerError().body("No se pudo consultar el RUC");
		}
	}
	
	
	private BoletaDato.EstadoDatos calcularEstadoDatos(BoletaDato bd) {
		boolean okEmpresa = bd.getEmpresaNombre() != null && !bd.getEmpresaNombre().isBlank();
		boolean okRuc = bd.getEmpresaRuc() != null && bd.getEmpresaRuc().matches("\\d{11}");
		boolean okFecha = bd.getBoletaFecha() != null;
		boolean okMonto = bd.getMontoAporteCona() != null;

		return (okEmpresa && okRuc && okFecha && okMonto)
				? BoletaDato.EstadoDatos.COMPLETO
				: BoletaDato.EstadoDatos.INCOMPLETO;
	}

	private BoletaDatoResp toResp(BoletaDato bd, boolean exists) {
		String fecha = (bd.getBoletaFecha() != null) ? bd.getBoletaFecha().toString() : null;
		String periodoInicio = (bd.getBoletaPeriodoInicio() != null) ? bd.getBoletaPeriodoInicio().toString() : null;
		String periodoFin = (bd.getBoletaPeriodoFin() != null) ? bd.getBoletaPeriodoFin().toString() : null;
		String dc = (bd.getDateCreate() != null) ? bd.getDateCreate().toString() : null;
		String du = (bd.getDateUpdate() != null) ? bd.getDateUpdate().toString() : null;

		return new BoletaDatoResp(
				bd.getIdDocumento(),
				exists,
				String.valueOf(bd.getEstadoDatos()),
				String.valueOf(bd.getOrigenCarga()),
				bd.getIaConfianza(),
				bd.getEmpresaNombre(),
				bd.getEmpresaNombreComercial(),
				bd.getEmpresaRuc(),
				bd.getEmpresaDireccion(),
				bd.getEmpresaEstado(),
				bd.getEmpresaCondicion(),
				bd.getEmpresaDepartamento(),
				bd.getEmpresaProvincia(),
				bd.getEmpresaDistrito(),
				bd.getEmpresaUbigeo(),
				bd.getEmpresaTelefono(),
				bd.getEmpresaCorreo(),
				bd.getEmpresaRepresentanteLegal(),
				fecha,
				periodoInicio,
				periodoFin,
				bd.getMontoAporteCona(),
				bd.getTrabajadorCargo(),
				bd.getObservacion(),
				dc,
				du
		);
	}

	private static String trimOrNull(String s) {
		if (s == null) return null;
		String t = s.trim();
		return t.isEmpty() ? null : t;
	}

	private static String cleanDigits(String s) {
		if (s == null) return null;
		return s.replaceAll("[^0-9]", "");
	}

	private static boolean hasText(String s) {
		return s != null && !s.trim().isEmpty();
	}

	private static LocalDate parseDate(String value, String fieldName) {
		if (!hasText(value)) return null;
		try {
			return LocalDate.parse(value.trim(), DateTimeFormatter.ISO_DATE);
		} catch (Exception e) {
			return null;
		}
	}

	private static String normalizeCargo(String cargo) {
		String val = trimOrNull(cargo);
		return val != null ? val.toUpperCase() : null;
	}
}
