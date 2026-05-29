package com.cona.capacitacion.service;

import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;

@Service

public class OcrClientService {

	private final WebClient client;

	public OcrClientService(@Value("${app.ocr.base-url}") String baseUrl) {
		this.client = WebClient.builder().baseUrl(baseUrl).build();
	}

	public Map<String, Object> analyze(MultipartFile file) {
		return client.post().uri("/analyze").contentType(MediaType.MULTIPART_FORM_DATA)
				.body(BodyInserters.fromMultipartData("file", new MultipartFileResource(file))).retrieve()
				.bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {
				}).block();
	}

	// helper para que WebClient acepte MultipartFile
	static class MultipartFileResource extends org.springframework.core.io.ByteArrayResource {
		private final String filename;

		MultipartFileResource(MultipartFile file) {
			super(getBytes(file));
			this.filename = file.getOriginalFilename();
		}

		@Override
		public String getFilename() {
			return filename;
		}

		private static byte[] getBytes(MultipartFile f) {
			try {
				return f.getBytes();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}
	}

}