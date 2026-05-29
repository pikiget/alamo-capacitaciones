package com.cona.capacitacion.controller.api.sms;

import com.cona.capacitacion.model.SegSmsEnvio;
import com.cona.capacitacion.service.alamo.AlamoWebhookService;
import com.cona.capacitacion.service.sms.SmsN8nService;
import com.cona.capacitacion.service.sms.SmsN8nService.SmsBulkRequest;
import com.cona.capacitacion.service.sms.SmsN8nService.SmsEnvioRequest;
import com.cona.capacitacion.web.util.WebSessionUtil;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/seguimiento/sms")
@RequiredArgsConstructor
public class SmsEnvioController {

	private final WebSessionUtil     sessionUtil;
	private final SmsN8nService      smsService;
	private final AlamoWebhookService alamoWebhook;

	@PostMapping("/enviar")
	public ResponseEntity<?> enviar(@RequestBody SmsEnvioRequest req, HttpSession session) {
		if (!sessionUtil.isAdmin(session))
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		Integer idAdmin = sessionUtil.getUserId(session);
		SegSmsEnvio sms = smsService.enviar(req, idAdmin);

		alamoWebhook.enviarEvento(
				idAdmin, "MENSAJE", "SMS",
				sms.getEstado().name(),
				"SMS enviado",
				sms.getIdRegistro()
		);

		return ResponseEntity.ok(Map.of(
				"status",    "OK",
				"idSmsEnvio", sms.getIdSmsEnvio(),
				"estado",     sms.getEstado().name()
		));
	}

	@PostMapping("/bulk/enviar")
	public ResponseEntity<?> bulkEnviar(@RequestBody SmsBulkRequest req, HttpSession session) {
		if (!sessionUtil.isAdmin(session))
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		Integer idAdmin = sessionUtil.getUserId(session);
		Map<String, Object> result = smsService.bulkEnviar(req, idAdmin);

		Object totalObj = result.get("total");
		int total = totalObj instanceof Number n ? n.intValue() : 1;
		alamoWebhook.enviarEvento(
				idAdmin, "MENSAJE", "SMS",
				"ENVIADO_MASIVO",
				"Envío masivo: " + total + " mensajes",
				null
		);

		return ResponseEntity.ok(result);
	}

	@GetMapping("/{idRegistro}")
	public List<SegSmsEnvio> listar(@PathVariable Integer idRegistro, HttpSession session) {
		if (!sessionUtil.isAdmin(session))
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		return smsService.listar(idRegistro);
	}
}
