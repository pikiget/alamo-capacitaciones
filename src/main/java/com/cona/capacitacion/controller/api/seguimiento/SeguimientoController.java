package com.cona.capacitacion.controller.api.seguimiento;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.controller.admin.sse.AdminSseBus;
import com.cona.capacitacion.controller.admin.sse.AdminSseEvent;
import com.cona.capacitacion.model.EventoSeguimiento;
import com.cona.capacitacion.model.Grupo;
import com.cona.capacitacion.model.Matricula.Estado;
import com.cona.capacitacion.repository.IMatriculaRepository;
import com.cona.capacitacion.repository.IRegistroRepository;
import com.cona.capacitacion.repository.ISeguimientoRepository;
import com.cona.capacitacion.service.alamo.AlamoWebhookService;
import com.cona.capacitacion.service.grupo.GrupoCupoService;
import com.cona.capacitacion.service.correo.AutomatizacionInmediataService;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

import java.util.Objects;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@RestController
@RequestMapping("/api/seguimiento")
@RequiredArgsConstructor
public class SeguimientoController {

    private final ISeguimientoRepository repo;
    private final JdbcTemplate jdbc;
    private final WebSessionUtil sessionUtil;
    private final AdminSseBus sse;
    private final IMatriculaRepository matriculaRepo;
    private final IRegistroRepository registroRepo;
    private final GrupoCupoService grupoCupoService;
    private final AutomatizacionInmediataService automatizacionInmediataService;
    private final AlamoWebhookService alamoWebhook;
    
	public record SeguimientoSaveResponse(String status, String message, Integer idRegistro, String estadoRegistro) {
	}

	private record SeguimientoSnap(String condicionLlamada, String procedencia, Boolean mensajeEnviado,
			Boolean mensajeRespondio, Boolean linkZoomEnviado, Boolean ingresoZoom, Boolean salvadoZoom,
			String corteCampania, String condicionFinal, String observacion, String semaforo, String etapa,
			String estadoBoleta) {
	}

	public record RegistrarLlamadaReq(Integer idRegistro, String fechaLlamadaDt, // ISO: "2026-01-14T10:30"
			String resultado, // CONTESTO / NO_CONTESTO / NO_APLICA
			String observacion // opcional
	) {
	}

	public record RegistrarMensajeReq(Integer idRegistro, String canal, // WSP / CORREO / SMS
			String ref, // MSG_CONFIRMACION / MSG_NO_RESPUESTA / RECORDATORIO_2
			String observacion // opcional
	) {
	}

	public record SeguimientoSaveRequest(Integer idRegistro, String fechaLlamada, String condicionLlamada,
			String procedencia, Boolean mensajeEnviado, Boolean mensajeRespondio, Boolean linkZoomEnviado,
			Boolean ingresoZoom, Boolean salvadoZoom, String corteCampania, String condicionFinal, String observacion,
			String semaforo, String estadoBoleta, MatriculaInput matricula) {
	}

	public record MatriculaInput(String codigoMatricula, String inicioClase, // "YYYY-MM-DD" o null
			String terminoClase // "YYYY-MM-DD" o null
	) {
	}

	public record LlamadaRowDTO(Integer intento, LocalDateTime fechaEvento, EventoSeguimiento.Resultado resultado,
			String detalle, String adminUsername, String adminNombre) {
	}

	public record MensajeRowDTO(Integer intento, LocalDateTime fechaEvento, String canal, String refPlantilla,
			EventoSeguimiento.Resultado estadoActual, // RESPONDIO / NO_RESPONDIO / VISTO / null
			String detalle, String adminUsername, String adminNombre) {
	}

	public record SetMensajeResultadoReq(String resultado, // RESPONDIO / NO_RESPONDIO / VISTO
			String detalle // opcional
	) {
	}

	public record DpiPrevioDTO(boolean tieneDpiPrevio, int cantidadDpi, DpiPrevioUltimoDTO ultimo) {
	}

	public record DpiPrevioUltimoDTO(Integer idCampania, String codigoCampania, Integer anio, String curso,
			java.math.BigDecimal porcentajeInasistencia, java.time.LocalDate inicioDpi, java.time.LocalDate terminoDpi,
			String motivo, String observacion) {
	}
    
	public record BulkIdsReq(List<Integer> ids) {
	}

	public record BulkSemaforoReq(List<Integer> ids, String semaforo, String nota) {
	}

	public record BulkZoomReq(List<Integer> ids, String field, Boolean value, String nota) {
	}

	public record BulkMensajeReq(List<Integer> ids, String ref, String canal, String nota) {
	}
	
	
    private SeguimientoSnap getSnap(Integer idRegistro) {
        var sql = """
            SELECT 
              condicion_llamada,
              procedencia,
              mensaje_enviado,
              mensaje_respondio,
              link_zoom_enviado,
              ingreso_zoom,
              salvado_zoom,
              corte_campania,
              condicion_final,
              observacion,
              semaforo,
              etapa,
              estado_boleta
            FROM tb_seguimiento
            WHERE id_registro = ?
            """;

        var list = jdbc.query(sql, (rs, i) -> new SeguimientoSnap(
                rs.getString("condicion_llamada"),
                rs.getString("procedencia"),
                rs.getObject("mensaje_enviado") != null ? rs.getBoolean("mensaje_enviado") : null,
                rs.getObject("mensaje_respondio") != null ? rs.getBoolean("mensaje_respondio") : null,
                rs.getObject("link_zoom_enviado") != null ? rs.getBoolean("link_zoom_enviado") : null,
                rs.getObject("ingreso_zoom") != null ? rs.getBoolean("ingreso_zoom") : null,
                rs.getObject("salvado_zoom") != null ? rs.getBoolean("salvado_zoom") : null,
                rs.getString("corte_campania"),
                rs.getString("condicion_final"),
                rs.getString("observacion"),
                rs.getString("semaforo"),
                rs.getString("etapa"),
                rs.getString("estado_boleta")

        ), idRegistro);

        return list.isEmpty() ? null : list.get(0);
    }
    
