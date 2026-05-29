package com.cona.capacitacion.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.ParameterMode;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.StoredProcedureQuery;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.dto.CantidadFaltasPorMesDTO;
import com.cona.capacitacion.dto.CondicionLlamadaSesionDTO;
import com.cona.capacitacion.dto.DatosSesionDTO;
import com.cona.capacitacion.dto.EstatusAcademicoDetalladoDTO;
import com.cona.capacitacion.dto.EvolucionDpiPorMesDTO;
import com.cona.capacitacion.dto.KpisRendimientoDTO;
import com.cona.capacitacion.dto.LlamadasPorMesDTO;
import com.cona.capacitacion.dto.NotasExamenFinalDTO;
import com.cona.capacitacion.dto.ObservacionesSesionDTO;
import com.cona.capacitacion.dto.ResumenDpiDTO;

import java.util.ArrayList;
import java.util.List;

@Repository
public class DashboardRendimientoRepositoryImpl {

    @PersistenceContext
    private EntityManager entityManager;

    public KpisRendimientoDTO getKpisRendimiento(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_get_kpis_rendimiento");
        
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_dpi", String.class, ParameterMode.IN);
        
        query.setParameter("p_id_curso", idCurso);
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_mes", mes);
        query.setParameter("p_dpi", dpi);
        
        query.execute();
        
        Object[] result = (Object[]) query.getSingleResult();
        return new KpisRendimientoDTO(
            ((Number) result[0]).longValue(),
            ((Number) result[1]).longValue(),
            ((Number) result[2]).longValue(),
            ((Number) result[3]).longValue()
        );
    }

    public EstatusAcademicoDetalladoDTO getEstatusAcademicoDetallado(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_estatus_academico_detallado");
        
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_dpi", String.class, ParameterMode.IN);
        
        query.setParameter("p_id_curso", idCurso);
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_mes", mes);
        query.setParameter("p_dpi", dpi);
        
        query.execute();
        
        Object[] result = (Object[]) query.getSingleResult();
        return new EstatusAcademicoDetalladoDTO(
            ((Number) result[0]).longValue(),
            ((Number) result[1]).longValue(),
            ((Number) result[2]).longValue(),
            result[3] != null ? ((Number) result[3]).doubleValue() : 0.0,
            result[4] != null ? ((Number) result[4]).doubleValue() : 0.0
        );
    }

