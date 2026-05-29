package com.cona.capacitacion.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.Departamento;

@Repository

public interface IDepartamentoRepository extends JpaRepository<Departamento, Integer> {

    @Query(value = "CALL sp_listar_departamentos()", nativeQuery = true)
    List<Departamento> listarDepartamentos();
}
