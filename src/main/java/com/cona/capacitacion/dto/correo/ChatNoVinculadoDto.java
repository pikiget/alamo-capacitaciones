package com.cona.capacitacion.dto.correo;

import com.cona.capacitacion.model.ChatNoVinculado;

import java.time.LocalDateTime;

public record ChatNoVinculadoDto(
    Long          idNoVinculado,
    String        correoOrigen,
    String        asunto,
    String        cuerpoTexto,
    LocalDateTime fechaMensaje,
    boolean       leido
) {
    public static ChatNoVinculadoDto from(ChatNoVinculado nv) {
        return new ChatNoVinculadoDto(
            nv.getIdNoVinculado(),
            nv.getCorreoOrigen(),
            nv.getAsunto(),
            nv.getCuerpoTexto(),
            nv.getFechaMensaje(),
            nv.isLeido()
        );
    }
}
