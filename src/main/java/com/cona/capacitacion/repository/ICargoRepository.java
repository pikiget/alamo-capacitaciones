package com.cona.capacitacion.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.Cargo;

@Repository

public interface ICargoRepository extends JpaRepository<Cargo, Integer> {

    @Query(value = "CALL sp_listar_cargos()", nativeQuery = true)
    List<Cargo> listarCargos();
}
