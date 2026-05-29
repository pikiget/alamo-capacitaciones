package com.cona.capacitacion.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.cona.capacitacion.model.EventoSeguimiento;

@Repository

public interface IEventoSeguimientoRepository extends JpaRepository<EventoSeguimiento, Long> {

    List<EventoSeguimiento> findByRegistro_IdRegistroOrderByFechaEventoDesc(Integer idRegistro);

    Page<EventoSeguimiento> findByRegistro_IdRegistro(Integer idRegistro, Pageable pageable);
    
    @Modifying
    @Query("DELETE FROM EventoSeguimiento e WHERE e.registro.idRegistro = :idRegistro")
    void deleteByRegistroId(@Param("idRegistro") Integer idRegistro);
}
