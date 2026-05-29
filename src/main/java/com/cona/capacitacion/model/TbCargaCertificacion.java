package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "tb_carga_certificacion")
public class TbCargaCertificacion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Integer id;

	@Column(name = "id_lote", nullable = false, length = 36)
	private String idLote;

	@Column(name = "nombre_zip", nullable = false)
	private String nombreZip;

	@Column(name = "bloque")
	private String bloque;

	@Column(name = "dni", length = 8)
	private String dni;

	@Column(name = "id_campania")
	private Integer idCampania;

	@Column(name = "id_curso_campania")
	private Integer idCursoCampania;

	@Column(name = "id_registro")
	private Integer idRegistro;

	@Column(name = "id_matricula")
	private Integer idMatricula;

	@Column(name = "nombre_campania", length = 100)
	private String nombreCampania;

	@Column(name = "nombre_curso", length = 150)
	private String nombreCurso;

	@Column(name = "archivo", nullable = false)
	private String archivo;

	@Column(name = "ruta_relativa")
	private String rutaRelativa;

	@Enumerated(EnumType.STRING)
	@Column(name = "estado", nullable = false)
	private EstadoCarga estado;

	@Column(name = "motivo")
	private String motivo;

	@Column(name = "fecha_carga", nullable = false)
	private LocalDateTime fechaCarga = LocalDateTime.now();

	@Column(name = "usuario_carga")
	private String usuarioCarga;

	public enum EstadoCarga {
		OK, DNI_NO_EXISTE, CAMPANIA_NO_ENCONTRADA, MATRICULA_NO_ENCONTRADA, REGISTRO_NO_APROBADO, MATRICULA_DUPLICADA,
		ERROR
	}

}