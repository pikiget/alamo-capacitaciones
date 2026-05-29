package com.cona.capacitacion.dto.matricula;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportacionAsistenciaErrorDto {
    private Integer nroFila;
    private String  dni;
    private String  campania;
    private Integer anio;
    private String  curso;
    private String  grupo;
    private String  severidad;
    private String  codigoError;
    private String  motivo;
    private String  campo;
    private String  valorRecibido;
}
