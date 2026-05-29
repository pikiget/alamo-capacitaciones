package com.cona.capacitacion.model;

import java.time.LocalDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "tb_seguimiento")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = "registro")

public class Seguimiento {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_seguimiento")
    @EqualsAndHashCode.Include
	private Integer idSeguimiento;
	
	
    // Relación con Registro
	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name="id_registro", nullable=false, unique=true)
    private Registro registro;
	
    
    @Column(name = "fecha_llamada", nullable = true)
    private String fechaLlamada;
    
    @Column(name = "fecha_llamada_dt", nullable = true)
    private LocalDateTime fechaLlamadaDt;
    
    @Column(name = "condicion_llamada", length = 100)
    private String condicionLlamada;
    
    
    public enum Procedencia { FB, IG, WHATSAPP, INDETERMINADO, SINDICATO, PLATAFORMA }

    @Enumerated(EnumType.STRING)
    @Column(name = "procedencia", nullable = false)
    private Procedencia procedencia;
    
    
    @Column(name = "mensaje_enviado", nullable = false)
    private Boolean mensajeEnviado;
    
    @Column(name = "mensaje_respondio", nullable = false)
    private Boolean mensajeRespondio;

    @Column(name = "link_zoom_enviado", nullable = false)
    private Boolean linkZoomEnviado;
    
    @Column(name = "ingreso_zoom", nullable = false)
    private Boolean ingresoZoom;
    
    @Column(name = "salvado_zoom", nullable = false)
    private Boolean salvadoZoom;
    
    
    @Column(name = "corte_campania", nullable = true, length = 255)
    private String corteCampania;
    
    @Column(name = "condicion_final", nullable = true, length = 255)
    private String condicionFinal;
    
    @Column(name = "observacion", nullable = true, length = 400)
    private String observacion;
    
    
    @Column(name = "date_create", columnDefinition = "DATETIME", nullable = false)
    private LocalDateTime dateCreate;
    
    @Column(name = "date_update", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime dateUpdate;
    
    @Column(name = "user_create", nullable = true)
    private Integer userCreate;
    
    @Column(name = "user_update", nullable = true)
    private Integer userUpdate;
    
    
    public enum Semaforo { ROJO, AMARILLO, VERDE }

    @Enumerated(EnumType.STRING)
    @Column(name = "semaforo", nullable = true)
    private Semaforo semaforo;
    
    @Column(name = "etapa", nullable = true, length = 40)
    private String etapa;
    
    @Column(name = "estado_boleta", nullable = true, length = 15)
    private String estadoBoleta;
    
    @Column(name = "ultimo_contacto_dt", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime ultimoContactoDt;
    
    @Column(name = "ultimo_evento_tipo", nullable = true, length = 60)
    private String ultimoEventoTipo;

    @Column(name = "estado_academico", nullable = true, length = 30)
    private String estadoAcademico;


    @PrePersist
    public void prePersistDefaults() {
        if (procedencia == null) procedencia = Procedencia.INDETERMINADO;
        if (mensajeEnviado == null)   mensajeEnviado   = Boolean.FALSE;
        if (mensajeRespondio == null) mensajeRespondio = Boolean.FALSE;
        if (linkZoomEnviado == null)  linkZoomEnviado  = Boolean.FALSE;
        if (ingresoZoom == null)      ingresoZoom      = Boolean.FALSE;
        if (salvadoZoom == null)      salvadoZoom      = Boolean.FALSE;
        if (dateCreate == null)       dateCreate       = LocalDateTime.now();
    }
    
}
