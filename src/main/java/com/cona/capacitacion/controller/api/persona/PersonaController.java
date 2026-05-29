package com.cona.capacitacion.controller.api.persona;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.service.PersonaService;
import com.cona.capacitacion.service.alamo.AlamoWebhookService;
import com.cona.capacitacion.web.util.WebSessionUtil;


import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/persona")
@RequiredArgsConstructor
public class PersonaController {

	private final JdbcTemplate jdbc;
	private final WebSessionUtil sessionUtil;
	private final PersonaService personaService;
	private final WebSessionUtil web;
	private final AlamoWebhookService alamoWebhook;

	@PutMapping("/aportante")
	public ResponseEntity<?> actualizarAportante(@RequestBody Map<String, Object> body, HttpSession session) {

		Integer idAdmin = sessionUtil.getUserId(session);

		Integer idRegistro = (Integer) body.get("idRegistro");
		Boolean esAportante = (Boolean) body.get("esAportante");

		if (idRegistro == null) return ResponseEntity.badRequest().body("Falta idRegistro");
		if (esAportante == null) return ResponseEntity.badRequest().body("Falta esAportante");

		// 1) obtener id_persona desde idRegistro
		Integer idPersona = jdbc.queryForObject("""
				    SELECT p.id_persona
				    FROM tb_registro r
				    JOIN tb_usuario u ON u.id_usuario = r.id_usuario
				    JOIN tb_persona p ON p.id_persona = u.id_persona
				    WHERE r.id_registro = ?
				""", Integer.class, idRegistro);

		// 2) before (para registrar evento opcional)
		Boolean before = jdbc.queryForObject("SELECT es_aportante FROM tb_persona WHERE id_persona = ?", Boolean.class,
				idPersona);

		// 3) update
		jdbc.update("""
				    UPDATE tb_persona
				    SET es_aportante = ?
				    WHERE id_persona = ?
				""", esAportante, idPersona);

		// 4) (opcional) evento en tb_evento_seguimiento
		if (before != null && !before.equals(esAportante)) {
			String detalle = "Aportante: " + (before ? "SI" : "NO") + " → " + (esAportante ? "SI" : "NO");
			jdbc.update(
					"""
							  INSERT INTO tb_evento_seguimiento
							  (id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, fecha_evento, user_create)
							  VALUES (?,?,?,?,?,?,?,?,NOW(),?)
							""",
					idRegistro, idAdmin, "APORTANTE_ACTUALIZADO", "DOCUMENTO", "SISTEMA", "N_A", "CONFIRMADO",
					detalle, idAdmin);

			alamoWebhook.enviarEvento(idAdmin, "APORTANTE", null,
					esAportante ? "MARCADO" : "DESMARCADO",
					detalle, idRegistro);
		}

		return ResponseEntity.ok(Map.of("status", "OK", "idRegistro", idRegistro, "esAportante", esAportante));
	}

	@GetMapping("/find")
	public ResponseEntity<?> find(@RequestParam(required = false) String dni,
			@RequestParam(required = false) Integer idPersona, HttpSession session) {

		if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");
		
		try {
			return ResponseEntity.ok(personaService.findPersona(dni, idPersona));
		} catch (Exception e) {
			return ResponseEntity.status(404).body(e.getMessage());
		}
	}

}
