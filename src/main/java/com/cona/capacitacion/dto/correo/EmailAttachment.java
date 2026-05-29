package com.cona.capacitacion.dto.correo;

public record EmailAttachment(String filename, String contentType, byte[] bytes, String disposition, String contentId) {
}