package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.MensajeEnvio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Repository
public interface IMensajeEnvioRepository extends JpaRepository<MensajeEnvio, Long> {

    // Últimos mensajes por usuario
    List<MensajeEnvio> findTop50ByUsuario_IdUsuarioOrderByIdMensajeDesc(Integer idUsuario);

    // Por estado (PENDIENTE / ENVIADO / ERROR)
    List<MensajeEnvio> findTop200ByEstadoOrderByIdMensajeDesc(String estado);

    // Por correo
    List<MensajeEnvio> findTop200ByCorreoOrderByIdMensajeDesc(String correo);

    
    // último mensaje por usuario
    Optional<MensajeEnvio> findTopByUsuario_IdUsuarioOrderByDateCreateDesc(Integer idUsuario);

    // bandeja (si luego quieres JPA paginado)
    Page<MensajeEnvio> findByEstadoOrderByDateCreateDesc(String estado, Pageable pageable);

    @Query("""
      SELECT m FROM MensajeEnvio m
      WHERE (:estado IS NULL OR m.estado = :estado)
        AND (
          :q IS NULL OR :q = '' OR
          LOWER(m.correo) LIKE LOWER(CONCAT('%', :q, '%')) OR
          LOWER(COALESCE(m.asunto,'')) LIKE LOWER(CONCAT('%', :q, '%'))
        )
    """)
    Page<MensajeEnvio> buscarBandeja(
        @Param("estado") String estado,
        @Param("q") String q,
        Pageable pageable
    );
}