package com.cona.capacitacion.web.util;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Data
@Component
@ConfigurationProperties(prefix = "sendgrid")

public class SendGridProps {
	
	private String apiKey;
	private Map<String, Sender> senders = new HashMap<>();

	@Data
	public static class Sender {
		private String fromEmail;
		private String fromName;
	}

	public Sender senderOrThrow(String key) {
		Sender s = senders.get(key);
		if (s == null || s.getFromEmail() == null || s.getFromEmail().isBlank()) {
			throw new IllegalArgumentException("Sender SendGrid no configurado: " + key);
		}
		return s;
	}
}