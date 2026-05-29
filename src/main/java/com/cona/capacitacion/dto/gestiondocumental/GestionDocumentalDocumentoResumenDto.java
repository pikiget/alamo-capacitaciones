package com.cona.capacitacion.dto.gestiondocumental;

import lombok.Data;

@Data
public class GestionDocumentalDocumentoResumenDto {
    private long totalPersonas;
    private long completos;
    private long incompletos;
    private long dniParcial;
    private long sinDocumentos;
    private long conDniCompleto;
    private long conBoleta;
    private long conCarnet;
    private double porcentajeCompletitud;
}