    private void insertarEvento(Integer idRegistro,
		            Integer idAdmin,
		            String tipoEvento,
		            String categoria,
		            String canal,
		            String direccion,
		            String resultado,
		            String detalle) {
		
		jdbc.update("""
			INSERT INTO tb_evento_seguimiento
			(id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, fecha_evento, user_create)
			VALUES (?,?,?,?,?,?,?,?,NOW(),?)
			""",
			idRegistro,
			idAdmin,
			tipoEvento,
			categoria,
			canal,
			direccion,
			resultado,
			detalle,
			idAdmin
		);
		
		  jdbc.update("""
				    UPDATE tb_seguimiento
				    SET ultimo_contacto_dt = NOW(),
				        ultimo_evento_tipo = ?
				    WHERE id_registro = ?
				  """, tipoEvento, idRegistro);
	}
    
    private void generarEventosPorCambios(Integer idRegistro, Integer idAdmin, SeguimientoSnap before, SeguimientoSnap after) {
        if (after == null) return;

        // Si no existía antes (primer guardado)
        if (before == null) {
            insertarEvento(idRegistro, idAdmin,
                    "SEGUIMIENTO_CREADO",
                    "PROCESO", "SISTEMA", "N_A", "CONFIRMADO",
                    "Se creó el seguimiento inicial del registro.");
            return;
        }

        if (Boolean.FALSE.equals(before.linkZoomEnviado()) && Boolean.TRUE.equals(after.linkZoomEnviado())) {
            insertarEvento(idRegistro, idAdmin,
                    "ZOOM_LINK_ENVIADO",
                    "ZOOM", "CORREO", "SALIENTE", "ENVIADO",
                    "Se marcó 'link Zoom enviado'.");
        }

        if (Boolean.FALSE.equals(before.ingresoZoom()) && Boolean.TRUE.equals(after.ingresoZoom())) {
            insertarEvento(idRegistro, idAdmin,
                    "ZOOM_INGRESO_CONFIRMADO",
                    "ZOOM", "SISTEMA", "N_A", "CONFIRMADO",
                    "Se marcó 'ingresó al Zoom'.");
        }

        if (Boolean.FALSE.equals(before.salvadoZoom()) && Boolean.TRUE.equals(after.salvadoZoom())) {
            insertarEvento(idRegistro, idAdmin,
                    "ZOOM_REPROGRAMACION_ASISTIDA",
                    "ZOOM", "SISTEMA", "N_A", "CONFIRMADO",
                    "Se marcó 'salvado Zoom' (reprogramación).");
        }

        // Cambios de texto importantes
        if (!eq(before.condicionLlamada(), after.condicionLlamada()) && after.condicionLlamada() != null) {
            insertarEvento(idRegistro, idAdmin,
                    "RESULTADO_LLAMADA",
                    "CONTACTO", "LLAMADA", "SALIENTE",
                    "CONFIRMADO",
                    "Condición llamada: " + safe(before.condicionLlamada()) + " → " + safe(after.condicionLlamada()));
        }

        if (!eq(before.condicionFinal(), after.condicionFinal()) && after.condicionFinal() != null) {
            insertarEvento(idRegistro, idAdmin,
                    "CONDICION_FINAL_ACTUALIZADA",
                    "PROCESO", "SISTEMA", "N_A", "CONFIRMADO",
                    "Condición final: " + safe(before.condicionFinal()) + " → " + safe(after.condicionFinal()));
        }

        if (!eq(before.corteCampania(), after.corteCampania()) && after.corteCampania() != null) {
            insertarEvento(idRegistro, idAdmin,
                    "CORTE_CAMPANIA_ACTUALIZADO",
                    "PROCESO", "SISTEMA", "N_A", "CONFIRMADO",
                    "Corte campaña: " + safe(before.corteCampania()) + " → " + safe(after.corteCampania()));
        }

        // Observación: solo si cambió y no está vacía
        if (!eq(before.observacion(), after.observacion()) && after.observacion() != null && !after.observacion().isBlank()) {
            insertarEvento(idRegistro, idAdmin,
                    "OBSERVACION_ACTUALIZADA",
                    "PROCESO", "SISTEMA", "N_A", "CONFIRMADO",
                    after.observacion());
        }
        
        if (!eq(before.semaforo(), after.semaforo()) && after.semaforo() != null) {
            insertarEvento(idRegistro, idAdmin,
                "SEMAFORO_ACTUALIZADO",
                "PROCESO", "SISTEMA", "N_A", "CONFIRMADO",
                "Semáforo: " + safe(before.semaforo()) + " → " + safe(after.semaforo())
            );
        }
        
        if (!eq(before.estadoBoleta(), after.estadoBoleta()) && after.estadoBoleta() != null) {
            insertarEvento(idRegistro, idAdmin,
                "BOLETA_ESTADO_ACTUALIZADO",
                "DOCUMENTO", "SISTEMA", "N_A", "CONFIRMADO",
                "Estado boleta: " + safe(before.estadoBoleta()) + " → " + safe(after.estadoBoleta())
            );
        }
    }
    
