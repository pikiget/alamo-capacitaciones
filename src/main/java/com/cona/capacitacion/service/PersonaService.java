package com.cona.capacitacion.service;

import org.springframework.stereotype.Service;

import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.repository.IPersonaRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor

public class PersonaService {
	
	private final IPersonaRepository personaRepo;

	public static class PersonaDto {
		public Integer idPersona;
		public String dni;
		public String nombres;
		public String apellidos;
		public String telefono;
		public String ubigeo;
	}
	
	public PersonaDto findPersona(String dni, Integer idPersona) {
		
		Persona p = null;

		if (idPersona != null) {
			p = personaRepo.findById(idPersona).orElse(null);
		} else if (dni != null && !dni.isBlank()) {
			p = personaRepo.findByDni(dni.trim()).orElse(null);
		}

		if (p == null) throw new RuntimeException("Persona no encontrada");

		PersonaDto dto = new PersonaDto();
		dto.idPersona = p.getIdPersona();
		dto.dni = p.getDni();
		dto.nombres = p.getNombres();
		dto.apellidos = p.getApellidos();
		dto.telefono = p.getTelefono();
		dto.ubigeo = null; // si luego quieres, lo llenamos con join ubigeo
		return dto;
	}

}