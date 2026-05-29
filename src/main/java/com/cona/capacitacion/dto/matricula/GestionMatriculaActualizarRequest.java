package com.cona.capacitacion.dto.matricula;

import lombok.Data;

@Data
public class GestionMatriculaActualizarRequest {

    /** VIGENTE | CANCELADO | CULMINADO  (null = no cambiar) */
    private String estadoMatricula;

    /** APROBADO | DESAPROBADO | INDETERMINADO | null/vacío (INDETERMINADO → persiste NULL) */
    private String estadoAcademico;
}
