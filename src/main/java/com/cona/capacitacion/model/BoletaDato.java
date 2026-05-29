package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "tb_boleta_dato")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BoletaDato {

	@Id
	@Column(name = "id_documento")
	private Integer idDocumento;

	@MapsId
	@OneToOne(fetch = FetchType.LAZY, optional = true)
	@JoinColumn(name = "id_documento")
	private Documento documento;

	@Column(name = "empresa_nombre", length = 200)
	private String empresaNombre;

	@Column(name = "empresa_nombre_comercial", length = 200)
	private String empresaNombreComercial;
	
	@Column(name = "empresa_ruc", columnDefinition = "CHAR(11)")
	private String empresaRuc;

	@Column(name = "empresa_direccion", length = 250)
	private String empresaDireccion;

	@Column(name = "empresa_estado", length = 50)
	private String empresaEstado;

	@Column(name = "empresa_condicion", length = 50)
	private String empresaCondicion;

	@Column(name = "empresa_departamento", length = 100)
	private String empresaDepartamento;

	@Column(name = "empresa_provincia", length = 100)
	private String empresaProvincia;

	@Column(name = "empresa_distrito", length = 100)
	private String empresaDistrito;

	@Column(name = "empresa_ubigeo", columnDefinition = "CHAR(6)")
	private String empresaUbigeo;
	
	@Column(name = "empresa_telefono", length = 30)
	private String empresaTelefono;

	@Column(name = "empresa_correo", length = 150)
	private String empresaCorreo;

	@Column(name = "empresa_representante_legal", length = 200)
	private String empresaRepresentanteLegal;
	
	// Boleta
	@Column(name = "boleta_fecha")
	private LocalDate boletaFecha;

	@Column(name = "boleta_periodo_inicio")
	private LocalDate boletaPeriodoInicio;

	@Column(name = "boleta_periodo_fin")
	private LocalDate boletaPeriodoFin;

	// Aporte
	@Column(name = "monto_aporte_cona", precision = 10, scale = 2)
	private BigDecimal montoAporteCona;

	// Laboral
	@Column(name = "trabajador_cargo", length = 120)
	private String trabajadorCargo;

	@Enumerated(EnumType.STRING)
	@Column(name = "origen_carga", nullable = false)
	private OrigenCarga origenCarga = OrigenCarga.MANUAL;

	@Column(name = "ia_confianza", precision = 5, scale = 2)
	private BigDecimal iaConfianza;

	@Column(name = "raw_text", columnDefinition = "TEXT")
	private String rawText;

	@Enumerated(EnumType.STRING)
	@Column(name = "estado_datos", nullable = false)
	private EstadoDatos estadoDatos = EstadoDatos.INCOMPLETO;

	@Column(name = "observacion", length = 255)
	private String observacion;

	@Column(name = "id_empresa")
	private Integer idEmpresa;

	@Column(name = "date_create", nullable = false)
	private LocalDateTime dateCreate;

	@Column(name = "date_update")
	private LocalDateTime dateUpdate;

	@Column(name = "user_create")
	private Integer userCreate;

	@Column(name = "user_update")
	private Integer userUpdate;

	public enum OrigenCarga {
		MANUAL, IA
	}

	public enum EstadoDatos {
		INCOMPLETO, COMPLETO
	}

	@PrePersist
	public void prePersist() {
		if (dateCreate == null) {
			dateCreate = LocalDateTime.now();
		}
	}

	@PreUpdate
	public void preUpdate() {
		dateUpdate = LocalDateTime.now();
	}
}