package com.cona.capacitacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.Campania;
import com.cona.capacitacion.model.CursoCampania;

@Repository
public interface ICursoCampaniaRepository extends JpaRepository<CursoCampania, Integer> {

	// el que ya tienes con fetch (ok)
	@Query("""
			  select cc from CursoCampania cc
			  join fetch cc.curso cu
			  join fetch cc.campania ca
			  where cu.idCurso = :idCurso and ca.estado = 'ACTIVA'
			  order by ca.anio desc, ca.fechaInicio desc
			""")
	List<CursoCampania> findActivosByCurso(@Param("idCurso") Integer idCurso);

	// derivados correctos (usa propiedades anidadas)
    // 🔹 OJO: ahora el segundo parámetro es Campania.Estado
    Optional<CursoCampania> findTopByCurso_IdCursoAndCampania_EstadoOrderByCampania_AnioDescCampania_FechaInicioDesc(Integer idCurso, Campania.Estado estado);
	
    // derivados correctos (usa propiedades anidadas)
	Optional<CursoCampania> findByCurso_IdCursoAndCampania_IdCampania(Integer idCurso, Integer idCampania);

    @Query("""
        SELECT cc
        FROM CursoCampania cc
        JOIN FETCH cc.curso cu
        JOIN FETCH cc.campania ca
        WHERE cc.idCursoCampania = :idCursoCampania
    """)
    Optional<CursoCampania> findDetalleByIdCursoCampania(@Param("idCursoCampania") Integer idCursoCampania);

    
	@Query("""
			    SELECT cc
			    FROM CursoCampania cc
			    JOIN FETCH cc.curso c
			    JOIN FETCH cc.campania ca
			    WHERE ca.idCampania = :idCampania
			    ORDER BY c.nombreCurso
			""")
	List<CursoCampania> findAllByCampania(@Param("idCampania") Integer idCampania);

	Optional<CursoCampania> findByIdCursoCampaniaAndCampania_IdCampania(Integer idCursoCampania, Integer idCampania);
}