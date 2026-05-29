package com.cona.capacitacion.service;

import com.cona.capacitacion.dto.correo.EmailAttachment;
import com.cona.capacitacion.model.MensajeEnvio;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.IMensajeEnvioRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.correo.SendGridEmailService;
import com.cona.capacitacion.service.correo.SendGridEmailService.SendResult;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MensajeEnvioService {

	private final IMensajeEnvioRepository mensajeRepo;
	private final IUsuarioRepository usuarioRepo;
	private final SendGridEmailService sendGrid;

	// ==========================================
	// Crear mensaje (estado PENDIENTE)
	// ==========================================
	@Transactional
	public MensajeEnvio crearMensaje(Integer idPersona, String asunto, String cuerpo) {

		if (idPersona == null) {
			throw new IllegalArgumentException("idPersona es obligatorio");
		}

		if (cuerpo == null || cuerpo.trim().isEmpty()) {
			throw new IllegalArgumentException("El cuerpo del mensaje no puede estar vacío");
		}

		// 1️⃣ Buscar usuario por id_persona
		Usuario usuario = usuarioRepo.findByPersona_IdPersona(idPersona).orElseThrow(() -> new IllegalArgumentException("No existe usuario vinculado a esa persona"));

		if (usuario.getCorreo() == null || usuario.getCorreo().isBlank()) {
			throw new IllegalArgumentException("El usuario no tiene correo registrado");
		}

		// 2️⃣ Crear entidad
		MensajeEnvio mensaje = MensajeEnvio.builder().usuario(usuario).correo(usuario.getCorreo().trim()).asunto(asunto)
				.cuerpo(cuerpo.trim()).canal("EMAIL").estado("PENDIENTE").dateCreate(LocalDateTime.now()).build();

		// 3️⃣ Guardar
		return mensajeRepo.save(mensaje);
	}

	// ==========================================
	// Marcar como enviado (cuando uses SendGrid)
	// ==========================================
	@Transactional
	public void marcarComoEnviado(Long idMensaje) {

		MensajeEnvio mensaje = mensajeRepo.findById(idMensaje).orElseThrow(() -> new IllegalArgumentException("Mensaje no existe"));

		mensaje.setEstado("ENVIADO");
		mensaje.setDateEnvio(LocalDateTime.now());

		mensajeRepo.save(mensaje);
	}

	@Transactional
	public String enviarAhoraReturnEstado(Long idMensaje) {
		MensajeEnvio msg = mensajeRepo.findById(idMensaje).orElseThrow(() -> new IllegalArgumentException("Mensaje no existe"));

		msg.setEstado("ENVIANDO");
		msg.setIntentos((msg.getIntentos() == null ? 0 : msg.getIntentos()) + 1);
		msg.setDateUltimoIntento(LocalDateTime.now());
		msg.setError(null);
		mensajeRepo.save(msg);

		try {
			SendResult r = sendGrid.enviarEmailConResultado("CAMPANIA", msg.getCorreo(), msg.getAsunto(), msg.getCuerpo());
			msg.setEstado("ENVIADO");
			msg.setDateEnvio(LocalDateTime.now());
			msg.setHttpStatus(r.httpStatus());
			msg.setProviderId(r.providerId());
		} catch (Exception e) {
			msg.setEstado("ERROR");
			msg.setError(e.getMessage());
		}

		mensajeRepo.save(msg);
		return msg.getEstado();
	}
	
	
	@Transactional
	public String enviarAhoraReturnEstadoConAdjuntos(Long idMensaje, List<EmailAttachment> attachments) {

		MensajeEnvio msg = mensajeRepo.findById(idMensaje)
				.orElseThrow(() -> new IllegalArgumentException("Mensaje no existe"));

		msg.setEstado("ENVIANDO");
		msg.setIntentos((msg.getIntentos() == null ? 0 : msg.getIntentos()) + 1);
		msg.setDateUltimoIntento(LocalDateTime.now());
		msg.setError(null);
		mensajeRepo.save(msg);

		try {
			var r = sendGrid.enviarEmailConResultado("CAMPANIA", msg.getCorreo(), msg.getAsunto(), msg.getCuerpo(),
					false, // isHtml (cámbialo si quieres)
					attachments);

			msg.setEstado("ENVIADO");
			msg.setDateEnvio(LocalDateTime.now());
			msg.setHttpStatus(r.httpStatus());
			msg.setProviderId(r.providerId());

		} catch (Exception e) {
			msg.setEstado("ERROR");
			msg.setError(e.getMessage());
		}

		mensajeRepo.save(msg);
		return msg.getEstado();
	}

	// ==========================================
	// Marcar error
	// ==========================================
	@Transactional
	public void marcarError(Long idMensaje, String error) {

		MensajeEnvio mensaje = mensajeRepo.findById(idMensaje).orElseThrow(() -> new IllegalArgumentException("Mensaje no existe"));

		mensaje.setEstado("ERROR");
		mensaje.setError(error);

		mensajeRepo.save(mensaje);
	}

	@Transactional(readOnly = true)
	public MensajeEnvio getById(Long idMensaje) {
		return mensajeRepo.findById(idMensaje).orElseThrow(() -> new IllegalArgumentException("Mensaje no existe"));
	}
}
