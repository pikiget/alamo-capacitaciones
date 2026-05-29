package com.cona.capacitacion.dto.correo;

import com.cona.capacitacion.model.ChatMensaje;

import java.time.LocalDateTime;
import java.util.List;

public record ChatMensajeDto(
    Long            idMensaje,
    String          direccion,        // SALIENTE | ENTRANTE
    String          remitente,
    String          cuerpoTexto,
    String          cuerpoHtml,
    LocalDateTime   fechaMensaje,
    boolean         leidoAdmin,
    String          estadoEnvio,      // ENVIADO | ERROR | null
    String          errorEnvio,
    List<ChatAdjuntoDto> adjuntos
) {
    public static ChatMensajeDto from(ChatMensaje m, List<ChatAdjuntoDto> adjuntos) {
        return new ChatMensajeDto(
            m.getIdMensaje(),
            m.getDireccion().name(),
            m.getRemitente(),
            m.getCuerpoTexto(),
            m.getCuerpoHtml(),
            m.getFechaMensaje(),
            m.isLeidoAdmin(),
            m.getEstadoEnvio() != null ? m.getEstadoEnvio().name() : null,
            m.getErrorEnvio(),
            adjuntos
        );
    }
}
