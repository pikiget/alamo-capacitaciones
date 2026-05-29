package com.cona.capacitacion.dto.matricula;

import lombok.Data;

@Data
public class GestionMatriculaDetalleDto {

    private Integer idMatricula;
    private String  dni;
    private String  trabajador;
    private String  telefono;
    private String  correo;
    private String  campania;
    private String  curso;
    private String  grupo;
    private String  estadoMatricula;
    private String  estadoAcademico;   // APROBADO | DESAPROBADO | INDETERMINADO
    private String  fechaMatricula;
    private String  codigoMatricula;

    // Auxiliar interno (no expuesto en tabla)
    private Integer idRegistro;
    private Boolean tieneSeguimiento;
}
