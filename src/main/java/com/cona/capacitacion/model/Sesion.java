package com.cona.capacitacion.model;

import java.time.LocalDateTime;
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
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(
		name = "tb_sesion",
		uniqueConstraints = @UniqueConstraint( name = "uk_sesion_oferta_num", columnNames = {"id_curso_campania", "nro_sesion"} )
)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = "cursoCampania")

public class Sesion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_sesion")
    @EqualsAndHashCode.Include
	private Integer idSesion;
	
	
    // Relación con CursoCampania
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_curso_campania", nullable = false)
    private CursoCampania cursoCampania;
    
    @Min(1)
    @Column(name = "nro_sesion", nullable = false)
    private int nroSesion;

    @Column(name = "fecha_programada", nullable = true)
    private LocalDateTime fechaProgramada;

}

