package com.cona.capacitacion.dto.gestiondocumental;

import lombok.Data;

@Data
public class GestionDocumentalCertificadoResumenDto {
    private long totalMatriculas;
    private long totalMatriculasAprobadas;
    private long conCertificado;
    private long sinCertificado;
    private double porcentajeAvance;
}
