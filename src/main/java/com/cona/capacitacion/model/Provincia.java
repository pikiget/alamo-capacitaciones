package com.cona.capacitacion.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "tb_provincia", uniqueConstraints = @UniqueConstraint(name = "uk_provincia_dep", columnNames = {
		"nombre_provincia", "id_departamento" }))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = "departamento")
public class Provincia {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_provincia")
	@EqualsAndHashCode.Include
	private Integer idProvincia;

	@NotBlank
	@Size(max = 100)
	@Column(name = "nombre_provincia", nullable = false, length = 100)
	private String nombreProvincia;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_departamento", nullable = false)
	private Departamento departamento;
	
	@Column(name = "codigo_ubigeo", nullable = true, columnDefinition = "CHAR(4)")
	private String codigoUbigeo;
}
