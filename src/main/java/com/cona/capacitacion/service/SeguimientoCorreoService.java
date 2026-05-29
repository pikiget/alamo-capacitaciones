package com.cona.capacitacion.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.cona.capacitacion.dto.correo.EmailAttachment;
import com.cona.capacitacion.model.SegCorreoEnvio;
import com.cona.capacitacion.repository.ISegCorreoEnvioRepository;
import com.cona.capacitacion.service.correo.SendGridEmailService;

import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SeguimientoCorreoService {

	private final JdbcTemplate jdbc;
	private final ISegCorreoEnvioRepository repo;
	private final SendGridEmailService sendGrid;

	@Transactional
	public SegCorreoEnvio crearYEnviar(Integer idRegistro, Integer idAdmin, String ref, String asunto, String cuerpo, String nota) {

		if (idRegistro == null) throw new IllegalArgumentException("Falta idRegistro");
		if (cuerpo == null || cuerpo.isBlank()) throw new IllegalArgumentException("El cuerpo no puede estar vacío");

		String correo = jdbc.queryForObject("""
				  SELECT u.correo
				  FROM tb_registro r
				  JOIN tb_usuario u ON u.id_usuario = r.id_usuario
				  WHERE r.id_registro = ?
				""", String.class, idRegistro);

		if (correo == null || correo.isBlank())
			throw new IllegalArgumentException("El usuario no tiene correo registrado");

		SegCorreoEnvio m = SegCorreoEnvio.builder().idRegistro(idRegistro).idAdmin(idAdmin).senderKey("SEGUIMIENTO")
				.correo(correo.trim()).asunto(asunto == null ? "" : asunto.trim()).cuerpo(cuerpo.trim()).ref(ref)
				.estado(SegCorreoEnvio.SegCorreoEstado.PENDIENTE).intentos(0).dateCreate(LocalDateTime.now()).build();

		m = repo.save(m);

		// enviar ahora
		enviarAhora(m.getIdCorreo());

		// log evento (auditoría)
		String detalle = "Correo SEGUIMIENTO" + " | idCorreo: " + m.getIdCorreo()
				+ (ref != null ? " | Ref: " + ref : "")
				+ (nota != null && !nota.isBlank() ? " | Nota: " + nota.trim() : "");

		jdbc.update(
				"""
						  INSERT INTO tb_evento_seguimiento
						  (id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, ref, fecha_evento, user_create)
						  VALUES (?,?,?,?,?,?,?,?,?,NOW(),?)
						""",
				idRegistro, idAdmin, "MENSAJE", "CONTACTO", "CORREO", "SALIENTE", "ENVIADO", detalle, ref, idAdmin);

		// actualiza “último contacto”
		jdbc.update("""
				  UPDATE tb_seguimiento
				  SET ultimo_contacto_dt = NOW(),
				      ultimo_evento_tipo = 'MENSAJE',
				      date_update = NOW(),
				      user_update = ?
				  WHERE id_registro = ?
				""", idAdmin, idRegistro);

		return repo.findById(m.getIdCorreo()).orElse(m);
	}

	@Transactional
	public String enviarAhora(Long idCorreo) {
		SegCorreoEnvio msg = repo.findById(idCorreo).orElseThrow(() -> new IllegalArgumentException("Correo no existe"));

		msg.setEstado(SegCorreoEnvio.SegCorreoEstado.ENVIANDO);
		msg.setIntentos((msg.getIntentos() == null ? 0 : msg.getIntentos()) + 1);
		msg.setDateUltimoIntento(LocalDateTime.now());
		msg.setError(null);
		repo.save(msg);

		try {
			var r = sendGrid.enviarEmailConResultado(msg.getSenderKey(), msg.getCorreo(), msg.getAsunto(), msg.getCuerpo());
			msg.setEstado(SegCorreoEnvio.SegCorreoEstado.ENVIADO);
			msg.setDateEnvio(LocalDateTime.now());
			msg.setHttpStatus(r.httpStatus());
			msg.setProviderId(r.providerId());
		} catch (Exception e) {
			msg.setEstado(SegCorreoEnvio.SegCorreoEstado.ERROR);
			msg.setError(e.getMessage());
		}

		repo.save(msg);
		return msg.getEstado().name();
	}

	@Transactional
	public String enviarAhoraConAdjuntos(Long idCorreo, List<EmailAttachment> attachments) {
		SegCorreoEnvio msg = repo.findById(idCorreo).orElseThrow(() -> new IllegalArgumentException("Correo no existe"));

		msg.setEstado(SegCorreoEnvio.SegCorreoEstado.ENVIANDO);
		msg.setIntentos((msg.getIntentos() == null ? 0 : msg.getIntentos()) + 1);
		msg.setDateUltimoIntento(LocalDateTime.now());
		msg.setError(null);
		repo.save(msg);

		try {
			var r = sendGrid.enviarEmailConResultado(msg.getSenderKey(), msg.getCorreo(), msg.getAsunto(), msg.getCuerpo(), false, attachments);
			msg.setEstado(SegCorreoEnvio.SegCorreoEstado.ENVIADO);
			msg.setDateEnvio(LocalDateTime.now());
			msg.setHttpStatus(r.httpStatus());
			msg.setProviderId(r.providerId());
		} catch (Exception e) {
			msg.setEstado(SegCorreoEnvio.SegCorreoEstado.ERROR);
			msg.setError(e.getMessage());
		}

		repo.save(msg);
		return msg.getEstado().name();
	}

	@Transactional
	public SegCorreoEnvio crearYEnviarConAdjuntos(Integer idRegistro, Integer idAdmin, String ref, String asunto,
			String cuerpo, String nota, List<EmailAttachment> attachments) {

		if (idRegistro == null) throw new IllegalArgumentException("Falta idRegistro");
		if (cuerpo == null || cuerpo.isBlank()) throw new IllegalArgumentException("El cuerpo no puede estar vacío");

		String correo = jdbc.queryForObject("""
				  SELECT u.correo
				  FROM tb_registro r
				  JOIN tb_usuario u ON u.id_usuario = r.id_usuario
				  WHERE r.id_registro = ?
				""", String.class, idRegistro);

		if (correo == null || correo.isBlank())
			throw new IllegalArgumentException("El usuario no tiene correo registrado");

		SegCorreoEnvio m = SegCorreoEnvio.builder().idRegistro(idRegistro).idAdmin(idAdmin).senderKey("SEGUIMIENTO")
				.correo(correo.trim()).asunto(asunto == null ? "" : asunto.trim()).cuerpo(cuerpo.trim()).ref(ref)
				.estado(SegCorreoEnvio.SegCorreoEstado.PENDIENTE).intentos(0).dateCreate(LocalDateTime.now()).build();

		m = repo.save(m);

		// enviar con adjuntos
		enviarAhoraConAdjuntos(m.getIdCorreo(), attachments);

		// log evento (auditoría)
		int nAdj = attachments != null ? attachments.size() : 0;
		String detalle = "Correo SEGUIMIENTO" + " | idCorreo: " + m.getIdCorreo()
				+ (ref != null ? " | Ref: " + ref : "")
				+ (nAdj > 0 ? " | Adjuntos: " + nAdj : "")
				+ (nota != null && !nota.isBlank() ? " | Nota: " + nota.trim() : "");

		jdbc.update(
				"""
						  INSERT INTO tb_evento_seguimiento
						  (id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, ref, fecha_evento, user_create)
						  VALUES (?,?,?,?,?,?,?,?,?,NOW(),?)
						""",
				idRegistro, idAdmin, "MENSAJE", "CONTACTO", "CORREO", "SALIENTE", "ENVIADO", detalle, ref, idAdmin);

		// actualiza "último contacto"
		jdbc.update("""
				  UPDATE tb_seguimiento
				  SET ultimo_contacto_dt = NOW(),
				      ultimo_evento_tipo = 'MENSAJE',
				      date_update = NOW(),
				      user_update = ?
				  WHERE id_registro = ?
				""", idAdmin, idRegistro);

		return repo.findById(m.getIdCorreo()).orElse(m);
	}

	@Transactional(readOnly = true)
	public List<SegCorreoEnvio> ultimosPorRegistro(Integer idRegistro) {
		return repo.findTop30ByIdRegistroOrderByDateCreateDesc(idRegistro);
	}
}