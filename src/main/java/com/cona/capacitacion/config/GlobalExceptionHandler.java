package com.cona.capacitacion.config;

import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

	// ✅ Ignorar recursos estáticos no encontrados (favicon, etc.)
	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<Void> handleNoResource(NoResourceFoundException ex) {
		return ResponseEntity.notFound().build();
	}

	@ExceptionHandler(IllegalArgumentException.class)
	public ResponseEntity<Map<String, Object>> handleIllegalArg(IllegalArgumentException ex) {
		
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("ok", false, "message", ex.getMessage()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
		
		Map<String, Object> errors = new HashMap<>();
		errors.put("ok", false);
		ex.getBindingResult().getFieldErrors().forEach(e -> errors.put(e.getField(), e.getDefaultMessage()));
		return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(errors);
	}

	// ⚠️ Solo RuntimeException de TU código — NO captura excepciones de Spring
	@ExceptionHandler(RuntimeException.class)
	public ResponseEntity<Map<String, Object>> handleRuntime(RuntimeException ex) {
		
		// Dejar pasar excepciones internas de Spring Security / MVC
		String pkg = ex.getClass().getPackageName();
		if (pkg.startsWith("org.springframework")) {
			throw ex; // re-lanzar para que Spring lo maneje
		}
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("ok", false, "message", ex.getMessage()));
	}
}
