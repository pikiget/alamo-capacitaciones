package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.TbCargaCertificacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ICargaCertificacionRepository extends JpaRepository<TbCargaCertificacion, Integer> {

    List<TbCargaCertificacion> findByIdLoteOrderByBloqueAscDniAsc(String idLote);

    @Query("SELECT c FROM TbCargaCertificacion c WHERE c.idLote = :lote AND c.estado <> 'OK'")
    List<TbCargaCertificacion> findErroresByLote(@Param("lote") String idLote);

    @Query("SELECT COUNT(c) FROM TbCargaCertificacion c WHERE c.idLote = :lote AND c.estado = 'OK'")
    long countOkByLote(@Param("lote") String idLote);

    @Query("SELECT COUNT(c) FROM TbCargaCertificacion c WHERE c.idLote = :lote AND c.estado <> 'OK'")
    long countErroresByLote(@Param("lote") String idLote);

    // Panel usuario: certificados por DNI
    List<TbCargaCertificacion> findByDniAndEstadoOrderByFechaCargaDesc(String dni, TbCargaCertificacion.EstadoCarga estado);
    
}