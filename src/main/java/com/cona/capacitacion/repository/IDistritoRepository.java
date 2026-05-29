package com.cona.capacitacion.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.Distrito;

@Repository

public interface IDistritoRepository extends JpaRepository<Distrito, Integer>{

	  @Query(value = "CALL sp_listar_distritos_por_provincia(?1)", nativeQuery = true)
	  List<Distrito> listarPorProvincia(Integer idProvincia);

	  @Query(value = "CALL sp_listar_distritos_por_provincia(?1)", nativeQuery = true)
	  List<Object[]> listarPorProvinciaRaw(Integer idProvincia);
}
