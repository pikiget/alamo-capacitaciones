package com.cona.capacitacion.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "tb_sms_outbox")
@Getter
@Setter
public class SmsOutbox {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_sms")
	private Long idSms;

	@Column(name = "contexto", nullable = false, length = 40)
	private String contexto = "CAMPANIA_POLITICA";

	@Column(name = "id_persona", nullable = false)
	private Integer idPersona;

	@Column(name = "id_usuario")
	private Integer idUsuario;

	@Column(name = "msisdn", nullable = false, length = 20)
	private String msisdn;

	@Column(name = "message", nullable = false, columnDefinition = "TEXT")
	private String message;

	@Column(name = "tpoa", length = 16)
	private String tpoa;

	@Column(name = "scheduled_at")
	private LocalDateTime scheduledAt;

	@Column(name = "scheduled_gmt")
	private LocalDateTime scheduledGmt;

	@Column(name = "test_mode", nullable = false)
	private Boolean testMode = false;

	@Column(name = "shortlink", nullable = false)
	private Boolean shortlink = false;

	@Column(name = "long_sms", nullable = false)
	private Boolean longSms = false;

	@Column(name = "ucs2", nullable = false)
	private Boolean ucs2 = false;

	@Column(name = "nofilter", nullable = false)
	private Boolean nofilter = false;

	@Column(name = "label", length = 255)
	private String label;

	@Column(name = "subid", length = 20)
	private String subid;

	@Column(name = "provider", nullable = false, length = 30)
	private String provider = "LABSMOBILE";

	@Column(name = "provider_subid", length = 40)
	private String providerSubid;

	@Enumerated(EnumType.STRING)
	@Column(name = "estado", nullable = false)
	private SmsEstado estado = SmsEstado.PENDIENTE;

	@Column(name = "intentos", nullable = false)
	private Integer intentos = 0;

	@Column(name = "http_status")
	private Integer httpStatus;

	@Column(name = "json_code")
	private Integer jsonCode;

	@Column(name = "json_message", length = 255)
	private String jsonMessage;

	@Column(name = "error", length = 500)
	private String error;

	@Column(name = "acklevel", length = 20)
	private String acklevel;

	@Column(name = "ack_status", length = 5)
	private String ackStatus;

	@Column(name = "ack_desc", length = 20)
	private String ackDesc;

	@Column(name = "ack_timestamp_gmt")
	private LocalDateTime ackTimestampGmt;

	@Column(name = "date_create", insertable = false, updatable = false)
	private LocalDateTime dateCreate;

	@Column(name = "date_envio")
	private LocalDateTime dateEnvio;

	@Column(name = "date_ultimo_intento")
	private LocalDateTime dateUltimoIntento;

	public enum SmsEstado {
		PENDIENTE, ENVIANDO, ENVIADO, ERROR, ENTREGADO, BLOQUEADO, EXPIRADO, RECHAZADO, UNDELIV, UNKNOWN
	}
}