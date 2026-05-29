package com.cona.capacitacion.service;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LoginAttemptService {

	private static final int MAX_INTENTOS = 5;
	private static final long TIEMPO_BLOQUEO_SEGUNDOS = 5 * 60; // 5 minutos

	private record Intento(int contador, Instant bloqueadoHasta) {
	}

	private final ConcurrentHashMap<String, Intento> intentos = new ConcurrentHashMap<>();

	public void loginExitoso(String username) {
		intentos.remove(username);
	}

	public void loginFallido(String username) {
		Intento actual = intentos.getOrDefault(username, new Intento(0, null));
		int nuevoCont = actual.contador() + 1;
		Instant bloqueadoHasta = (nuevoCont >= MAX_INTENTOS) ? Instant.now().plusSeconds(TIEMPO_BLOQUEO_SEGUNDOS)
				: null;
		intentos.put(username, new Intento(nuevoCont, bloqueadoHasta));
	}

	public boolean estaBloqueado(String username) {
		Intento intento = intentos.get(username);
		if (intento == null || intento.bloqueadoHasta() == null)
			return false;
		if (Instant.now().isAfter(intento.bloqueadoHasta())) {
			intentos.remove(username);
			return false;
		}
		return true;
	}

	public long segundosRestantes(String username) {
		Intento intento = intentos.get(username);
		if (intento == null || intento.bloqueadoHasta() == null)
			return 0;
		return Math.max(0, intento.bloqueadoHasta().getEpochSecond() - Instant.now().getEpochSecond());
	}

	public int intentosFallidos(String username) {
		Intento intento = intentos.get(username);
		return intento == null ? 0 : intento.contador();
	}

	public int getMaxIntentos() {
		return MAX_INTENTOS;
	}
}