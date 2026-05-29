package com.cona.capacitacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.CertificadoScorm;

@Repository
public interface ICertificadoScormRepository extends JpaRepository<CertificadoScorm, Integer> {

    Optional<CertificadoScorm> findByIdInscripcionScormAndEstado(
            Integer idInscripcionScorm,
            CertificadoScorm.Estado estado
    );

    boolean existsByIdInscripcionScormAndEstado(
            Integer idInscripcionScorm,
            CertificadoScorm.Estado estado
    );
    
    List<CertificadoScorm> findByIdUsuarioAndEstadoOrderByFechaEmisionDesc(
            Integer idUsuario,
            CertificadoScorm.Estado estado
    );
}