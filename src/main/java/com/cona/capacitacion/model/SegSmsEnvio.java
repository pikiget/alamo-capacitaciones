package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "tb_seg_sms_envio")
@Getter
@Setter
@NoArgsConstructor
public class SegSmsEnvio {

	public enum SmsEstado { PENDIENTE, ENVIADO, CONFIRMADO, ERROR }

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_sms_envio")
	private Long idSmsEnvio;

	@Column(name = "id_registro", nullable = false)
	private Integer idRegistro;

	@Column(name = "id_admin")
	private Integer idAdmin;

	@Column(nullable = false, length = 20)
	private String numero;

	@Column(nullable = false, length = 60)
	private String plantilla;

	@Lob
	@Column(nullable = false, columnDefinition = "TEXT")
	private String mensaje;

	@Column(length = 255)
	private String imagen;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private SmsEstado estado = SmsEstado.PENDIENTE;

	@Column(nullable = false)
	private Integer intentos = 0;

	@Column(name = "http_status")
	private Integer httpStatus;

	@Column(name = "n8n_response", length = 200)
	private String n8nResponse;

	@Column(length = 500)
	private String error;

	@Column(name = "date_create", nullable = false)
	private LocalDateTime dateCreate;

	@Column(name = "date_envio")
	private LocalDateTime dateEnvio;

	@Column(name = "date_confirmado")
	private LocalDateTime dateConfirmado;

	@PrePersist
	void prePersist() {
		if (dateCreate == null) dateCreate = LocalDateTime.now();
		if (estado == null) estado = SmsEstado.PENDIENTE;
		if (intentos == null) intentos = 0;
	}
}
