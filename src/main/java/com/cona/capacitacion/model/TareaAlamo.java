package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "tb_tarea_alamo")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class TareaAlamo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_tarea_alamo")
    private Integer idTareaAlamo;

    @Column(name = "id_tarea_origen", nullable = false, unique = true)
    private Integer idTareaOrigen;

    @Column(name = "id_persona")
    private Integer idPersona;

    @Column(name = "dni_responsable", nullable = false, length = 8)
    private String dniResponsable;

    @Column(name = "titulo", nullable = false, length = 150)
    private String titulo;

    @Column(name = "descripcion", columnDefinition = "TEXT")
    private String descripcion;

    @Column(name = "prioridad", length = 20, nullable = false)
    private String prioridad = "MEDIA";

    @Column(name = "fecha_limite")
    private LocalDate fechaLimite;

    @Column(name = "estado", length = 20, nullable = false)
    private String estado = "PENDIENTE";

    @Column(name = "porcentaje", nullable = false)
    private int porcentaje = 0;

    @Column(name = "recibida_en", nullable = false)
    private LocalDateTime recibidaEn = LocalDateTime.now();

    @Column(name = "actualizada_en")
    private LocalDateTime actualizadaEn;

    @Column(name = "completada_en")
    private LocalDateTime completadaEn;
}
