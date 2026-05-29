package com.cona.capacitacion.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

	@Bean
	public WebClient webClient() {
		// buffer grande por si hay error bodies grandes
		ExchangeStrategies strategies = ExchangeStrategies.builder().codecs(c -> c.defaultCodecs().maxInMemorySize(2 * 1024 * 1024)).build();

		return WebClient.builder().exchangeStrategies(strategies).build();
	}
}