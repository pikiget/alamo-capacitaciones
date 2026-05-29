package com.cona.capacitacion.dto.matricula;

import lombok.Data;

@Data
public class GestionMatriculaListadoDto {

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

    // Flags de inconsistencia (para futura visualización)
    private Boolean inconsistenciaCursoCampania;
    private Boolean inconsistenciaGrupo;
}
