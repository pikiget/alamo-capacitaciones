package com.cona.capacitacion.dto.matricula;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportacionAsistenciaResumenDto {
    private String  idCarga;
    private String  nombreArchivo;

    private int filasLeidas;
    private int filasProcesadas;
    private int filasNoProcesadas;

    private int totalErrores;
    private int totalWarnings;

    private int matriculasCreadas;
    private int asistenciasInsertadas;
    private int asistenciasActualizadas;

    private List<ImportacionAsistenciaErrorDto> errores;
}
