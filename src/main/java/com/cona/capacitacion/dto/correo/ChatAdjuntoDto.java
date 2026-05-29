package com.cona.capacitacion.dto.correo;

import com.cona.capacitacion.model.ChatAdjunto;

public record ChatAdjuntoDto(
    Integer idAdjunto,
    String  filename,
    String  contentType,
    Long    tamanio
) {
    public static ChatAdjuntoDto from(ChatAdjunto a) {
        return new ChatAdjuntoDto(a.getIdAdjunto(), a.getFilename(), a.getContentType(), a.getTamanio());
    }
}
