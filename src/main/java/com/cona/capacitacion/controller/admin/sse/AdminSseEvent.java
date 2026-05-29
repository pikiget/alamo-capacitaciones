package com.cona.capacitacion.controller.admin.sse;

import java.time.OffsetDateTime;
import java.util.Map;

public record AdminSseEvent(String type, // "import.procesado", "seguimiento.changed", ...
		String entity, // "IMPORT", "SEGUIMIENTO", "USUARIO", "DOCUMENTO", "DASHBOARD"
		String action, // "STAGING", "PROCESADO_OK", "UPDATED", "CREATED", "APPROVED", ...
		OffsetDateTime at, // timestamp
		Integer byAdminId, // admin que ejecutó
		Map<String, Object> meta // payload
) {
}