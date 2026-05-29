package com.cona.capacitacion.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.Provincia;

@Repository

public interface IProvinciaRepository extends JpaRepository<Provincia, Integer> {

	@Query(value = "CALL sp_listar_provincias()", nativeQuery = true)
	List<Object[]> listarProvinciasConDepartamento(); // porque trae nombre_departamento

	@Query(value = "CALL sp_listar_provincias_por_departamento(?1)", nativeQuery = true)
	List<Provincia> listarPorDepartamento(Integer idDepartamento);

	@Query(value = "CALL sp_listar_provincias_por_departamento(?1)", nativeQuery = true)
	List<Object[]> listarPorDepartamentoRaw(Integer idDepartamento);
}
