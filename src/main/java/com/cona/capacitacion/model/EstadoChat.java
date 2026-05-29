package com.cona.capacitacion.model;

/**
 * Estados de una conversación de chat de correo.
 * Alias de ChatCorreo.EstadoChat para uso cómodo fuera del contexto de la entidad.
 */
public enum EstadoChat {
    ABIERTO,
    PENDIENTE_ADMIN,
    PENDIENTE_USUARIO,
    CERRADO
}
