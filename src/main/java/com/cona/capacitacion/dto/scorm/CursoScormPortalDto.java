package com.cona.capacitacion.dto.scorm;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CursoScormPortalDto {
    private Integer idCursoScorm;
    private String nombre;
    private String descripcion;
    private String imagen;
    private Integer moodleCourseId;
    private Boolean activo;

    private String estadoUsuario; 
    // DISPONIBLE, SOLICITUD_PENDIENTE, SOLICITUD_OBSERVADA, SOLICITUD_RECHAZADA, INSCRITO

    private String badgeTexto;
    private String observacion;
    private String urlCurso;

    private Boolean bloqueado;
    private String bloqueoTexto;
    private Boolean puedeSolicitar;
    private Boolean puedeIngresar;
    private Boolean finalizado;
}