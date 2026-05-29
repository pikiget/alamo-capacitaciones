package com.cona.capacitacion.dto;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class CertificadoVistaDto {

    private Integer id;
    private String origen; // CERTIFICADO | AUDITORIA
    private String archivo;
    private String rutaRelativa;
    private LocalDateTime fechaCarga;
    private Integer idMatricula;
    private Integer idCampania;
    private Integer idCursoCampania;
    private String estadoVisual;

    private String campaniaTexto; // Ej: MARZO 2026
    private String nombreCurso;   // Ej: Instalaciones eléctricas
}