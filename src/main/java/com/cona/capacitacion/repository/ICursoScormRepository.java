package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.CursoScorm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ICursoScormRepository extends JpaRepository<CursoScorm, Integer> {

	List<CursoScorm> findByActivoTrueOrderByIdCursoScorm();
}
