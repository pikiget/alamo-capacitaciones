package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "tb_certificado")
public class Certificado {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_certificado")
	private Integer idCertificado;

	@Column(name = "id_matricula", nullable = false)
	private Integer idMatricula;

	@Column(name = "id_registro", nullable = false)
	private Integer idRegistro;

	@Column(name = "id_usuario", nullable = false)
	private Integer idUsuario;

	@Column(name = "id_persona", nullable = false)
	private Integer idPersona;

	@Column(name = "dni", nullable = false, columnDefinition = "CHAR(8)")
	private String dni;

	@Column(name = "id_campania", nullable = false)
	private Integer idCampania;

	@Column(name = "id_curso_campania", nullable = false)
	private Integer idCursoCampania;

	@Column(name = "archivo", nullable = false, length = 255)
	private String archivo;

	@Column(name = "ruta_relativa", nullable = false, length = 500)
	private String rutaRelativa;

	@Column(name = "fecha_carga", nullable = false)
	private LocalDateTime fechaCarga = LocalDateTime.now();

	@Column(name = "usuario_carga", length = 50)
	private String usuarioCarga;

	@Enumerated(EnumType.STRING)
	@Column(name = "estado", nullable = false)
	private EstadoCertificado estado = EstadoCertificado.ACTIVO;

	public enum EstadoCertificado {
		ACTIVO, REEMPLAZADO
	}

}