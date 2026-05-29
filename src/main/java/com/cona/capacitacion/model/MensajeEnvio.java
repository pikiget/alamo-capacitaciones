package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "tb_mensaje_envio")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MensajeEnvio {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_mensaje")
	private Long idMensaje;

	// FK -> tb_usuario(id_usuario)
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_usuario", nullable = false)
	private Usuario usuario;

	@Column(name = "correo", nullable = false, length = 150)
	private String correo;

	@Column(name = "asunto", length = 200)
	private String asunto;

	@Lob
	@Column(name = "cuerpo", nullable = false, columnDefinition = "TEXT")
	private String cuerpo;

	@Column(name = "canal", nullable = false, length = 20)
	private String canal; // EMAIL

	@Column(name = "estado", nullable = false, length = 20)
	private String estado; // PENDIENTE / ENVIANDO / ENVIADO / ERROR

	@Lob
	@Column(name = "error", columnDefinition = "TEXT")
	private String error;

	@Column(name = "date_create", nullable = false)
	private LocalDateTime dateCreate;

	@Column(name = "date_envio")
	private LocalDateTime dateEnvio;

	// ✅ NUEVOS
	@Column(name = "intentos", nullable = false)
	private Integer intentos;

	@Column(name = "http_status")
	private Integer httpStatus;

	@Column(name = "provider_id", length = 120)
	private String providerId;

	@Column(name = "date_ultimo_intento")
	private LocalDateTime dateUltimoIntento;

	@PrePersist
	public void prePersist() {
		if (dateCreate == null) dateCreate = LocalDateTime.now();
		if (canal == null || canal.isBlank()) canal = "EMAIL";
		if (estado == null || estado.isBlank()) estado = "PENDIENTE";
		if (intentos == null) intentos = 0;
	}
}