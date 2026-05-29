package com.cona.capacitacion.service;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class RucConsultaService {

	private final RestTemplate restTemplate;

	@Value("${apisperu.token}")
	private String token;

	public RucConsultaService(RestTemplateBuilder builder) {
		this.restTemplate = builder.build();
	}

	public record RucApiResp(String ruc, String razonSocial, String nombreComercial, String direccion, String estado,
			String condicion, String departamento, String provincia, String distrito, String ubigeo) {
	}
	
	public RucApiResp consultarRuc(String ruc) {
		String clean = limpiarRuc(ruc);
		if (clean == null) {
			throw new IllegalArgumentException("RUC inválido");
		}

		String url = "https://dniruc.apisperu.com/api/v1/ruc/" + clean + "?token=" + token;

		ResponseEntity<Map> resp = restTemplate.getForEntity(url, Map.class);
		Map body = resp.getBody();

		if (body == null || body.isEmpty()) {
			throw new IllegalStateException("La API de RUC no devolvió datos");
		}

		if (Boolean.FALSE.equals(body.get("success"))) {
			throw new IllegalArgumentException(String.valueOf(body.getOrDefault("message", "No se encontraron resultados")));
		}

		return new RucApiResp(
				str(body.get("ruc")),
				str(body.get("razonSocial")),
				str(body.get("nombreComercial")),
				str(body.get("direccion")),
				str(body.get("estado")),
				str(body.get("condicion")),
				str(body.get("departamento")),
				str(body.get("provincia")),
				str(body.get("distrito")),
				str(body.get("ubigeo"))
		);
	}

	private static String limpiarRuc(String ruc) {
		if (ruc == null)
			return null;
		String x = ruc.replaceAll("\\D", "");
		return x.matches("\\d{11}") ? x : null;
	}

	private static String str(Object o) {
		if (o == null)
			return null;
		String s = String.valueOf(o).trim();
		return s.isBlank() ? null : s;
	}
}