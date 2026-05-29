package com.cona.capacitacion.dto.gestiondocumental;

import lombok.Data;

@Data
public class GestionDocumentalDocumentoListadoDto {
    private Integer idPersona;
    private String dni;
    private String nombres;
    private String apellidos;
    private String nombreCompleto;
    private String telefono;
    private boolean tieneBoleta;
    private boolean tieneCarnet;
    /** COMPLETO | PARCIAL | FALTANTE */
    private String estadoDni;
    /** COMPLETO | INCOMPLETO | DNI_PARCIAL | SIN_DOCUMENTOS */
    private String estadoDocumental;
    private String fechaUltimaCarga;
    // Contexto opcional (visible cuando hay filtros de campaña/curso/grupo activos)
    private String campania;
    private String curso;
    private String grupo;
    private String estadoRegistro;
}
