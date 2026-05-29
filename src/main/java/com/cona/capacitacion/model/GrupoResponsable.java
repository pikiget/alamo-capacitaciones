package com.cona.capacitacion.model;

import jakarta.persistence.*;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@IdClass(GrupoResponsableId.class)
@Table(name = "tb_grupo_responsable")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor

public class GrupoResponsable {

	@Id
	@Column(name = "id_grupo", nullable = false)
	private Integer idGrupo;

	@Id
	@Column(name = "id_usuario_admin", nullable = false)
	private Integer idUsuarioAdmin;

	@Enumerated(EnumType.STRING)
	@Column(name = "rol", nullable = false)
	private GrupoRol rol;
	
	@Column(name = "activo", nullable = false)
	private Boolean activo;

	public enum GrupoRol {
	    PRINCIPAL,
	    SOPORTE
	}
}