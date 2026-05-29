package com.cona.capacitacion.service.alamo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Envía eventos de actividad al sistema Álamo RRHH vía webhook.
 * Fire-and-forget: nunca lanza excepción al llamador.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlamoWebhookService {

    private final WebClient  webClient;
    private final JdbcTemplate jdbc;

    @Value("${alamo.webhook.url}")
    private String webhookUrl;

    @Value("${alamo.webhook.token}")
    private String webhookToken;

    /**
     * @param idAdmin       id_usuario del admin que realizó la acción
     * @param tipoEvento    LLAMADA | MENSAJE | BOLETA | MATRICULA | APORTANTE
     * @param canal         WSP | SMS | CORREO | null
     * @param resultado     CONTESTO | ENVIADO | COMPLETO | etc.
     * @param detalle       texto libre opcional
     * @param idRegistroCap id del registro en Capacitaciones (nullable)
     */
    public void enviarEvento(Integer idAdmin,
                             String  tipoEvento,
                             String  canal,
                             String  resultado,
                             String  detalle,
                             Integer idRegistroCap) {
        try {
            String dni = resolverDni(idAdmin);
            if (dni == null) {
                log.warn("AlamoWebhook: no se resolvió DNI para admin={}", idAdmin);
                return;
            }

            Map<String, Object> payload = new HashMap<>();
            payload.put("dni",          dni);
            payload.put("tipoEvento",   tipoEvento);
            payload.put("canal",        canal);
            payload.put("resultado",    resultado);
            payload.put("detalle",      detalle);
            payload.put("idRegistroCap", idRegistroCap);
            payload.put("idAdminCap",   idAdmin);
            payload.put("fechaEvento",  LocalDateTime.now().toString());

            // Llamada reactiva async — no bloquea el hilo del request
            webClient.post()
                    .uri(webhookUrl)
                    .header("X-Alamo-Token", webhookToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .subscribe(
                            r  -> log.debug("AlamoWebhook [{}] → HTTP {}", tipoEvento, r.getStatusCode()),
                            ex -> log.error("AlamoWebhook [{}] → error: {}", tipoEvento, ex.getMessage())
                    );

        } catch (Exception e) {
            log.error("AlamoWebhookService: fallo preparando evento {}: {}", tipoEvento, e.getMessage());
        }
    }

    private String resolverDni(Integer idAdmin) {
        try {
            // Para admins de Capacitaciones, el username = DNI
            return jdbc.queryForObject(
                    "SELECT username FROM tb_usuario WHERE id_usuario = ? AND rol = 'ADMIN'",
                    String.class, idAdmin
            );
        } catch (Exception e) {
            log.warn("AlamoWebhook: no se encontró DNI para admin={}: {}", idAdmin, e.getMessage());
            return null;
        }
    }
}
