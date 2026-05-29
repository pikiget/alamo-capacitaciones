package com.cona.capacitacion.dto.gestiondocumental;

import lombok.Data;

@Data
public class GestionDocumentalDocumentoHistorialItemDto {
    private Integer idDocumento;
    private String tipo;
    private String nombreArchivo;
    private String estadoRevision;
    private String fechaCarga;
    private boolean archivoDisponible;
}
