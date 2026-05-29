package com.cona.capacitacion.service.correo;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.cona.capacitacion.model.Matricula;
import com.cona.capacitacion.model.NotificacionEnvio;
import com.cona.capacitacion.model.NotificacionEnvio.CanalNotificacion;
import com.cona.capacitacion.model.NotificacionEnvio.EstadoNotificacion;
import com.cona.capacitacion.model.NotificacionEnvio.TipoNotificacion;
import com.cona.capacitacion.model.Registro;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.INotificacionEnvioRepository;
import com.cona.capacitacion.service.correo.SendGridEmailService.SendResult;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class NotificacionEnvioService {

    private final INotificacionEnvioRepository notificacionRepo;
    private final SendGridEmailService sendGridEmailService;

    /**
     * Envía una notificación inmediata por correo y registra el resultado.
     *
     * Importante:
     * - No lanza excepción hacia el flujo principal.
     * - Si el correo falla, deja el registro en ERROR.
     * - Si la dedupeKey ya existe, no duplica el envío.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enviarEmailInmediato(
            TipoNotificacion tipo,
            String senderKey,
            String destinatario,
            String asunto,
            String cuerpo,
            boolean esHtml,
            Usuario usuario,
            Registro registro,
            Matricula matricula,
            String referenciaTipo,
            Integer referenciaId,
            String dedupeKey
    ) {

        if (dedupeKey == null || dedupeKey.isBlank()) {
            throw new IllegalArgumentException("La dedupeKey es obligatoria para registrar una notificación");
        }

        if (notificacionRepo.existsByDedupeKey(dedupeKey)) {
            return;
        }

        NotificacionEnvio notificacion = new NotificacionEnvio();
        notificacion.setTipoNotificacion(tipo);
        notificacion.setCanal(CanalNotificacion.EMAIL);
        notificacion.setEstado(EstadoNotificacion.PENDIENTE);

        notificacion.setDestinatario(destinatario);
        notificacion.setAsunto(asunto);
        notificacion.setCuerpo(cuerpo);
        notificacion.setEsHtml(esHtml);

        notificacion.setSenderKey(senderKey);

        notificacion.setUsuario(usuario);
        notificacion.setRegistro(registro);
        notificacion.setMatricula(matricula);

        notificacion.setReferenciaTipo(referenciaTipo);
        notificacion.setReferenciaId(referenciaId);

        notificacion.setDedupeKey(dedupeKey);
        notificacion.setProvider("SENDGRID");
        notificacion.setIntentos(0);

        notificacion = notificacionRepo.save(notificacion);

        try {
            notificacion.setIntentos(notificacion.getIntentos() + 1);

            SendResult result = sendGridEmailService.enviarEmailConResultado(
                    senderKey,
                    destinatario,
                    asunto,
                    cuerpo,
                    esHtml,
                    null
            );

            notificacion.setEstado(EstadoNotificacion.ENVIADO);
            notificacion.setHttpStatus(result.httpStatus());
            notificacion.setProviderId(result.providerId());
            notificacion.setFechaEnvio(LocalDateTime.now());
            notificacion.setUltimoError(null);

        } catch (Exception e) {
            notificacion.setEstado(EstadoNotificacion.ERROR);
            notificacion.setUltimoError(recortarError(e.getMessage()));
            notificacion.setFechaEnvio(null);

            System.err.println("Error enviando notificación " + tipo + ": " + e.getMessage());
        }

        notificacion.setDateUpdate(LocalDateTime.now());
        notificacionRepo.save(notificacion);
    }

    private String recortarError(String error) {
        if (error == null) {
            return null;
        }

        int max = 4000;
        return error.length() > max ? error.substring(0, max) : error;
    }
}