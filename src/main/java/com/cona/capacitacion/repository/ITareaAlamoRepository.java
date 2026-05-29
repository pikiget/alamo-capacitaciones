package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.TareaAlamo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ITareaAlamoRepository extends JpaRepository<TareaAlamo, Integer> {
    Optional<TareaAlamo> findByIdTareaOrigen(Integer idTareaOrigen);
    List<TareaAlamo> findByDniResponsableOrderByRecibidaEnDesc(String dni);
    List<TareaAlamo> findByEstadoOrderByRecibidaEnDesc(String estado);
}
