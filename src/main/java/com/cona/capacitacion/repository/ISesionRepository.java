package com.cona.capacitacion.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.cona.capacitacion.model.Sesion;

@Repository
public interface ISesionRepository extends JpaRepository<Sesion, Integer> {

    // Total de sesiones de un curso-campaña
    long countByCursoCampania_IdCursoCampania(Integer idCursoCampania);

    // Próximas 5 sesiones programadas después de 'now'
    List<Sesion> findTop5ByCursoCampania_IdCursoCampaniaAndFechaProgramadaAfterOrderByFechaProgramadaAsc(Integer idCursoCampania, LocalDateTime now);
}
