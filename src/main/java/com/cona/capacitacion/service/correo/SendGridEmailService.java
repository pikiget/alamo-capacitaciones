package com.cona.capacitacion.service.correo;

import com.cona.capacitacion.dto.correo.EmailAttachment;
import com.cona.capacitacion.web.util.SendGridProps;
import com.sendgrid.*;
import com.sendgrid.helpers.mail.Mail;
import com.sendgrid.helpers.mail.objects.Attachments;
import com.sendgrid.helpers.mail.objects.Content;
import com.sendgrid.helpers.mail.objects.Email;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SendGridEmailService {

	private final SendGridProps props;

	public record SendResult(int httpStatus, String providerId) {
	}

	public SendResult enviarEmailConResultado(String senderKey, String to, String subject, String bodyText) throws IOException {

		var sender = props.senderOrThrow(senderKey);

		Email from = new Email(sender.getFromEmail(), sender.getFromName());
		Email destinatario = new Email(to);

		Content content = new Content("text/plain", bodyText);
		Mail mail = new Mail(from, subject, destinatario, content);

		SendGrid sg = new SendGrid(props.getApiKey());
		Request request = new Request();
		request.setMethod(Method.POST);
		request.setEndpoint("mail/send");
		request.setBody(mail.build());

		Response response = sg.api(request);

		if (response.getStatusCode() != 202) {
			throw new IOException("SendGrid error: HTTP " + response.getStatusCode() + " - " + response.getBody());
		}

		String msgId = (response.getHeaders() != null) ? response.getHeaders().get("X-Message-Id") : null;
		return new SendResult(response.getStatusCode(), msgId);
	}

	// ✅ 2) MÉTODO NUEVO (HTML + ADJUNTOS)
	public SendResult enviarEmailConResultado(String senderKey, String to, String subject, String body, boolean isHtml, List<EmailAttachment> attachments) throws IOException {

		var sender = props.senderOrThrow(senderKey);

		Email from = new Email(
				sender.getFromEmail(), sender.getFromName()
		);
		Email destinatario = new Email(to);

		Content content = new Content(isHtml ? "text/html" : "text/plain", body);

		Mail mail = new Mail(from, subject, destinatario, content);

		if (attachments != null) {
			for (EmailAttachment a : attachments) {
				var att = new Attachments();
				att.setContent(Base64.getEncoder().encodeToString(a.bytes()));
				att.setType(a.contentType());
				att.setFilename(a.filename());

				String disp = (a.disposition() == null || a.disposition().isBlank()) ? "attachment" : a.disposition();
				att.setDisposition(disp);

				if ("inline".equalsIgnoreCase(disp)) {
					if (a.contentId() == null || a.contentId().isBlank()) {
						throw new IllegalArgumentException("contentId es obligatorio si disposition=inline");
					}
					
					att.setContentId(a.contentId());
				}

				mail.addAttachments(att);
			}
		}

		SendGrid sg = new SendGrid(props.getApiKey());
		Request request = new Request();
		request.setMethod(Method.POST);
		request.setEndpoint("mail/send");
		request.setBody(mail.build());

		Response response = sg.api(request);

		if (response.getStatusCode() != 202) {
			throw new IOException("SendGrid error: HTTP " + response.getStatusCode() + " - " + response.getBody());
		}

		String msgId = (response.getHeaders() != null) ? response.getHeaders().get("X-Message-Id") : null;
		return new SendResult(response.getStatusCode(), msgId);
	}

	/**
	 * Igual que el método con adjuntos pero permite pasar cabeceras RFC adicionales
	 * (Message-ID, In-Reply-To, References).
	 * Se usa exclusivamente desde el módulo de bandeja de correo.
	 */
	public SendResult enviarEmailConResultado(
			String senderKey,
			String to,
			String subject,
			String body,
			boolean isHtml,
			List<EmailAttachment> attachments,
			Map<String, String> extraHeaders) throws IOException {

		var sender = props.senderOrThrow(senderKey);

		Email from = new Email(sender.getFromEmail(), sender.getFromName());
		Email destinatario = new Email(to);
		Content content = new Content(isHtml ? "text/html" : "text/plain", body);
		Mail mail = new Mail(from, subject, destinatario, content);

		// Cabeceras RFC para mantener el hilo IMAP
		if (extraHeaders != null) {
		    extraHeaders.forEach((key, value) -> mail.addHeader(key, value));
		}

		if (attachments != null) {
			for (EmailAttachment a : attachments) {
				var att = new Attachments();
				att.setContent(Base64.getEncoder().encodeToString(a.bytes()));
				att.setType(a.contentType());
				att.setFilename(a.filename());
				String disp = (a.disposition() == null || a.disposition().isBlank()) ? "attachment" : a.disposition();
				att.setDisposition(disp);
				if ("inline".equalsIgnoreCase(disp)) {
					if (a.contentId() == null || a.contentId().isBlank()) throw new IllegalArgumentException("contentId obligatorio para disposition=inline");
					att.setContentId(a.contentId());
				}
				mail.addAttachments(att);
			}
		}

		SendGrid sg = new SendGrid(props.getApiKey());
		Request request = new Request();
		request.setMethod(Method.POST);
		request.setEndpoint("mail/send");
		request.setBody(mail.build());

		Response response = sg.api(request);

		if (response.getStatusCode() != 202) {
			throw new IOException("SendGrid error: HTTP " + response.getStatusCode() + " - " + response.getBody());
		}

		String msgId = (response.getHeaders() != null) ? response.getHeaders().get("X-Message-Id") : null;
		return new SendResult(response.getStatusCode(), msgId);
	}

}