    public List<EvolucionDpiPorMesDTO> getEvolucionDpiPorMes(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_evolucion_dpi_por_mes");
        
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_dpi", String.class, ParameterMode.IN);
        
        query.setParameter("p_id_curso", idCurso);
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_mes", mes);
        query.setParameter("p_dpi", dpi);
        
        query.execute();
        
        List<EvolucionDpiPorMesDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new EvolucionDpiPorMesDTO(
                ((Number) row[0]).intValue(),
                ((Number) row[1]).intValue(),
                (String) row[2],
                ((Number) row[3]).longValue(),
                ((Number) row[4]).longValue(),
                ((Number) row[5]).longValue(),
                ((Number) row[6]).longValue()
            ));
        }
        
        return resultList;
    }

    public List<CantidadFaltasPorMesDTO> getCantidadFaltasPorMes(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_cantidad_faltas_por_mes");
        
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_dpi", String.class, ParameterMode.IN);
        
        query.setParameter("p_id_curso", idCurso);
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_mes", mes);
        query.setParameter("p_dpi", dpi);
        
        query.execute();
        
        List<CantidadFaltasPorMesDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new CantidadFaltasPorMesDTO(
                ((Number) row[0]).intValue(),
                ((Number) row[1]).intValue(),
                (String) row[2],
                ((Number) row[3]).longValue(),
                ((Number) row[4]).longValue(),
                row[5] != null ? ((Number) row[5]).doubleValue() : 0.0
            ));
        }
        
        return resultList;
    }

    public List<ResumenDpiDTO> getResumenDpi(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_resumen_dpi");
        
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_dpi", String.class, ParameterMode.IN);
        
        query.setParameter("p_id_curso", idCurso);
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_mes", mes);
        query.setParameter("p_dpi", dpi);
        
        query.execute();
        
        List<ResumenDpiDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new ResumenDpiDTO(
                (String) row[0],
                ((Number) row[1]).longValue(),
                row[2] != null ? ((Number) row[2]).doubleValue() : 0.0
            ));
        }
        
        return resultList;
    }

    public List<NotasExamenFinalDTO> getNotasExamenFinal(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_notas_examen_final");
        
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_dpi", String.class, ParameterMode.IN);
        
        query.setParameter("p_id_curso", idCurso);
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_mes", mes);
        query.setParameter("p_dpi", dpi);
        
        query.execute();
        
        List<NotasExamenFinalDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new NotasExamenFinalDTO(
                (String) row[0],
                ((Number) row[1]).longValue(),
                row[2] != null ? ((Number) row[2]).doubleValue() : 0.0,
                row[3] != null ? ((Number) row[3]).doubleValue() : 0.0
            ));
        }
        
        return resultList;
    }

    public List<LlamadasPorMesDTO> getLlamadasPorMes(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_llamadas_por_mes");
        
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_dpi", String.class, ParameterMode.IN);
        
        query.setParameter("p_id_curso", idCurso);
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_mes", mes);
        query.setParameter("p_dpi", dpi);
        
        query.execute();
        
        List<LlamadasPorMesDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new LlamadasPorMesDTO(
                ((Number) row[0]).intValue(),
                ((Number) row[1]).intValue(),
                (String) row[2],
                ((Number) row[3]).longValue(),
                ((Number) row[4]).longValue(),
                ((Number) row[5]).longValue()
            ));
        }
        
        return resultList;
    }

    public List<DatosSesionDTO> getDatosSesion(Integer nroSesion, Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_datos_sesion");
        
        query.registerStoredProcedureParameter("p_nro_sesion", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_dpi", String.class, ParameterMode.IN);
        
        query.setParameter("p_nro_sesion", nroSesion);
        query.setParameter("p_id_curso", idCurso);
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_mes", mes);
        query.setParameter("p_dpi", dpi);
        
        query.execute();
        
        List<DatosSesionDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new DatosSesionDTO(
                ((Number) row[0]).intValue(),
                ((Number) row[1]).longValue(),
                ((Number) row[2]).longValue(),
                ((Number) row[3]).longValue(),
                ((Number) row[4]).longValue()
            ));
        }
        
        return resultList;
    }

    public List<CondicionLlamadaSesionDTO> getCondicionLlamadaSesion(Integer nroSesion, Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_condicion_llamada_sesion");
        
        query.registerStoredProcedureParameter("p_nro_sesion", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_dpi", String.class, ParameterMode.IN);
        
        query.setParameter("p_nro_sesion", nroSesion);
        query.setParameter("p_id_curso", idCurso);
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_mes", mes);
        query.setParameter("p_dpi", dpi);
        
        query.execute();
        
        List<CondicionLlamadaSesionDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new CondicionLlamadaSesionDTO(
                ((Number) row[0]).intValue(),
                (String) row[1],
                ((Number) row[2]).longValue(),
                row[3] != null ? ((Number) row[3]).doubleValue() : 0.0
            ));
        }
        
        return resultList;
    }

    public List<ObservacionesSesionDTO> getObservacionesSesion(Integer nroSesion, Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_observaciones_sesion");
        
        query.registerStoredProcedureParameter("p_nro_sesion", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_dpi", String.class, ParameterMode.IN);
        
        query.setParameter("p_nro_sesion", nroSesion);
        query.setParameter("p_id_curso", idCurso);
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_mes", mes);
        query.setParameter("p_dpi", dpi);
        
        query.execute();
        
        List<ObservacionesSesionDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new ObservacionesSesionDTO(
                ((Number) row[0]).intValue(),
                (String) row[1],
                ((Number) row[2]).longValue()
            ));
        }
        
        return resultList;
    }
}