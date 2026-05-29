package com.cona.capacitacion.dto.scorm;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ResolverSolicitudScormDto {
    private String accion; // APROBAR, OBSERVAR, RECHAZAR
    private String observacionAdmin;
}