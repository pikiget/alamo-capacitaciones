package com.cona.capacitacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.Matricula;

@Repository
public interface IMatriculaRepository extends JpaRepository<Matricula, Integer> {

    boolean existsByRegistro_IdRegistro(Integer idRegistro);

    Optional<Matricula> findByRegistro_IdRegistro(Integer idRegistro);


	@Query("""
			    SELECT
			        m.idMatricula as idMatricula,
			        r.idRegistro as idRegistro,
			        u.idUsuario as idUsuario,
			        p.idPersona as idPersona,
			        cc.idCursoCampania as idCursoCampania,
			        c.idCampania as idCampania,
			        c.codigoCampania as codigoCampania,
			        cu.nombreCurso as nombreCurso
			    FROM Matricula m
			    JOIN m.registro r
			    JOIN r.usuario u
			    JOIN u.persona p
			    JOIN r.cursoCampania cc
			    JOIN r.campania c
			    JOIN cc.curso cu
			    WHERE p.dni = :dni
			      AND c.idCampania = :idCampania
			      AND r.estado = 'APROBADO'
			""")
	List<CertificadoMatriculaProjection> buscarMatriculasAprobadasPorDniYCampania(@Param("dni") String dni, @Param("idCampania") Integer idCampania);

	@Query("""
			    SELECT m
			    FROM Matricula m
			    JOIN FETCH m.registro r
			    WHERE r.usuario.idUsuario = :idUsuario
			      AND r.campania.idCampania = :idCampania
			""")
	Optional<Matricula> findByUsuarioAndCampania(@Param("idUsuario") Integer idUsuario,
			@Param("idCampania") Integer idCampania);

	@Query("""
			    SELECT m.codigoMatricula
			    FROM Matricula m
			    WHERE m.cursoCampania.idCursoCampania = :idCursoCampania
			      AND m.codigoMatricula IS NOT NULL
			      AND TRIM(m.codigoMatricula) <> ''
			    ORDER BY m.idMatricula ASC
			""")
	List<String> findCodigosByCursoCampania(@Param("idCursoCampania") Integer idCursoCampania);

	@Modifying
	@Query("DELETE FROM Matricula m WHERE m.registro.idRegistro = :idRegistro")
	void deleteByRegistroId(@Param("idRegistro") Integer idRegistro);

	
    Optional<Matricula> findByRegistro_IdRegistroAndEstado(Integer idRegistro, Matricula.Estado estado);

    // Cuenta matrículas VIGENTES de un grupo (para cálculo de cupo real)
    @Query("SELECT COUNT(m) FROM Matricula m WHERE m.idGrupo = :idGrupo AND m.estado = com.cona.capacitacion.model.Matricula.Estado.VIGENTE")
    long countVigentesByGrupo(@Param("idGrupo") Integer idGrupo);
}
