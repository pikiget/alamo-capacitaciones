package com.cona.capacitacion.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.Curso;

@Repository

public interface ICursoRepository extends JpaRepository<Curso, Integer> {
	
    @Query(value = "CALL sp_listar_cursos(:idCampania)", nativeQuery = true)
    List<Curso> listarCursos(@Param("idCampania") Integer idCampania);
}
