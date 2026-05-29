package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.Empresa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface IEmpresaRepository extends JpaRepository<Empresa, Integer> {

    Optional<Empresa> findByRuc(String ruc);

}
