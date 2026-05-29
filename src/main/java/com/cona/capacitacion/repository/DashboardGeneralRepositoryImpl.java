package com.cona.capacitacion.repository;


import jakarta.persistence.EntityManager;
import jakarta.persistence.ParameterMode;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.StoredProcedureQuery;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.stereotype.Repository;

import com.cona.capacitacion.dto.CampaniaDTO;
import com.cona.capacitacion.dto.CursoDTO;
import com.cona.capacitacion.dto.EstatusAcademicoPorCursoDTO;
import com.cona.capacitacion.dto.KpisGeneralesDTO;
import com.cona.capacitacion.dto.MatriculadosPorCampaniaDTO;
import com.cona.capacitacion.dto.MatriculadosPorMesDTO;
import com.cona.capacitacion.dto.TendenciaCursosDTO;

import java.util.ArrayList;
import java.util.List;

@Repository
public class DashboardGeneralRepositoryImpl {

    @PersistenceContext
    private EntityManager entityManager;

    public KpisGeneralesDTO getKpisGenerales(Integer idCampania, Integer anio, Integer mes, Integer idCurso) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_get_kpis_generales");
        
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_anio", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_anio", anio);
        query.setParameter("p_mes", mes);
        query.setParameter("p_id_curso", idCurso);
        
        query.execute();
        
        Object[] result = (Object[]) query.getSingleResult();
        return new KpisGeneralesDTO(
            ((Number) result[0]).longValue(),
            ((Number) result[1]).longValue(),
            ((Number) result[2]).longValue(),
            ((Number) result[3]).longValue()
        );
    }

    public List<TendenciaCursosDTO> getTendenciaCursos(Integer idCampania, Integer anio, Integer mes, Integer idCurso) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_tendencia_cursos");
        
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_anio", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_anio", anio);
        query.setParameter("p_mes", mes);
        query.setParameter("p_id_curso", idCurso);
        
        query.execute();
        
        List<TendenciaCursosDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new TendenciaCursosDTO(
                (String) row[0],
                ((Number) row[1]).longValue(),
                ((Number) row[2]).intValue(),
                ((Number) row[3]).intValue()
            ));
        }
        
        return resultList;
    }

    public List<MatriculadosPorMesDTO> getMatriculadosPorMes(Integer idCampania, Integer anio, Integer mes, Integer idCurso) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_matriculados_por_mes");
        
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_anio", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_anio", anio);
        query.setParameter("p_mes", mes);
        query.setParameter("p_id_curso", idCurso);
        
        query.execute();
        
        List<MatriculadosPorMesDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new MatriculadosPorMesDTO(
                ((Number) row[0]).intValue(),
                ((Number) row[1]).intValue(),
                (String) row[2],
                ((Number) row[3]).longValue()
            ));
        }
        
        return resultList;
    }

    public List<MatriculadosPorCampaniaDTO> getMatriculadosPorCampania(Integer idCampania, Integer anio, Integer mes, Integer idCurso) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_matriculados_por_campania");
        
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_anio", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_anio", anio);
        query.setParameter("p_mes", mes);
        query.setParameter("p_id_curso", idCurso);
        
        query.execute();
        
        List<MatriculadosPorCampaniaDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new MatriculadosPorCampaniaDTO(
                ((Number) row[0]).longValue(),
                (String) row[1],
                ((Number) row[2]).intValue(),
                (String) row[3],
                ((Number) row[4]).longValue()
            ));
        }
        
        return resultList;
    }

    public List<EstatusAcademicoPorCursoDTO> getEstatusAcademicoPorCurso(Integer idCampania, Integer anio, Integer mes, Integer idCurso) {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_estatus_academico_por_curso");
        
        query.registerStoredProcedureParameter("p_id_campania", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_anio", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_mes", Integer.class, ParameterMode.IN);
        query.registerStoredProcedureParameter("p_id_curso", Integer.class, ParameterMode.IN);
        
        query.setParameter("p_id_campania", idCampania);
        query.setParameter("p_anio", anio);
        query.setParameter("p_mes", mes);
        query.setParameter("p_id_curso", idCurso);
        
        query.execute();
        
        List<EstatusAcademicoPorCursoDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new EstatusAcademicoPorCursoDTO(
                ((Number) row[0]).longValue(),
                (String) row[1],
                ((Number) row[2]).longValue(),
                ((Number) row[3]).longValue(),
                ((Number) row[4]).longValue(),
                row[5] != null ? ((Number) row[5]).doubleValue() : 0.0,
                row[6] != null ? ((Number) row[6]).doubleValue() : 0.0
            ));
        }
        
        return resultList;
    }

    public List<CampaniaDTO> getCampanias() {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_get_campanias");
        query.execute();
        
        List<CampaniaDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new CampaniaDTO(
                ((Number) row[0]).longValue(),
                (String) row[1],
                ((Number) row[2]).intValue(),
                (String) row[3],
                row[4] != null ? row[4].toString() : null,
                row[5] != null ? row[5].toString() : null
            ));
        }
        
        return resultList;
    }

    public List<Integer> getAnios() {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_get_anios");
        query.execute();
        
        List<Integer> resultList = new ArrayList<>();
        List<Object> results = query.getResultList();
        
        for (Object row : results) {
            resultList.add(((Number) row).intValue());
        }
        
        return resultList;
    }

    public List<CursoDTO> getCursos() {
        StoredProcedureQuery query = entityManager.createStoredProcedureQuery("sp_get_cursos");
        query.execute();
        
        List<CursoDTO> resultList = new ArrayList<>();
        List<Object[]> results = query.getResultList();
        
        for (Object[] row : results) {
            resultList.add(new CursoDTO(
                ((Number) row[0]).longValue(),
                (String) row[1]
            ));
        }
        
        return resultList;
    }
}