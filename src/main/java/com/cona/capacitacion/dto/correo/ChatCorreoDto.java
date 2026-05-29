package com.cona.capacitacion.dto.correo;

import com.cona.capacitacion.model.ChatCorreo;

import java.time.LocalDateTime;
import java.util.List;

public record ChatCorreoDto(
    Integer         idChat,
    Integer         idRegistro,
    String          tipoProceso,
    String          tipoProcesLabel,
    String          estado,
    String          asuntoHilo,
    String          correoUsuario,
    LocalDateTime   fechaUltimoMensaje,
    String          ultimoMensajePreview,
    int             noLeidosAdmin,
    int             totalAdjuntos,
    /** Solo presente al cargar el detalle (no en la lista). */
    List<ChatMensajeDto> mensajes
) {
    /** Para la lista de chats (sin mensajes). */
    public static ChatCorreoDto fromResumen(ChatCorreo c) {
        return new ChatCorreoDto(
            c.getIdChat(), c.getIdRegistro(),
            c.getTipoProceso().name(),
            labelDeTipoProceso(c.getTipoProceso().name()),
            c.getEstado().name(),
            c.getAsuntoHilo(), c.getCorreoUsuario(),
            c.getFechaUltimoMensaje(), c.getUltimoMensajePreview(),
            c.getNoLeidosAdmin(), c.getTotalAdjuntos(),
            null
        );
    }

    /** Para el detalle completo con mensajes. */
    public static ChatCorreoDto fromDetalle(ChatCorreo c, List<ChatMensajeDto> mensajes) {
        return new ChatCorreoDto(
            c.getIdChat(), c.getIdRegistro(),
            c.getTipoProceso().name(),
            labelDeTipoProceso(c.getTipoProceso().name()),
            c.getEstado().name(),
            c.getAsuntoHilo(), c.getCorreoUsuario(),
            c.getFechaUltimoMensaje(), c.getUltimoMensajePreview(),
            c.getNoLeidosAdmin(), c.getTotalAdjuntos(),
            mensajes
        );
    }

    private static String labelDeTipoProceso(String codigo) {
        return switch (codigo) {
            case "SOLICITUD_DOCUMENTOS"       -> "Solicitud de documentos";
            case "ENVIO_ENLACE_ZOOM"          -> "Envío de enlace Zoom";
            case "RECORDATORIO_NO_CONTESTO"   -> "Recordatorio - No contestó";
            case "CONFIRMACION_PREINSCRIPCION"-> "Confirmación de preinscripción";
            case "SEGUIMIENTO_GENERAL"        -> "Seguimiento general";
            default                           -> "Otro";
        };
    }
}