    private String calcEtapa(SeguimientoSnap s, int llamadasCount) {
        if (s == null) return "NUEVO";

        // cierre final
        if (s.condicionFinal() != null && !s.condicionFinal().isBlank()) return "CIERRE";

        // boleta / validación
        if ("PENDIENTE".equalsIgnoreCase(s.estadoBoleta())) return "VALIDACION_APORTANTE";

        // zoom / reprogramación
        if (Boolean.TRUE.equals(s.salvadoZoom())) return "REPROGRAMACION";
        if (Boolean.TRUE.equals(s.ingresoZoom())) return "ZOOM_REALIZADO";
        if (Boolean.TRUE.equals(s.linkZoomEnviado())) return "ZOOM_PROGRAMADO";

        // contacto por llamadas (por eventos, no por “si cambió el combo”)
        if (llamadasCount >= 2) return "CONTACTO_2";
        if (llamadasCount >= 1) return "CONTACTO_1";

        // confirmación (si hubo mensaje, pero aún sin llamadas)								- Tiene que implementarse campo de CONFIRMACION
        // if (Boolean.TRUE.equals(s.mensajeEnviado())) return "CONFIRMACION_ENVIADA";

        return "NUEVO";
    }

    
    private int countLlamadas(Integer idRegistro) {
        Integer c = jdbc.queryForObject("""
            SELECT COUNT(*)
            FROM tb_evento_seguimiento
            WHERE id_registro = ? AND tipo_evento = 'LLAMADA'
        """, Integer.class, idRegistro);
        return (c == null) ? 0 : c;
    }

    private void recalcularYGuardarEtapa(Integer idRegistro, Integer idAdmin) {
        SeguimientoSnap snap = getSnap(idRegistro);
        int llamadas = countLlamadas(idRegistro);

        String etapaNueva = calcEtapa(snap, llamadas);

        jdbc.update("""
            UPDATE tb_seguimiento
            SET etapa = ?, date_update = NOW(), user_update = ?
            WHERE id_registro = ?
        """, etapaNueva, idAdmin, idRegistro);
    }
    
    
    private boolean eq(String a, String b) {
        return (a == null ? "" : a.trim()).equalsIgnoreCase(b == null ? "" : b.trim());
    }
    private String safe(String s) {
        return (s == null || s.isBlank()) ? "—" : s.trim();
    }
   
    @GetMapping("/{idRegistro}")
    public ResponseEntity<?> obtener(@PathVariable Integer idRegistro) {
    	
        return repo.findByRegistro_IdRegistro(idRegistro)
            .map(seg -> {
                java.util.Map<String, Object> body = new java.util.HashMap<>();

                // Opcional: idRegistro
                if (seg.getRegistro() != null) {
                    body.put("idRegistro", seg.getRegistro().getIdRegistro());
                }

                body.put("fechaLlamada",     seg.getFechaLlamadaDt());
                body.put("condicionLlamada", seg.getCondicionLlamada());
                body.put("procedencia",      seg.getProcedencia());
                body.put("mensajeEnviado",   seg.getMensajeEnviado());
                body.put("mensajeRespondio", seg.getMensajeRespondio());
                body.put("linkZoomEnviado",  seg.getLinkZoomEnviado());
                body.put("ingresoZoom",      seg.getIngresoZoom());
                body.put("salvadoZoom",      seg.getSalvadoZoom());
                body.put("corteCampania",    seg.getCorteCampania());
                body.put("condicionFinal",   seg.getCondicionFinal());
                body.put("observacion",      seg.getObservacion());
                body.put("semaforo", 		 seg.getSemaforo());
                body.put("etapa", 			 seg.getEtapa());
                body.put("estadoBoleta", 	 seg.getEstadoBoleta());
                body.put("ultimoEventoTipo", seg.getUltimoEventoTipo());
                body.put("ultimoContactoDt", seg.getUltimoContactoDt());
                
                Boolean esAportante = jdbc.queryForObject("""
                	    SELECT p.es_aportante
                	    FROM tb_registro r
                	    JOIN tb_usuario u  ON u.id_usuario = r.id_usuario
                	    JOIN tb_persona p  ON p.id_persona = u.id_persona
                	    WHERE r.id_registro = ?
                	""", Boolean.class, idRegistro);

                	body.put("esAportante", esAportante);

                
                return ResponseEntity.ok(body);
            })
            .orElse(ResponseEntity.notFound().build());
    }
    
