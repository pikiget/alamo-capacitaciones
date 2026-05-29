package com.cona.capacitacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.Campania;

@Repository
public interface ICampaniaRepository extends JpaRepository<Campania, Integer> {

    // Campañas activas del año actual
    @Query("select c from Campania c where c.estado = 'ACTIVA' and c.anio = :anio")
    List<Campania> findActivasByAnio(@Param("anio") int anio);

    // Única campaña activa (más reciente si hubiera más de una)
    @Query("select c from Campania c where c.estado = 'ACTIVA' order by c.anio desc, c.idCampania desc")
    List<Campania> findActivaOrderByAnioDesc();
    
    
    boolean existsByIdCampania(Integer idCampania);

    @Query("""
        SELECT c
        FROM Campania c
        ORDER BY c.idCampania DESC
    """)
    List<Campania> listarParaSelect();

    Optional<Campania> findByIdCampania(Integer idCampania);
}
