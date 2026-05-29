package com.cona.capacitacion.dto.gestiondocumental;

import lombok.Data;

@Data
public class GestionDocumentalCertificadoDetalleDto {
    private Integer idMatricula;
    private String dni;
    private String nombreCompleto;
    private String campania;
    private String curso;
    private String grupo;
    private String estadoAcademico;
    private String estadoCertificado;
    private String fuente;
    private String archivo;
    private String fechaCarga;
    private String usuarioCarga;
    private Integer idCertificado;
    private String origenCertificado;
    private boolean archivoDisponible;
}
