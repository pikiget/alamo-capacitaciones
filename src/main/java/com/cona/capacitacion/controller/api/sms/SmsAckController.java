package com.cona.capacitacion.controller.api.sms;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.web.bind.annotation.*;

import com.cona.capacitacion.model.SmsOutbox.SmsEstado;
import com.cona.capacitacion.repository.SmsOutboxRepository;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/sms")
@RequiredArgsConstructor
public class SmsAckController {

	private final SmsOutboxRepository smsRepo;
	private static final DateTimeFormatter GMT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	@GetMapping("/ack")
	public String ack(@RequestParam(required = false) String acklevel, @RequestParam(required = false) String msisdn,
			@RequestParam(required = false) String status, @RequestParam(required = false) String desc,
			@RequestParam(required = false) String subid,
			@RequestParam(required = false, name = "timestamp") String timestampGmt) {
		
		if (subid == null || subid.isBlank()) return "ok";

		// buscamos por provider_subid (el subid que devuelve LabsMobile)
		var opt = smsRepo.findAll().stream().filter(x -> subid.equals(x.getProviderSubid())).findFirst();

		if (opt.isEmpty()) return "ok";
		
		var s = opt.get();
		s.setAcklevel(acklevel);
		s.setAckStatus(status);
		s.setAckDesc(desc);

		if (timestampGmt != null && !timestampGmt.isBlank()) {
			try {
				s.setAckTimestampGmt(LocalDateTime.parse(timestampGmt, GMT_FMT));
			} catch (Exception ignore) {
			}
		}

		// Mapeo de estado final (simple)
		String d = (desc == null ? "" : desc.toUpperCase());
		String st = (status == null ? "" : status.toLowerCase());
		String lvl = (acklevel == null ? "" : acklevel.toLowerCase());

		if ("ok".equals(st) && "handset".equals(lvl) && ("DELIVRD".equals(d) || "DELIVERED".equals(d))) {
			s.setEstado(SmsEstado.ENTREGADO);
		} else if ("ko".equals(st) || "error".equals(lvl)) {
			s.setEstado(mapDescToEstado(d));
		}

		smsRepo.save(s);
		return "ok";
	}

	private SmsEstado mapDescToEstado(String d) {
		return switch (d) {
		case "BLOCKED" -> SmsEstado.BLOQUEADO;
		case "EXPIRED" -> SmsEstado.EXPIRADO;
		case "REJECTD" -> SmsEstado.RECHAZADO;
		case "UNDELIV" -> SmsEstado.UNDELIV;
		default -> SmsEstado.UNKNOWN;
		};
	}
}