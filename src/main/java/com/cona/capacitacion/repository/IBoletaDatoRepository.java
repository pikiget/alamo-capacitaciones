package com.cona.capacitacion.repository;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.BoletaDato;

@Repository
public interface IBoletaDatoRepository extends JpaRepository<BoletaDato, Integer> {

	@Query("""
			  SELECT COUNT(bd)
			  FROM BoletaDato bd
			  JOIN bd.documento d
			  WHERE d.persona.idPersona = :idPersona
			    AND bd.empresaRuc = :ruc
			    AND bd.boletaFecha = :fecha
			""")
	long countDuplicado(@Param("idPersona") Integer idPersona, @Param("ruc") String ruc, @Param("fecha") LocalDate fecha);

	Optional<BoletaDato> findTopByDocumento_IdDocumentoOrderByDateCreateDesc(Integer idDocumento);

}