package com.cona.capacitacion.dto.matricula;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportacionAsistenciaResponseDto {
    private boolean ok;
    private String  message;
    private Object  data;
}
