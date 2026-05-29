package com.cona.capacitacion.dto;

import java.time.LocalDateTime;

import com.cona.capacitacion.model.EventoSeguimiento;

import lombok.Data;

@Data
public class EventoSeguimientoDTO {

    private Long idEvento;
    private Integer idRegistro;

    private String tipoEvento;
    private EventoSeguimiento.Categoria categoria;
    private EventoSeguimiento.Canal canal;
    private EventoSeguimiento.Direccion direccion;
    private EventoSeguimiento.Resultado resultado;

    private String detalle;
    private LocalDateTime fechaEvento;

    private Integer idAdmin;
    private String adminNombre; // opcional para UI
    private String adminUsername;   // ✅ NUEVO (lo que necesitas)
    
}
