package com.cona.capacitacion.controller.api.exceptionHandler;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import com.cona.capacitacion.controller.admin.imports.AdminImportController.ApiResp;

@RestControllerAdvice(annotations = RestController.class)
public class ApiExceptionHandler {

	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<ApiResp> handleRse(ResponseStatusException ex) {
		return ResponseEntity.status(ex.getStatusCode())
				.body(ApiResp.fail(ex.getReason() != null ? ex.getReason() : "Solicitud inválida.", null));
	}

	@ExceptionHandler(RuntimeException.class)
	public ResponseEntity<ApiResp> handleRuntime(RuntimeException ex) {
		String msg = ex.getMessage();
		if (msg == null || msg.isBlank())
			msg = "Ocurrió un error inesperado.";
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ApiResp.fail(msg, null));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiResp> handleAny(Exception ex) {
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
				.body(ApiResp.fail("Error interno del servidor.", null));
	}
}
