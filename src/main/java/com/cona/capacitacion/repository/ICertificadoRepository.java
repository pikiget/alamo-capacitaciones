package com.cona.capacitacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.Certificado;

@Repository
public interface ICertificadoRepository extends JpaRepository<Certificado, Integer> {

	List<Certificado> findByIdMatriculaAndEstadoOrderByIdCertificadoDesc(Integer idMatricula, Certificado.EstadoCertificado estado);

	Optional<Certificado> findFirstByIdMatriculaAndEstadoOrderByIdCertificadoDesc(Integer idMatricula, Certificado.EstadoCertificado estado);
	
	
	@Query("""
			    SELECT c
			    FROM Certificado c
			    WHERE c.dni = :dni
			      AND c.estado = :estado
			    ORDER BY c.fechaCarga DESC, c.idCertificado DESC
			""")
	List<Certificado> listarActivosPorDni(@Param("dni") String dni, @Param("estado") Certificado.EstadoCertificado estado);

	@Query("""
			    SELECT c.idMatricula
			    FROM Certificado c
			    WHERE c.dni = :dni
			      AND c.estado = :estado
			      AND c.idMatricula IS NOT NULL
			""")
	List<Integer> listarMatriculasActivasPorDni(@Param("dni") String dni, @Param("estado") Certificado.EstadoCertificado estado);
}