package com.cona.capacitacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import com.cona.capacitacion.model.Usuario;

@Repository
public interface IUsuarioRepository extends JpaRepository<Usuario, Integer> {
	Optional<Usuario> findByUsername(String username);

	@Query("""
			    SELECT u
			    FROM Usuario u
			    JOIN FETCH u.persona p
			    WHERE u.username = :dni
			""")
	Optional<Usuario> findByUsernameWithPersona(@Param("dni") String dni);

	Optional<Usuario> findById(Integer id);

	Optional<Usuario> findByPersona_IdPersona(Integer idPersona);

	Optional<Usuario> findByCorreo(String correo); // ← AGREGAR

	@Query(value = "CALL sp_validar_login(:correo, :contra)", nativeQuery = true)
	List<Object[]> loginValidar(@Param("correo") String correo, @Param("contra") String contra);

	boolean existsByCorreo(String correo);
}