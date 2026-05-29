package com.cona.capacitacion.service.sms;

import com.cona.capacitacion.model.SegSmsEnvio;
import com.cona.capacitacion.model.SegSmsEnvio.SmsEstado;
import com.cona.capacitacion.repository.ISegSmsEnvioRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SmsN8nService {

	private static final String N8N_WEBHOOK =
			"http://n8n.alamocapacitaciones.com:5678/webhook/sms-android";

	private final ISegSmsEnvioRepository smsRepo;
	private final JdbcTemplate jdbc;
	private final WebClient webClient;

	// ── DTOs ────────────────────────────────────────────────────────────────────

	public record SmsEnvioRequest(
			@NotNull Integer idRegistro,
			@NotBlank String plantilla,
			@NotBlank String mensaje,
			String imagen
	) {}

	public record SmsBulkRequest(
			@NotNull List<Integer> ids,
			@NotBlank String plantilla,
			@NotBlank String mensaje,
			String imagen
	) {}

	public record SmsAckRequest(
			@NotNull String id,
			String status,
			String detalle
	) {}

	// Payload que se envía a n8n
	record N8nPayload(String id, String dni, String numero, String mensaje,
	                  String plantilla, String imagen, String orden) {}

	// ── Envío individual ────────────────────────────────────────────────────────

	@Transactional
	public SegSmsEnvio enviar(SmsEnvioRequest req, Integer idAdmin) {
		String[] data = buscarTelefonoDni(req.idRegistro());
		String numero = data[0];
		String dni    = data[1];

		SegSmsEnvio sms = new SegSmsEnvio();
		sms.setIdRegistro(req.idRegistro());
		sms.setIdAdmin(idAdmin);
		sms.setNumero(numero);
		sms.setPlantilla(req.plantilla());
		sms.setMensaje(req.mensaje());
		sms.setImagen(req.imagen() != null ? req.imagen() : "");
		sms.setEstado(SmsEstado.PENDIENTE);
		smsRepo.save(sms);

		N8nPayload payload = new N8nPayload(
				String.valueOf(sms.getIdSmsEnvio()),
				dni, 
				numero, 
				req.mensaje(), 
				req.plantilla(),
				sms.getImagen(), 
				"texto_imagen"
		);

		try {
			ResponseEntity<String> resp = webClient.post()
					.uri(N8N_WEBHOOK)
					.bodyValue(payload)
					.retrieve()
					.toEntity(String.class)
					.block(Duration.ofSeconds(15));

			sms.setHttpStatus(resp != null ? resp.getStatusCode().value() : null);
			String body = (resp != null && resp.getBody() != null) ? resp.getBody() : null;
			sms.setN8nResponse(body != null ? body.substring(0, Math.min(200, body.length())) : null);
			sms.setEstado(SmsEstado.PENDIENTE);
			sms.setDateEnvio(LocalDateTime.now());
			sms.setIntentos(1);

		} catch (Exception ex) {
			sms.setEstado(SmsEstado.ERROR);
			String err = ex.getMessage();
			sms.setError(err != null ? err.substring(0, Math.min(500, err.length())) : "Error n8n");
		}
		smsRepo.save(sms);

		crearEventoEnvio(req.idRegistro(), idAdmin, sms);

		return sms;
	}

	// ── Envío bulk ──────────────────────────────────────────────────────────────

	@Transactional
	public Map<String, Object> bulkEnviar(SmsBulkRequest req, Integer idAdmin) {
		List<SegSmsEnvio> enviados = new ArrayList<>();
		List<N8nPayload> payloads = new ArrayList<>();

		int ok = 0;
		int fail = 0;

		for (Integer idRegistro : req.ids()) {
			try {
				String[] data = buscarTelefonoDni(idRegistro);
				String numero = data[0];
				String dni = data[1];

				SegSmsEnvio sms = new SegSmsEnvio();
				sms.setIdRegistro(idRegistro);
				sms.setIdAdmin(idAdmin);
				sms.setNumero(numero);
				sms.setPlantilla(req.plantilla());
				sms.setMensaje(req.mensaje());
				sms.setImagen(req.imagen() != null ? req.imagen() : "");
				sms.setEstado(SmsEstado.PENDIENTE);
				sms.setIntentos(1);
				smsRepo.save(sms);

				N8nPayload payload = new N8nPayload(String.valueOf(sms.getIdSmsEnvio()), dni, numero, req.mensaje(),
						req.plantilla(), sms.getImagen(), "texto_imagen");

				enviados.add(sms);
				payloads.add(payload);

			} catch (Exception ex) {
				fail++;
			}
		}

		if (payloads.isEmpty()) {
			return Map.of("ok", 0, "fail", fail);
		}

		try {
			ResponseEntity<String> resp = webClient.post().uri(N8N_WEBHOOK).bodyValue(payloads) // acá recién manda
																								// LISTA
					.retrieve().toEntity(String.class).block(Duration.ofSeconds(30));

			Integer httpStatus = resp != null ? resp.getStatusCode().value() : null;
			String body = (resp != null && resp.getBody() != null) ? resp.getBody() : null;
			String bodyCorto = body != null ? body.substring(0, Math.min(200, body.length())) : null;

			for (SegSmsEnvio sms : enviados) {
				sms.setHttpStatus(httpStatus);
				sms.setN8nResponse(bodyCorto);
				sms.setEstado(SmsEstado.PENDIENTE);
				sms.setDateEnvio(LocalDateTime.now());
				smsRepo.save(sms);

				crearEventoEnvio(sms.getIdRegistro(), idAdmin, sms);
				ok++;
			}

		} catch (Exception ex) {
			String err = ex.getMessage();
			String errCorto = err != null ? err.substring(0, Math.min(500, err.length())) : "Error n8n";

			for (SegSmsEnvio sms : enviados) {
				sms.setEstado(SmsEstado.ERROR);
				sms.setError(errCorto);
				smsRepo.save(sms);

				crearEventoEnvio(sms.getIdRegistro(), idAdmin, sms);
				fail++;
			}
		}

		return Map.of("ok", ok, "fail", fail);
	}

	// ── ACK de n8n ──────────────────────────────────────────────────────────────

	private SmsEstado resolverEstado(String status) {
		if (status == null) {
			return SmsEstado.ERROR;
		}

		switch (status.trim()) {
		case "Pending": return SmsEstado.PENDIENTE;
		case "Sent": return SmsEstado.ENVIADO;
		case "Delivered": return SmsEstado.CONFIRMADO;
		default: return SmsEstado.ERROR;
		}
	}

	@Transactional
	public void procesarAck(SmsAckRequest req) {
		Long idSms;
		try {
			idSms = Long.parseLong(req.id().trim());
		} catch (NumberFormatException e) {
			return;
		}

		SegSmsEnvio sms = smsRepo.findById(idSms).orElse(null);
		if (sms == null)
			return;

		SmsEstado nuevoEstado = resolverEstado(req.status());

		sms.setEstado(nuevoEstado);	
		
		
		if (nuevoEstado == SmsEstado.CONFIRMADO) {
			sms.setDateConfirmado(LocalDateTime.now());
		}

		
		
		if (nuevoEstado == SmsEstado.ERROR && req.detalle() != null) {
			String d = req.detalle();
			sms.setError(d.substring(0, Math.min(500, d.length())));
		} else if (nuevoEstado != SmsEstado.ERROR) {
			sms.setError(null);
		}

		smsRepo.save(sms);

		boolean ok = nuevoEstado != SmsEstado.ERROR;
		crearEventoAck(sms.getIdRegistro(), sms, ok, req.detalle());
	}

	// ── Historial ───────────────────────────────────────────────────────────────

	public List<SegSmsEnvio> listar(Integer idRegistro) {
		return smsRepo.findTop30ByIdRegistroOrderByDateCreateDesc(idRegistro);
	}

	// ── Helpers ─────────────────────────────────────────────────────────────────

	private String[] buscarTelefonoDni(Integer idRegistro) {
		return jdbc.queryForObject("""
				SELECT p.telefono, p.dni
				FROM tb_registro r
				JOIN tb_usuario u ON u.id_usuario = r.id_usuario
				JOIN tb_persona p ON p.id_persona = u.id_persona
				WHERE r.id_registro = ?
				""",
				(rs, rn) -> new String[]{ rs.getString("telefono"), rs.getString("dni") },
				idRegistro);
	}

	private void crearEventoEnvio(Integer idRegistro, Integer idAdmin, SegSmsEnvio sms) {
		boolean enviado = sms.getEstado() == SmsEstado.ENVIADO;
		String resultado = enviado ? "ENVIADO" : "FALLO";
		String detalle = "SMS " + sms.getPlantilla()
				+ " | id_sms: " + sms.getIdSmsEnvio()
				+ " | num: " + sms.getNumero()
				+ " | estado: " + sms.getEstado().name();

		jdbc.update("""
				INSERT INTO tb_evento_seguimiento
				(id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, fecha_evento, user_create)
				VALUES (?,?,?,?,?,?,?,?,NOW(),?)
				""",
				idRegistro, idAdmin, "SMS", "CONTACTO", "SMS", "SALIENTE", resultado, detalle, idAdmin);

		if (enviado) {
			jdbc.update("""
					UPDATE tb_seguimiento
					SET ultimo_contacto_dt = NOW(),
					    ultimo_evento_tipo = 'MENSAJE',
					    date_update = NOW(),
					    user_update = ?
					WHERE id_registro = ?
					""", idAdmin, idRegistro);
		}
	}

	private void crearEventoAck(Integer idRegistro, SegSmsEnvio sms, boolean ok, String detalle) {
		String resultado = ok ? "CONFIRMADO" : "FALLO";
		String det = ok
				? "Entrega confirmada | id_sms: " + sms.getIdSmsEnvio()
				: "Fallo entrega | id_sms: " + sms.getIdSmsEnvio() + (detalle != null ? " | " + detalle : "");

		jdbc.update("""
				INSERT INTO tb_evento_seguimiento
				(id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, fecha_evento, user_create)
				VALUES (?,?,?,?,?,?,?,?,NOW(),?)
				""",
				idRegistro, null, "SMS_ACK", "CONTACTO", "SMS", "ENTRANTE", resultado, det, null);
	}
}
