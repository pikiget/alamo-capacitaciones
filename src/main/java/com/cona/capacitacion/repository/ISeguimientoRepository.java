package com.cona.capacitacion.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import com.cona.capacitacion.model.Seguimiento;

@Repository
public interface ISeguimientoRepository extends JpaRepository<Seguimiento, Integer> {
	
    // Buscar seguimiento por el id del registro
    Optional<Seguimiento> findByRegistro_IdRegistro(Integer idRegistro);
    
    boolean existsByRegistro_IdRegistro(Integer idRegistro);

    @Modifying
    @Query("DELETE FROM Seguimiento s WHERE s.registro.idRegistro = :idRegistro")
    void deleteByRegistroId(@Param("idRegistro") Integer idRegistro);

}