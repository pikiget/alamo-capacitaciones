package com.cona.capacitacion.model;

import jakarta.persistence.Entity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

import jakarta.persistence.*;

@Entity
@Table(name = "tb_seg_correo_envio")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder

public class SegCorreoEnvio {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_correo")
	private Long idCorreo;

	@Column(name = "id_registro", nullable = false)
	private Integer idRegistro;

	@Column(name = "id_admin")
	private Integer idAdmin;

	@Column(name = "sender_key", nullable = false, length = 30)
	private String senderKey; // "SEGUIMIENTO"

	@Column(nullable = false, length = 150)
	private String correo;

	@Column(length = 200)
	private String asunto;

	@Lob
	@Column(nullable = false, columnDefinition = "TEXT")
	private String cuerpo;

	@Column(length = 60)
	private String ref;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private SegCorreoEstado estado;

	@Column(nullable = false)
	private Integer intentos;

	@Column(name = "http_status")
	private Integer httpStatus;

	@Column(name = "provider_id", length = 120)
	private String providerId;

	@Column(length = 500)
	private String error;

	@Column(name = "date_create", nullable = false)
	private LocalDateTime dateCreate;

	@Column(name = "date_envio")
	private LocalDateTime dateEnvio;

	@Column(name = "date_ultimo_intento")
	private LocalDateTime dateUltimoIntento;

	@PrePersist
	public void prePersist() {
		if (dateCreate == null) dateCreate = LocalDateTime.now();
		if (estado == null) estado = SegCorreoEstado.PENDIENTE;
		if (intentos == null) intentos = 0;
		if (senderKey == null || senderKey.isBlank()) senderKey = "SEGUIMIENTO";
	}

	public enum SegCorreoEstado {
		PENDIENTE, ENVIANDO, ENVIADO, ERROR
	}

	public enum SegSenderKey {
		CAMPANIA, SEGUIMIENTO
	}
}