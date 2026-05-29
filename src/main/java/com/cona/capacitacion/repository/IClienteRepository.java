package com.cona.capacitacion.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.cona.capacitacion.model.Cliente;

@Repository

public interface IClienteRepository extends JpaRepository<Cliente, Integer> {
	
    boolean existsByDni(String dni);
    
    Optional<Cliente> findByUsuarioIdUsuario(Integer idUsuario);

    Optional<Cliente> findFirstByUsuarioIdUsuario(Integer idUsuario);

}