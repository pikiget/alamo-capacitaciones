package com.cona.capacitacion.web.util;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import lombok.Getter;
import lombok.Setter;

@Component
@ConfigurationProperties(prefix = "labsmobile")
@Getter
@Setter
public class LabsMobileProps {
	
	private String baseUrl;
	private String username;
	private String token;
	private String defaultTpoa;
	private String ackUrl;
	private Integer timeoutMs = 8000;
}