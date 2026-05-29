package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.SegSmsEnvio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ISegSmsEnvioRepository extends JpaRepository<SegSmsEnvio, Long> {

	List<SegSmsEnvio> findTop30ByIdRegistroOrderByDateCreateDesc(Integer idRegistro);
}
