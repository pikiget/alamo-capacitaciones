package com.cona.capacitacion.dto.scorm;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SolicitudScormAdminDto {
    private Integer idSolicitudScorm;
    private Integer idUsuario;
    private String username;
    private String dni;
    private String nombresCompletos;
    private String telefono;
    private String correo;
    private Integer idCursoScorm;
    private String nombreCurso;
    private String estado;
    private String estadoDocumentalVisual;
    private String observacionUsuario;
    private String observacionAdmin;
    private String resultadoTecnico;
    private String detalleErrorTecnico;
    private LocalDateTime fechaSolicitud;
    private LocalDateTime fechaRevision;
    private LocalDateTime fechaResolucion;
}
