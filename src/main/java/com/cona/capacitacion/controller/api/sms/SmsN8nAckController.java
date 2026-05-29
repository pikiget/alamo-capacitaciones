package com.cona.capacitacion.controller.api.sms;

import com.cona.capacitacion.service.sms.SmsN8nService;
import com.cona.capacitacion.service.sms.SmsN8nService.SmsAckRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Endpoint público (sin sesión) para que n8n confirme la entrega de un SMS.
 * Agregado a la whitelist en SessionAuthFilter (/api/sms-n8n/**).
 */
@RestController
@RequestMapping("/api/sms-n8n")
@RequiredArgsConstructor
public class SmsN8nAckController {

	private final SmsN8nService smsService;

	@PostMapping("/ack")
	public ResponseEntity<Map<String, String>> ack(@RequestBody SmsAckRequest req) {
		smsService.procesarAck(req);
		return ResponseEntity.ok(Map.of("status", "ok"));
	}
}
