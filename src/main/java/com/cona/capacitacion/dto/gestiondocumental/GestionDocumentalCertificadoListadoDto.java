package com.cona.capacitacion.dto.gestiondocumental;

import lombok.Data;

@Data
public class GestionDocumentalCertificadoListadoDto {
    private Integer idMatricula;
    private String dni;
    private String nombreCompleto;
    private String campania;
    private String curso;
    private String grupo;
    private String estadoAcademico;
    /** CARGADO | SIN_CERTIFICADO */
    private String estadoCertificado;
    /** TRAZADO | HISTORICO | null */
    private String fuente;
    private String fechaCarga;
    private Integer idCertificado;
    /** CERTIFICADO | AUDITORIA */
    private String origenCertificado;
    private boolean archivoDisponible;
    private boolean inconsistencia;
}
