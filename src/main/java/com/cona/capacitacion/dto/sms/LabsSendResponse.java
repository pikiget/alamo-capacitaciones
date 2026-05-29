package com.cona.capacitacion.dto.sms;

import lombok.Data;

@Data
public class LabsSendResponse {
	
	private String subid;
	private Integer code;
	private String message;
}