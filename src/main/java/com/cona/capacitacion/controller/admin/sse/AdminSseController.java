package com.cona.capacitacion.controller.admin.sse;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;

@Controller
public class AdminSseController {

	private final AdminSseBus bus;
	private final WebSessionUtil web;

	public AdminSseController(AdminSseBus bus, WebSessionUtil web) {
		this.bus = bus;
		this.web = web;
	}

	@GetMapping(value = "/api/admin/sse", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public ResponseEntity<SseEmitter> stream(HttpSession session) {
		if (web.getUserId(session) == null) return ResponseEntity.status(401).build();
		if (!web.isAdmin(session)) return ResponseEntity.status(403).build();
		
		return ResponseEntity.ok(bus.subscribe());
	}
}