    @Transactional
	@PostMapping
	public ResponseEntity<?> guardar(@RequestBody SeguimientoSaveRequest dto, HttpSession session) {
		try {
			if (dto.idRegistro() == null) {
				return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Falta idRegistro"));
			}

			Integer idRegistro = dto.idRegistro();
			Integer idAdmin = sessionUtil.getUserId(session);

			// snapshot BEFORE
			SeguimientoSnap before = getSnap(idRegistro);

			// Reglas server-side (no dependemos solo del front)
			boolean quiereMatricular = "MATRICULADO".equalsIgnoreCase(dto.condicionFinal() == null ? "" : dto.condicionFinal().trim());

			Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM tb_matricula WHERE id_registro = ?", Integer.class, idRegistro);
			boolean existeMatricula = (c != null && c > 0);

			// Si quiere matricular y NO existe matrícula, debe venir código
			if (quiereMatricular && !existeMatricula) {
				String codigo = (dto.matricula() != null) ? dto.matricula().codigoMatricula() : null;
				if (codigo == null || codigo.isBlank()) {
					return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Para finalizar como MATRICULADO debes registrar el código de matrícula."));
				}
			}

			// ── LÓGICA DE CUPO: resolver grupo antes de crear la matrícula ──
			Grupo grupoSeleccionado = null;
			if (quiereMatricular && !existeMatricula) {
				var reg = registroRepo.findById(idRegistro).orElseThrow();
				Integer idCursoCampania = reg.getCursoCampania().getIdCursoCampania();
				Integer idGrupoOriginal = reg.getIdGrupo();

				grupoSeleccionado = grupoCupoService.obtenerGrupoDisponibleParaMatricula(idCursoCampania, idGrupoOriginal);

				// Si el grupo cambió (el original estaba lleno), actualizar registro y auditar
				if (idGrupoOriginal == null || !grupoSeleccionado.getIdGrupo().equals(idGrupoOriginal)) {
					registroRepo.assignGrupoToRegistroForzado(idRegistro, grupoSeleccionado.getIdGrupo());

					String codigoOriginal = (idGrupoOriginal == null) ? "SIN GRUPO" :
						jdbc.queryForObject("SELECT codigo_grupo FROM tb_grupo WHERE id_grupo = ?",
							String.class, idGrupoOriginal);

					jdbc.update("""
						INSERT INTO tb_evento_seguimiento
						(id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, fecha_evento, user_create)
						VALUES (?,?,?,?,?,?,?,?,NOW(),?)
						""",
						idRegistro, idAdmin, "CAMBIO_GRUPO_POR_CUPO", "SISTEMA", "SISTEMA", "N_A", "NO_APLICA",
						"Registro movido de " + codigoOriginal + " a " + grupoSeleccionado.getCodigoGrupo()
							+ " porque el grupo original alcanzó su capacidad máxima.",
						idAdmin);
				}
			}

			jdbc.update("CALL sp_guardar_seguimiento(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
				    idRegistro,
				    dto.fechaLlamada(),
				    dto.condicionLlamada(),
				    (dto.procedencia() != null ? dto.procedencia() : "INDETERMINADO"),
				    dto.mensajeEnviado(),
				    dto.mensajeRespondio(),
				    dto.linkZoomEnviado(),
				    dto.ingresoZoom(),
				    dto.salvadoZoom(),
				    dto.corteCampania(),
				    dto.condicionFinal(),
				    dto.observacion(),
				    dto.semaforo(),
				    dto.estadoBoleta(),
				    idAdmin,
				    dto.matricula() != null ? dto.matricula().codigoMatricula() : null,
				    dto.matricula() != null ? java.sql.Date.valueOf(dto.matricula().inicioClase()) : null,
				    dto.matricula() != null ? java.sql.Date.valueOf(dto.matricula().terminoClase()) : null
			);

			// ── POST-SP: asignar id_grupo a la matrícula recién creada y controlar cupo ──
			if (quiereMatricular && grupoSeleccionado != null) {
				final Grupo grupoFinal = grupoSeleccionado;
				matriculaRepo.findByRegistro_IdRegistro(idRegistro).ifPresent(m -> {
					m.setIdGrupo(grupoFinal.getIdGrupo());
					matriculaRepo.save(m);
				});
				grupoCupoService.cerrarGrupoSiLleno(grupoFinal.getIdGrupo());
			}

			if (quiereMatricular) {
			    final Integer idRegistroFinal = idRegistro;

			    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			        @Override
			        public void afterCommit() {
			            try {
			                automatizacionInmediataService.notificarConfirmacionMatriculaPorRegistro(idRegistroFinal);
			            } catch (Exception e) {
			                System.err.println("No se pudo enviar notificación de confirmación de matrícula: " + e.getMessage());
			            }
			        }
			    });
			}
			
			
			// snapshot AFTER
			SeguimientoSnap after = getSnap(idRegistro);

			recalcularYGuardarEtapa(idRegistro, idAdmin);
			generarEventosPorCambios(idRegistro, idAdmin, before, after);

			String estado = jdbc.queryForObject("SELECT estado FROM tb_registro WHERE id_registro = ?", String.class, idRegistro);
			
			sse.publish(new AdminSseEvent(
				    "seguimiento.changed",
				    "SEGUIMIENTO",
				    "UPDATED",
				    OffsetDateTime.now(),
				    idAdmin,
				    Map.of("idRegistro", idRegistro, "estadoRegistro", estado)
			));
			
