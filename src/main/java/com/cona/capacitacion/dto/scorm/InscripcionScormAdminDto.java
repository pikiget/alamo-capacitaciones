package com.cona.capacitacion.dto.scorm;

import java.math.BigDecimal;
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
public class InscripcionScormAdminDto {
    private Integer idInscripcionScorm;
    private LocalDateTime fechaCreacion;
    private String dni;
    private String nombresCompletos;
    private String telefono;
    private String correo;
    private String nombreCurso;
    private String estado;
    private LocalDateTime fechaHabilitacionInicio;
    private LocalDateTime fechaHabilitacionFin;
    private BigDecimal progresoPorcentaje;
    private Boolean aprobado;
    private LocalDateTime fechaFinalizacion;
    // Extra fields for detail modal
    private Integer idUsuario;
    private String username;
    private Integer idCursoScorm;
    private Integer idSolicitudScorm;
    private String ultimoEstadoSync;
    private LocalDateTime fechaUltimoAcceso;
    
    
    private Boolean certificadoGenerado;
    private Integer idCertificadoScorm;
    private String codigoCertificado;
}
