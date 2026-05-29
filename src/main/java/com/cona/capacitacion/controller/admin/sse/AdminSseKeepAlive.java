package com.cona.capacitacion.controller.admin.sse;

import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
public class AdminSseKeepAlive {

	private final AdminSseBus bus;

	public AdminSseKeepAlive(AdminSseBus bus) {
		this.bus = bus;
	}

	@Scheduled(fixedRate = 20000) // cada 20s
	public void ping() {
		bus.keepAlive();
	}
}