			return ResponseEntity.ok(new SeguimientoSaveResponse("OK", "Seguimiento guardado", idRegistro, estado));

		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.internalServerError().body(Map.of("status", "ERROR", "message", "Error al guardar seguimiento: " + e.getMessage()));
		}
	}
    
	@Transactional
	@PostMapping("/evento/llamada")
	public ResponseEntity<?> registrarLlamada(@RequestBody RegistrarLlamadaReq req, HttpSession session) {

		Integer idAdmin = sessionUtil.getUserId(session);

		if (req.idRegistro() == null) return ResponseEntity.badRequest().body("Falta idRegistro");
		if (req.resultado() == null || req.resultado().isBlank()) return ResponseEntity.badRequest().body("Falta resultado");

		// 1) calcular intento de llamada = count + 1
		Integer intento = jdbc.queryForObject("""
				SELECT COALESCE(MAX(intento),0) + 1
				FROM tb_evento_seguimiento
				WHERE id_registro = ? AND tipo_evento = 'LLAMADA'
		""", Integer.class, req.idRegistro());

		
		// Guardamos también el valor en detalle para lectura humana
		String detalle = "Intento #" + intento + " | Resultado: " + req.resultado() + (req.observacion() != null && !req.observacion().isBlank() ? " | Obs: " + req.observacion().trim() : "");

		jdbc.update(
				"""
					INSERT INTO tb_evento_seguimiento
					(id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, intento, fecha_evento, user_create)
					VALUES (?,?,?,?,?,?,?,?,?, NOW(),?)
				""",
		req.idRegistro(), idAdmin, "LLAMADA", "CONTACTO", "LLAMADA", "SALIENTE", req.resultado(), detalle, intento,idAdmin);

		// 3) actualizar "último contacto" y el último tipo de evento en seguimiento
				
		jdbc.update("""
				  UPDATE tb_seguimiento
				  SET fecha_llamada_dt = (
				        SELECT fecha_evento
				        FROM tb_evento_seguimiento
				        WHERE id_registro = ?
				          AND tipo_evento = 'LLAMADA'
				          AND intento = ?
				        ORDER BY fecha_evento DESC
				        LIMIT 1
				      ),
				      condicion_llamada = ?,
				      observacion = CASE
				          WHEN ? IS NULL OR ? = '' THEN observacion
				          ELSE ?
				      END,
				      ultimo_contacto_dt = NOW(),
				      ultimo_evento_tipo = 'LLAMADA',
				      date_update = NOW(),
				      user_update = ?
				  WHERE id_registro = ?
				""", 
				req.idRegistro(), intento, req.resultado(), 
				req.observacion(), req.observacion(),
				req.observacion(), idAdmin, req.idRegistro()
		);

		// Recalcular ETAPA
		recalcularYGuardarEtapa(req.idRegistro(), idAdmin);
		
		
		
		sse.publish(new AdminSseEvent(
			    "seguimiento.changed",
			    "SEGUIMIENTO",
			    "CALL_LOGGED",
			    OffsetDateTime.now(),
			    idAdmin,
			    Map.of("idRegistro", req.idRegistro(), "intento", intento)
		));

		if (idAdmin != null) {
			alamoWebhook.enviarEvento(idAdmin, "LLAMADA", "LLAMADA", req.resultado(),
					req.observacion(), req.idRegistro());
		}

		return ResponseEntity.ok(Map.of("status", "OK", "intento", intento));
	}
	
	@Transactional
	@PostMapping("/evento/mensaje")
	public ResponseEntity<?> registrarMensaje(@RequestBody RegistrarMensajeReq req, HttpSession session) {

		Integer idAdmin = sessionUtil.getUserId(session);

		if (req.idRegistro() == null) return ResponseEntity.badRequest().body("Falta idRegistro");

		Integer intento = jdbc.queryForObject("""
				    SELECT COALESCE(MAX(intento),0) + 1
				    FROM tb_evento_seguimiento
				    WHERE id_registro = ? AND tipo_evento = 'MENSAJE'
				""", Integer.class, req.idRegistro());

		String canal = (req.canal() == null || req.canal().isBlank()) ? "WSP" : req.canal().trim();
		String ref = (req.ref() == null || req.ref().isBlank()) ? null : req.ref().trim();

		  String detalle = "Intento #" + intento 
				  + (ref != null ? " | Ref: " + ref : "")
				  + (req.observacion()!=null && !req.observacion().isBlank() ? " | Obs: " + req.observacion().trim() : "");

		jdbc.update(
				"""
					INSERT INTO tb_evento_seguimiento
					(id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, intento, ref, fecha_evento, user_create)
					VALUES (?,?,?,?,?,?,?,?,?,?,NOW(),?)
				""",
			req.idRegistro(), idAdmin, "MENSAJE", "CONTACTO", canal, "SALIENTE", "ENVIADO", detalle, intento, ref,
			idAdmin);

		  // Actualiza seguimiento como “último contacto”
			boolean afectaChecks = isNoRespondioRef(ref);

			jdbc.update("""
					  UPDATE tb_seguimiento
					  SET
					      -- ✅ siempre actualiza el “último contacto/evento”
					      ultimo_contacto_dt = NOW(),
					      ultimo_evento_tipo = 'MENSAJE',
					      date_update = NOW(),
					      user_update = ?,

					      -- ✅ SOLO si es NO_RESPONDIO, toca los checkboxes
					      mensaje_enviado = CASE WHEN ? THEN TRUE ELSE mensaje_enviado END,
					      mensaje_respondio = CASE WHEN ? THEN FALSE ELSE mensaje_respondio END
					  WHERE id_registro = ?
					""", idAdmin, afectaChecks, // para mensaje_enviado
					afectaChecks, // para mensaje_respondio
					req.idRegistro());

		// Recalcular ETAPA
		recalcularYGuardarEtapa(req.idRegistro(), idAdmin);
		
		
		
		sse.publish(new AdminSseEvent(
			    "seguimiento.changed",
			    "SEGUIMIENTO",
			    "MESSAGE_LOGGED",
			    OffsetDateTime.now(),
			    idAdmin,
			    Map.of("idRegistro", req.idRegistro(), "intento", intento)
		));

		if (idAdmin != null) {
			alamoWebhook.enviarEvento(idAdmin, "MENSAJE", canal, "ENVIADO",
					req.observacion(), req.idRegistro());
		}

		return ResponseEntity.ok(Map.of("status", "OK", "intento", intento));
	}
	
	@GetMapping("/{idRegistro}/llamadas")
	public List<LlamadaRowDTO> listarLlamadas(@PathVariable Integer idRegistro) {
		return jdbc.query("""
				  SELECT e.intento, e.fecha_evento, e.resultado, e.detalle,
				         u.username AS admin_username
				  FROM tb_evento_seguimiento e
				  LEFT JOIN tb_usuario u ON u.id_usuario = e.id_admin
				  WHERE e.id_registro = ?
				    AND e.tipo_evento = 'LLAMADA'
				  ORDER BY e.intento DESC, e.fecha_evento DESC
				""",
				(rs, i) -> new LlamadaRowDTO(
						rs.getInt("intento"), 
						rs.getTimestamp("fecha_evento").toLocalDateTime(),
						EventoSeguimiento.Resultado.valueOf(rs.getString("resultado")), 
						rs.getString("detalle"),
						rs.getString("admin_username"), 
						null
				), idRegistro);
	}
	
	
	@GetMapping("/{idRegistro}/mensajes")
	public List<MensajeRowDTO> listarMensajes(@PathVariable Integer idRegistro) {
		return jdbc.query("""
				  SELECT 
				  m.intento,
				  m.fecha_evento,
				  m.canal,
				  m.ref AS ref_plantilla,
				  m.detalle,
				  u.username AS admin_username,
				         (
				           SELECT r.resultado
				           FROM tb_evento_seguimiento r
				           WHERE r.id_registro = m.id_registro
				             AND r.tipo_evento = 'MENSAJE_RESULTADO'
				             AND r.ref = CONCAT('MSG#', m.intento)
				           ORDER BY r.fecha_evento DESC
				           LIMIT 1
				         ) AS estado_actual
				  FROM tb_evento_seguimiento m
				  LEFT JOIN tb_usuario u ON u.id_usuario = m.id_admin
				  WHERE m.id_registro = ?
				    AND m.tipo_evento = 'MENSAJE'
				  ORDER BY m.intento DESC, m.fecha_evento DESC
				""", (rs, i) -> {
			String ea = rs.getString("estado_actual");
			EventoSeguimiento.Resultado estado = (ea == null || ea.isBlank()) ? null : EventoSeguimiento.Resultado.valueOf(ea);
			return new MensajeRowDTO(rs.getInt("intento"), 
					rs.getTimestamp("fecha_evento").toLocalDateTime(),
					rs.getString("canal"), 
					rs.getString("ref_plantilla"), 
					estado, rs.getString("detalle"),
					rs.getString("admin_username"), 
					null
			);
		}, idRegistro);
	}
	
	@Transactional
	@PostMapping("/{idRegistro}/mensajes/{intento}/resultado")
	public ResponseEntity<?> setMensajeResultado(@PathVariable Integer idRegistro, @PathVariable Integer intento,
			@RequestBody SetMensajeResultadoReq req, HttpSession session) {
		
		Integer idAdmin = sessionUtil.getUserId(session);

		if (req == null || req.resultado() == null || req.resultado().isBlank()) return ResponseEntity.badRequest().body("Falta resultado");

		// validar que exista el mensaje intento
		Integer existe = jdbc.queryForObject("""
				  SELECT COUNT(*)
				  FROM tb_evento_seguimiento
				  WHERE id_registro = ?
				    AND tipo_evento = 'MENSAJE'
				    AND intento = ?
				""", Integer.class, idRegistro, intento);

		if (existe == null || existe == 0) return ResponseEntity.badRequest().body("No existe el mensaje #" + intento);

		// evitar duplicado si no cambió (igual a tu lógica actual)
		String last = null;
		var lastList = jdbc.query("""
				  SELECT resultado
				  FROM tb_evento_seguimiento
				  WHERE id_registro = ?
				    AND tipo_evento = 'MENSAJE_RESULTADO'
				    AND ref = ?
				  ORDER BY fecha_evento DESC
				  LIMIT 1
				""", (rs, i) -> rs.getString("resultado"), idRegistro, "MSG#" + intento);

		if (!lastList.isEmpty()) last = lastList.get(0);
		if (last != null && last.equalsIgnoreCase(req.resultado().trim()))
			return ResponseEntity.ok(Map.of("status", "SKIPPED", "reason", "SIN_CAMBIOS"));

		String det = "Mensaje #" + intento + " | Resultado: " + req.resultado()
				+ (req.detalle() != null && !req.detalle().isBlank() ? " | " + req.detalle().trim() : "");

		jdbc.update(
				"""
					INSERT INTO tb_evento_seguimiento
					(id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, ref, fecha_evento, user_create)
					VALUES (?,?,?,?,?,?,?,?,?,NOW(),?)
				""",
				idRegistro, idAdmin, "MENSAJE_RESULTADO", "CONTACTO", "WSP", "ENTRANTE", req.resultado().trim(), det,
				"MSG#" + intento, idAdmin);

		// snapshot en tb_seguimiento (igual a tu lógica, pero simplificada: el “último
		// mensaje” es el MAX(intento))
		Integer ultimoMsgNoResp = jdbc.queryForObject("""
				    SELECT MAX(intento)
				    FROM tb_evento_seguimiento
				    WHERE id_registro = ?
				      AND tipo_evento = 'MENSAJE'
				      AND UPPER(COALESCE(ref,'')) LIKE 'NO_RESPONDIO%'
				""", Integer.class, idRegistro);

		
		Boolean estadoRespondio = null;
		if (ultimoMsgNoResp != null) {
			var resList = jdbc.query("""
					    SELECT resultado
					    FROM tb_evento_seguimiento
					    WHERE id_registro = ?
					      AND tipo_evento = 'MENSAJE_RESULTADO'
					      AND ref = ?
					    ORDER BY fecha_evento DESC
					    LIMIT 1
					""", (rs, i) -> rs.getString("resultado"), idRegistro, "MSG#" + ultimoMsgNoResp);

			if (!resList.isEmpty()) {
				String r = resList.get(0);
				if ("RESPONDIO".equalsIgnoreCase(r)) estadoRespondio = true;
				else if ("NO_RESPONDIO".equalsIgnoreCase(r) || "VISTO".equalsIgnoreCase(r)) estadoRespondio = false;
			}

			// ✅ aquí sí actualizas checks porque está ligado a NO_RESPONDIO
			jdbc.update("""
					    UPDATE tb_seguimiento
					    SET mensaje_respondio = ?,
					        mensaje_enviado = TRUE,
					        ultimo_contacto_dt = NOW(),
					        ultimo_evento_tipo = 'MENSAJE_RESULTADO',
					        date_update = NOW(),
					        user_update = ?
					    WHERE id_registro = ?
					""", estadoRespondio, idAdmin, idRegistro);

		} else {
			// ✅ NO hay NO_RESPONDIO registrado: no tocar checks
			jdbc.update("""
					    UPDATE tb_seguimiento
					    SET ultimo_contacto_dt = NOW(),
					        ultimo_evento_tipo = 'MENSAJE_RESULTADO',
					        date_update = NOW(),
					        user_update = ?
					    WHERE id_registro = ?
					""", idAdmin, idRegistro);
		}
		

		jdbc.update("""
				  UPDATE tb_seguimiento
				  SET mensaje_respondio = ?,
				      mensaje_enviado = TRUE,
				      ultimo_contacto_dt = NOW(),
				      ultimo_evento_tipo = 'MENSAJE_RESULTADO',
				      date_update = NOW(),
				      user_update = ?
				  WHERE id_registro = ?
				""", estadoRespondio, idAdmin, idRegistro);

		recalcularYGuardarEtapa(idRegistro, idAdmin);

		sse.publish(new AdminSseEvent("seguimiento.changed", "SEGUIMIENTO", "MESSAGE_RESULT", OffsetDateTime.now(),
				idAdmin, Map.of("idRegistro", idRegistro, "intento", intento, "resultado", req.resultado())));

		return ResponseEntity.ok(Map.of("status", "OK"));
	}
	
	@GetMapping("/{idRegistro}/dpi-previo")
	public ResponseEntity<?> obtenerDpiPrevio(@PathVariable Integer idRegistro, HttpSession session) {

	    // ✅ Si tienes validación de admin, úsala (ajusta al método real de tu WebSessionUtil)
	    // sessionUtil.requireAdmin(session);

	    // 1) Contar DPI previos
	    Integer count = jdbc.queryForObject("""
	        SELECT COUNT(*)
	        FROM tb_registro r_actual
	        JOIN tb_registro r_prev
	          ON r_prev.id_usuario = r_actual.id_usuario
	         AND r_prev.id_campania <> r_actual.id_campania
	        JOIN tb_matricula m
	          ON m.id_registro = r_prev.id_registro
	        JOIN tb_resultado_academico ra
	          ON ra.id_matricula = m.id_matricula
	        WHERE r_actual.id_registro = ?
	          AND ra.dpi = 'DPI'
	        """, Integer.class, idRegistro);

	    int cantidad = (count == null ? 0 : count);

	    // si no hay DPI, responde simple
	    if (cantidad == 0) {
	        return ResponseEntity.ok(new DpiPrevioDTO(false, 0, null));
	    }

	    // 2) Traer el último DPI previo (más reciente)
	    var ultimoSql = """
	        SELECT
	          r_prev.id_campania              AS id_campania,
	          c.codigo_campania              AS codigo_campania,
	          c.anio                          AS anio,
	          cu.nombre_curso                 AS curso,
	          ra.porcentaje_inasistencia      AS porcentaje_inasistencia,
	          ra.inicio_dpi                   AS inicio_dpi,
	          ra.termino_dpi                  AS termino_dpi,
	          ra.motivo_especifico            AS motivo,
	          ra.observacion_final            AS observacion,
	          ra.date_update                  AS date_update
	        FROM tb_registro r_actual
	        JOIN tb_registro r_prev
	          ON r_prev.id_usuario = r_actual.id_usuario
	         AND r_prev.id_campania <> r_actual.id_campania
	        JOIN tb_matricula m
	          ON m.id_registro = r_prev.id_registro
	        JOIN tb_resultado_academico ra
	          ON ra.id_matricula = m.id_matricula
	         AND ra.dpi = 'DPI'
	        JOIN tb_campania c
	          ON c.id_campania = r_prev.id_campania
	        JOIN tb_curso_campania cc
	          ON cc.id_curso_campania = r_prev.id_curso_campania
	        JOIN tb_curso cu
	          ON cu.id_curso = cc.id_curso
	        WHERE r_actual.id_registro = ?
	        ORDER BY COALESCE(ra.termino_dpi, ra.inicio_dpi, DATE(ra.date_update)) DESC, ra.date_update DESC
	        LIMIT 1
	        """;

	    var list = jdbc.query(ultimoSql, (rs, i) -> new DpiPrevioUltimoDTO(
	            rs.getObject("id_campania", Integer.class),
	            rs.getString("codigo_campania"),
	            rs.getObject("anio", Integer.class),
	            rs.getString("curso"),
	            rs.getBigDecimal("porcentaje_inasistencia"),
	            rs.getObject("inicio_dpi", java.time.LocalDate.class),
	            rs.getObject("termino_dpi", java.time.LocalDate.class),
	            rs.getString("motivo"),
	            rs.getString("observacion")
	    ), idRegistro);

	    DpiPrevioUltimoDTO ultimo = list.isEmpty() ? null : list.get(0);

	    return ResponseEntity.ok(new DpiPrevioDTO(true, cantidad, ultimo));
	}

	
	// Para CHECKLIST
	
	@Transactional
	@PostMapping("/bulk/semaforo")
	public ResponseEntity<?> bulkSemaforo(@RequestBody BulkSemaforoReq req, HttpSession session) {
		Integer idAdmin = sessionUtil.getUserId(session);

		var ids = (req.ids() == null) ? List.<Integer>of() : req.ids().stream().filter(Objects::nonNull).distinct().toList();
		if (ids.isEmpty())
			return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Lista vacía"));
		if (req.semaforo() == null || req.semaforo().isBlank())
			return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Falta semáforo"));

		// límite de seguridad
		if (ids.size() > 2000)
			return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Demasiados registros (máx 2000)"));

		for (Integer idRegistro : ids) {
			SeguimientoSnap before = getSnap(idRegistro);

			jdbc.update("""
					    UPDATE tb_seguimiento
					    SET semaforo = ?, date_update = NOW(), user_update = ?
					    WHERE id_registro = ?
					""", req.semaforo().trim().toUpperCase(), idAdmin, idRegistro);

			SeguimientoSnap after = getSnap(idRegistro);

			// evento estandar
			insertarEvento(idRegistro, idAdmin, "SEMAFORO_ACTUALIZADO", "PROCESO", "SISTEMA", "N_A", "CONFIRMADO",
					"Semáforo: " + safe(before == null ? null : before.semaforo()) + " → "
							+ safe(after == null ? null : after.semaforo())
							+ (req.nota() != null && !req.nota().isBlank() ? " | Nota: " + req.nota().trim() : ""));

			recalcularYGuardarEtapa(idRegistro, idAdmin);
		}

		sse.publish(new AdminSseEvent("seguimiento.bulk", "SEGUIMIENTO", "BULK_SEMAFORO", OffsetDateTime.now(), idAdmin, Map.of("count", ids.size())));

		return ResponseEntity.ok(Map.of("status", "OK", "updated", ids.size()));
	}
	
	@Transactional
	@PostMapping("/bulk/zoom")
	public ResponseEntity<?> bulkZoom(@RequestBody BulkZoomReq req, HttpSession session) {
		Integer idAdmin = sessionUtil.getUserId(session);

		var ids = (req.ids() == null) ? List.<Integer>of() : req.ids().stream().filter(Objects::nonNull).distinct().toList();
		if (ids.isEmpty()) return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Lista vacía"));
		if (req.field() == null || req.field().isBlank()) return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Falta field"));
		if (req.value() == null) return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Falta value"));

		String field = req.field().trim();
		if (!field.equals("link_zoom_enviado") && !field.equals("ingreso_zoom")) {
			return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Field no permitido"));
		}

		if (ids.size() > 2000)
			return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Demasiados registros (máx 2000)"));

		for (Integer idRegistro : ids) {
			SeguimientoSnap before = getSnap(idRegistro);

			// update dinámico seguro (por whitelist)
			jdbc.update("""
					    UPDATE tb_seguimiento
					    SET %s = ?, date_update = NOW(), user_update = ?
					    WHERE id_registro = ?
					""".formatted(field), req.value(), idAdmin, idRegistro);

			SeguimientoSnap after = getSnap(idRegistro);

			// eventos específicos (alineado a tu lógica)
			if (field.equals("link_zoom_enviado")) {
				insertarEvento(idRegistro, idAdmin, req.value() ? "ZOOM_LINK_ENVIADO" : "ZOOM_LINK_REVERTIDO", "ZOOM",
						"SISTEMA", "N_A", "CONFIRMADO",
						(req.value() ? "Se marcó 'link Zoom enviado'." : "Se desmarcó 'link Zoom enviado'.")
								+ (req.nota() != null && !req.nota().isBlank() ? " | Nota: " + req.nota().trim() : ""));
			} else {
				insertarEvento(idRegistro, idAdmin, req.value() ? "ZOOM_INGRESO_CONFIRMADO" : "ZOOM_INGRESO_REVERTIDO",
						"ZOOM", "SISTEMA", "N_A", "CONFIRMADO",
						(req.value() ? "Se marcó 'ingresó al Zoom'." : "Se desmarcó 'ingresó al Zoom'.")
								+ (req.nota() != null && !req.nota().isBlank() ? " | Nota: " + req.nota().trim() : ""));
			}

			recalcularYGuardarEtapa(idRegistro, idAdmin);
		}

		sse.publish(new AdminSseEvent("seguimiento.bulk", "SEGUIMIENTO", "BULK_ZOOM", OffsetDateTime.now(), idAdmin, Map.of("count", ids.size(), "field", field, "value", req.value())));

		return ResponseEntity.ok(Map.of("status", "OK", "updated", ids.size()));
	}
	
	@Transactional
	@PostMapping("/bulk/mensaje")
	public ResponseEntity<?> bulkMensaje(@RequestBody BulkMensajeReq req, HttpSession session) {
		Integer idAdmin = sessionUtil.getUserId(session);

		var ids = (req.ids() == null) ? List.<Integer>of() : req.ids().stream().filter(Objects::nonNull).distinct().toList();
		if (ids.isEmpty()) return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Lista vacía"));

		String ref = (req.ref() == null || req.ref().isBlank()) ? null : req.ref().trim();
		boolean afectaChecks = isNoRespondioRef(ref);
		
		if (ref == null) return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Falta ref"));

		String canal = (req.canal() == null || req.canal().isBlank()) ? "WSP" : req.canal().trim().toUpperCase();
		String nota = (req.nota() == null) ? "" : req.nota().trim();

		if (ids.size() > 2000) return ResponseEntity.badRequest().body(Map.of("status", "ERROR", "message", "Demasiados registros (máx 2000)"));

		for (Integer idRegistro : ids) {
			// intento = max + 1 por registro
			Integer intento = jdbc.queryForObject("""
					    SELECT COALESCE(MAX(intento),0) + 1
					    FROM tb_evento_seguimiento
					    WHERE id_registro = ? AND tipo_evento = 'MENSAJE'
					""", Integer.class, idRegistro);

			String detalle = "Intento #" + intento + " | Ref: " + ref + (!nota.isBlank() ? " | Obs: " + nota : "");

			jdbc.update(
					"""
							    INSERT INTO tb_evento_seguimiento
							    (id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, intento, ref, fecha_evento, user_create)
							    VALUES (?,?,?,?,?,?,?,?,?,?,NOW(),?)
							""",
					idRegistro, idAdmin, "MENSAJE", "CONTACTO", canal, "SALIENTE", "ENVIADO", detalle, intento, ref,
					idAdmin);

			// marca flags en seguimiento + último contacto/evento
			jdbc.update("""
					    UPDATE tb_seguimiento
					    SET
					        ultimo_contacto_dt = NOW(),
					        ultimo_evento_tipo = 'MENSAJE',
					        date_update = NOW(),
					        user_update = ?,

					        mensaje_enviado = CASE WHEN ? THEN TRUE ELSE mensaje_enviado END,
					        mensaje_respondio = CASE WHEN ? THEN FALSE ELSE mensaje_respondio END
					    WHERE id_registro = ?
					""", idAdmin, afectaChecks, afectaChecks, idRegistro);

			recalcularYGuardarEtapa(idRegistro, idAdmin);
		}

		sse.publish(new AdminSseEvent("seguimiento.bulk", "SEGUIMIENTO", "BULK_MENSAJE", OffsetDateTime.now(), idAdmin, Map.of("count", ids.size(), "ref", ref, "canal", canal)));

		return ResponseEntity.ok(Map.of("status", "OK", "logged", ids.size()));
	}
	
	
	// VALIDAR Ref para actualizar checkboxes
	
	private boolean isNoRespondioRef(String ref) {
		if (ref == null)
			return false;
		String r = ref.trim().toUpperCase();
		return r.startsWith("NO_RESPONDIO"); // NO_RESPONDIO_1, NO_RESPONDIO_2, etc.
	}

}
