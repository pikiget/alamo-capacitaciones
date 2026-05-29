package com.cona.capacitacion.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cona.capacitacion.dto.EventoSeguimientoCreateRequest;
import com.cona.capacitacion.dto.EventoSeguimientoDTO;
import com.cona.capacitacion.model.EventoSeguimiento;
import com.cona.capacitacion.model.Registro;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.IEventoSeguimientoRepository;
import com.cona.capacitacion.repository.IRegistroRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class EventoSeguimientoService {

	private final IEventoSeguimientoRepository eventoRepo;
	private final IRegistroRepository registroRepo;
	private final IUsuarioRepository usuarioRepo;

	@Transactional(readOnly = true)
	public List<EventoSeguimientoDTO> listarPorRegistro(Integer idRegistro) {
		var list = eventoRepo.findByRegistro_IdRegistroOrderByFechaEventoDesc(idRegistro);
		return list.stream().map(this::toDto).toList();
	}

	@Transactional
	public EventoSeguimientoDTO crearEvento(Integer idRegistro, EventoSeguimientoCreateRequest req, Integer idAdmin) {

		Registro registro = registroRepo.findById(idRegistro)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Registro no existe"));

		Usuario admin = null;
		if (idAdmin != null) {
			admin = usuarioRepo.findById(idAdmin)
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Admin inválido"));
		}

		EventoSeguimiento ev = new EventoSeguimiento();
		ev.setRegistro(registro);
		ev.setAdmin(admin);

		ev.setTipoEvento(req.getTipoEvento().trim());
		ev.setCategoria(req.getCategoria());
		ev.setCanal(req.getCanal());
		ev.setDireccion(req.getDireccion());
		ev.setResultado(req.getResultado());
		ev.setDetalle(req.getDetalle());

		if (req.getFechaEvento() != null)
			ev.setFechaEvento(req.getFechaEvento());

		// auditoría (si quieres)
		ev.setUserCreate(idAdmin);

		ev = eventoRepo.save(ev);

		// opcional: actualizar snapshot "último evento"
		// (si quieres, lo hago en SeguimientoService para centralizar)

		return toDto(ev);
	}

	private EventoSeguimientoDTO toDto(EventoSeguimiento e) {
		EventoSeguimientoDTO dto = new EventoSeguimientoDTO();
		dto.setIdEvento(e.getIdEvento());
		dto.setIdRegistro(e.getRegistro() != null ? e.getRegistro().getIdRegistro() : null);

		dto.setTipoEvento(e.getTipoEvento());
		dto.setCategoria(e.getCategoria());
		dto.setCanal(e.getCanal());
		dto.setDireccion(e.getDireccion());
		dto.setResultado(e.getResultado());

		dto.setDetalle(e.getDetalle());
		dto.setFechaEvento(e.getFechaEvento());

		if (e.getAdmin() != null) {

			dto.setIdAdmin(e.getAdmin().getIdUsuario());

			// ✅ username directo (SIN persona)
			dto.setAdminUsername(e.getAdmin().getUsername());

			// opcional: nombre/apellidos si existe persona
			try {
				var p = e.getAdmin().getPersona();
				if (p != null)
					dto.setAdminNombre(((p.getNombres() == null ? "" : p.getNombres()) + " "
							+ (p.getApellidos() == null ? "" : p.getApellidos())).trim());
			} catch (Exception ignore) {
			}
		}

		return dto;
	}

}
