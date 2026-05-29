package com.cona.capacitacion.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.Persona;

@Repository

public interface IPersonaRepository extends JpaRepository<Persona, Integer> {

    boolean existsByDni(String dni);

    @Modifying
    @Query("update Persona p set p.esAportante = :val where p.idPersona = :idPersona")
    int updateEsAportante(@Param("idPersona") Integer idPersona, @Param("val") boolean val);
    
    Optional<Persona> findByDni(String dni);

}
