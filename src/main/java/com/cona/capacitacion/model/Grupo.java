package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "tb_grupo")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor

public class Grupo {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_grupo")
	private Integer idGrupo;

	@Column(name = "id_curso_campania", nullable = false)
	private Integer idCursoCampania;

	@Column(name = "codigo_grupo", nullable = false)
	private String codigoGrupo;

	@Column(name = "nombre_grupo")
	private String nombreGrupo;

	@Enumerated(EnumType.STRING)
	@Column(name = "estado", nullable = false, columnDefinition = "ENUM('ABIERTO','CERRADO')")
	private GrupoEstado estado;

	@Column(name = "capacidad_maxima", nullable = false)
	private Integer capacidadMaxima;

	@Column(name = "date_create", insertable = false, updatable = false)
	private LocalDateTime dateCreate;

	@Column(name = "date_update", insertable = false, updatable = false)
	private LocalDateTime dateUpdate;
	
	public enum GrupoEstado {
	    ABIERTO,
	    CERRADO
	}

}