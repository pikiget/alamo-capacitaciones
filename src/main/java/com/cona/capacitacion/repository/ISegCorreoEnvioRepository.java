package com.cona.capacitacion.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cona.capacitacion.model.SegCorreoEnvio;

public interface ISegCorreoEnvioRepository extends JpaRepository<SegCorreoEnvio, Long> {

	List<SegCorreoEnvio> findTop30ByIdRegistroOrderByDateCreateDesc(Integer idRegistro);

	// opcional: para colas/reintentos automáticos a futuro
	List<SegCorreoEnvio> findTop200ByEstadoOrderByDateCreateAsc(String estado);
}