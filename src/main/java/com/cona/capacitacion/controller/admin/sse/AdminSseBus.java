package com.cona.capacitacion.controller.admin.sse;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
public class AdminSseBus {

	// 0 = sin timeout (ojo con proxies), o usa 30 min
	private static final long EMITTER_TIMEOUT_MS = 0L;

	private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

	public SseEmitter subscribe() {
		SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);

		emitters.add(emitter);

		emitter.onCompletion(() -> emitters.remove(emitter));
		emitter.onTimeout(() -> emitters.remove(emitter));
		emitter.onError((ex) -> emitters.remove(emitter));

		// Evento inicial para confirmar conexión
		try {
			emitter.send(SseEmitter.event().name("hello")
					.data(Map.of("ok", true, "at", OffsetDateTime.now().toString()), MediaType.APPLICATION_JSON));
		} catch (IOException e) {
			emitters.remove(emitter);
		}

		return emitter;
	}

	public void publish(AdminSseEvent evt) {
		for (SseEmitter emitter : emitters) {
			try {
				emitter.send(SseEmitter.event().name(evt.type()).data(evt)); // sin MediaType también va OK
			} catch (Exception ex) {
				try {
					emitter.complete();
				} catch (Exception ignore) {
				}
				emitters.remove(emitter);
			}
		}
	}

	public void keepAlive() {
		for (SseEmitter emitter : emitters) {
			try {
				emitter.send(SseEmitter.event().name("keepalive").data("ok"));
			} catch (Exception ex) {
				try {
					emitter.complete();
				} catch (Exception ignore) {
				}
				emitters.remove(emitter);
			}
		}
	}
}