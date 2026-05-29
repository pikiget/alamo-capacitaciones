package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.InscripcionScorm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface IInscripcionScormRepository extends JpaRepository<InscripcionScorm, Integer> {

    List<InscripcionScorm> findByIdUsuarioOrderByDateCreateDesc(Integer idUsuario);

    Optional<InscripcionScorm> findByIdUsuarioAndIdCursoScorm(Integer idUsuario, Integer idCursoScorm);

    boolean existsByIdUsuarioAndIdCursoScorm(Integer idUsuario, Integer idCursoScorm);

    List<InscripcionScorm> findByEstadoOrderByDateCreateDesc(InscripcionScorm.Estado estado);

    List<InscripcionScorm> findByIdUsuario(Integer idUsuario);

    List<InscripcionScorm> findAllByOrderByDateCreateDesc();
    
    


    // NUEVO: valida si el usuario tiene cualquier inscripción activa en cualquier curso
    boolean existsByIdUsuarioAndEstadoIn(
            Integer idUsuario,
            List<InscripcionScorm.Estado> estados
    );

    // NUEVO: trae la inscripción activa global más reciente del usuario
    Optional<InscripcionScorm> findTopByIdUsuarioAndEstadoInOrderByDateCreateDesc(
            Integer idUsuario,
            List<InscripcionScorm.Estado> estados
    );
}
