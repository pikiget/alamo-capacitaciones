package com.cona.capacitacion.dto;

import java.time.LocalDateTime;
import com.cona.capacitacion.model.EventoSeguimiento;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data

public class EventoSeguimientoCreateRequest {
    @NotBlank
    private String tipoEvento;

    private EventoSeguimiento.Categoria categoria;
    private EventoSeguimiento.Canal canal;
    private EventoSeguimiento.Direccion direccion;
    private EventoSeguimiento.Resultado resultado;

    @Size(max=500)
    private String detalle;

    private LocalDateTime fechaEvento; // opcional: si quieres registrar una fecha manual
}
