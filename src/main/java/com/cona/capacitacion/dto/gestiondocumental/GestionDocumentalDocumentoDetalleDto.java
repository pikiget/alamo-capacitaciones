package com.cona.capacitacion.dto.gestiondocumental;

import lombok.Data;
import java.util.List;

@Data
public class GestionDocumentalDocumentoDetalleDto {
    private Integer idPersona;
    private String dni;
    private String nombres;
    private String apellidos;
    private String telefono;
    // Estado calculado
    private String estadoDocumental;
    private String estadoDni;
    private boolean tieneBoleta;
    private boolean tieneCarnet;
    // Historial por tipo (excluye ELIMINADO)
    private List<GestionDocumentalDocumentoHistorialItemDto> historialBoletas;
    private List<GestionDocumentalDocumentoHistorialItemDto> historialCarnets;
    private List<GestionDocumentalDocumentoHistorialItemDto> historialDni;
    private List<GestionDocumentalDocumentoHistorialItemDto> historialDniFrontal;
    private List<GestionDocumentalDocumentoHistorialItemDto> historialDniTrasero;
}
