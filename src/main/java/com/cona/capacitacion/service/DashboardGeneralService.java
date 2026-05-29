package com.cona.capacitacion.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cona.capacitacion.dto.CampaniaDTO;
import com.cona.capacitacion.dto.CursoDTO;
import com.cona.capacitacion.dto.EstatusAcademicoPorCursoDTO;
import com.cona.capacitacion.dto.KpisGeneralesDTO;
import com.cona.capacitacion.dto.MatriculadosPorCampaniaDTO;
import com.cona.capacitacion.dto.MatriculadosPorMesDTO;
import com.cona.capacitacion.dto.TendenciaCursosDTO;
import com.cona.capacitacion.repository.DashboardGeneralRepositoryImpl;

import java.util.List;

@Service
@Transactional
public class DashboardGeneralService {

    @Autowired
    private DashboardGeneralRepositoryImpl repository;

    public KpisGeneralesDTO getKpisGenerales(Integer idCampania, Integer anio, Integer mes, Integer idCurso) {
        return repository.getKpisGenerales(idCampania, anio, mes, idCurso);
    }

    public List<TendenciaCursosDTO> getTendenciaCursos(Integer idCampania, Integer anio, Integer mes, Integer idCurso) {
        return repository.getTendenciaCursos(idCampania, anio, mes, idCurso);
    }

    public List<MatriculadosPorMesDTO> getMatriculadosPorMes(Integer idCampania, Integer anio, Integer mes, Integer idCurso) {
        return repository.getMatriculadosPorMes(idCampania, anio, mes, idCurso);
    }

    public List<MatriculadosPorCampaniaDTO> getMatriculadosPorCampania(Integer idCampania, Integer anio, Integer mes, Integer idCurso) {
        return repository.getMatriculadosPorCampania(idCampania, anio, mes, idCurso);
    }

    public List<EstatusAcademicoPorCursoDTO> getEstatusAcademicoPorCurso(Integer idCampania, Integer anio, Integer mes, Integer idCurso) {
        return repository.getEstatusAcademicoPorCurso(idCampania, anio, mes, idCurso);
    }

    public List<CampaniaDTO> getCampanias() {
        return repository.getCampanias();
    }

    public List<Integer> getAnios() {
        return repository.getAnios();
    }

    public List<CursoDTO> getCursos() {
        return repository.getCursos();
    }
}
