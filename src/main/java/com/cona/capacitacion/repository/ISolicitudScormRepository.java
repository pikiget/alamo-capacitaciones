package com.cona.capacitacion.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.SolicitudScorm;

@Repository
public interface ISolicitudScormRepository extends JpaRepository<SolicitudScorm, Integer> {

    List<SolicitudScorm> findByIdUsuarioOrderByFechaSolicitudDesc(Integer idUsuario);

    Optional<SolicitudScorm> findTopByIdUsuarioAndIdCursoScormOrderByFechaSolicitudDesc(
            Integer idUsuario, Integer idCursoScorm);

    boolean existsByIdUsuarioAndIdCursoScormAndEstadoIn(
            Integer idUsuario,
            Integer idCursoScorm,
            Collection<SolicitudScorm.Estado> estados
    );

    List<SolicitudScorm> findByEstadoOrderByFechaSolicitudAsc(SolicitudScorm.Estado estado);

    List<SolicitudScorm> findAllByOrderByFechaSolicitudDesc();
    
    
    boolean existsByIdUsuarioAndIdCursoScormAndEstadoIn(
            Integer idUsuario,
            Integer idCursoScorm,
            List<SolicitudScorm.Estado> estados
    );

    // NUEVO: valida si el usuario tiene cualquier solicitud activa en cualquier curso
    boolean existsByIdUsuarioAndEstadoIn(
            Integer idUsuario,
            List<SolicitudScorm.Estado> estados
    );

    // NUEVO: trae la solicitud activa global más reciente del usuario
    Optional<SolicitudScorm> findTopByIdUsuarioAndEstadoInOrderByFechaSolicitudDesc(
            Integer idUsuario,
            List<SolicitudScorm.Estado> estados
    );
}
