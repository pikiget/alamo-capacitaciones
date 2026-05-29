package com.cona.capacitacion.model;

/**
 * Tipos de proceso/plantilla para chats de correo.
 * Debe coincidir con los códigos de tb_chat_tipo_proceso.
 */
public enum TipoProceso {
    SOLICITUD_DOCUMENTOS,
    ENVIO_ENLACE_ZOOM,
    RECORDATORIO_NO_CONTESTO,
    CONFIRMACION_PREINSCRIPCION,
    SEGUIMIENTO_GENERAL,
    OTRO;

    /** Parseo seguro: devuelve OTRO si el código no coincide. */
    public static TipoProceso fromCodigo(String codigo) {
        if (codigo == null) return OTRO;
        try {
            return TipoProceso.valueOf(codigo.toUpperCase());
        } catch (IllegalArgumentException e) {
            return OTRO;
        }
    }
}
