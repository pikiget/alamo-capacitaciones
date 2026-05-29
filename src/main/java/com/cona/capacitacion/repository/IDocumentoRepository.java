package com.cona.capacitacion.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import com.cona.capacitacion.model.Documento;

@Repository
public interface IDocumentoRepository extends JpaRepository<Documento, Integer> {

    // Todos los documentos de un cliente
    List<Documento> findByPersona_IdPersona(Integer idPersona);

    // Último documento de un tipo específico para el cliente (por fecha)
    Optional<Documento> findTopByPersona_IdPersonaAndTipoDocumento_IdTipoDocumentoOrderByDateCreateDesc(Integer idPersona, Integer idTipoDocumento);

    // Último documento de un tipo específico que NO esté en el estado indicado (ej. excluir ELIMINADO)
    Optional<Documento> findTopByPersona_IdPersonaAndTipoDocumento_IdTipoDocumentoAndEstadoRevisionNotOrderByDateCreateDesc(Integer idPersona, Integer idTipoDocumento, String estadoRevision);

    @Query("""
                select count(d) from Documento d
                where d.persona.idPersona = :idPersona
                  and d.tipoDocumento.idTipoDocumento = 1
                  and upper(d.estadoRevision) = 'APROBADO'
                  and d.fechaVencimiento is not null
                  and d.fechaVencimiento >= CURRENT_TIMESTAMP
            """)
    long countBoletasValidas(@Param("idPersona") Integer idPersona);

    @Query("SELECT d FROM Documento d WHERE d.persona.idPersona = :idPersona AND UPPER(d.estadoRevision) = 'APROBADO' AND d.tipoDocumento IS NOT NULL")
    List<Documento> findApprovedByPersonaId(@Param("idPersona") Integer idPersona);
}
