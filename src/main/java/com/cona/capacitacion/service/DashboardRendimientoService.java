package com.cona.capacitacion.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
import com.cona.capacitacion.repository.DashboardRendimientoRepositoryImpl;

import java.util.List;

@Service
@Transactional
public class DashboardRendimientoService {

    @Autowired
    private DashboardRendimientoRepositoryImpl repository;

    public KpisRendimientoDTO getKpisRendimiento(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        return repository.getKpisRendimiento(idCurso, idCampania, mes, dpi);
    }

    public EstatusAcademicoDetalladoDTO getEstatusAcademicoDetallado(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        return repository.getEstatusAcademicoDetallado(idCurso, idCampania, mes, dpi);
    }

    public List<EvolucionDpiPorMesDTO> getEvolucionDpiPorMes(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        return repository.getEvolucionDpiPorMes(idCurso, idCampania, mes, dpi);
    }

    public List<CantidadFaltasPorMesDTO> getCantidadFaltasPorMes(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        return repository.getCantidadFaltasPorMes(idCurso, idCampania, mes, dpi);
    }

    public List<ResumenDpiDTO> getResumenDpi(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        return repository.getResumenDpi(idCurso, idCampania, mes, dpi);
    }

    public List<NotasExamenFinalDTO> getNotasExamenFinal(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        return repository.getNotasExamenFinal(idCurso, idCampania, mes, dpi);
    }

    public List<LlamadasPorMesDTO> getLlamadasPorMes(Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        return repository.getLlamadasPorMes(idCurso, idCampania, mes, dpi);
    }

    public List<DatosSesionDTO> getDatosSesion(Integer nroSesion, Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        return repository.getDatosSesion(nroSesion, idCurso, idCampania, mes, dpi);
    }

    public List<CondicionLlamadaSesionDTO> getCondicionLlamadaSesion(Integer nroSesion, Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        return repository.getCondicionLlamadaSesion(nroSesion, idCurso, idCampania, mes, dpi);
    }

    public List<ObservacionesSesionDTO> getObservacionesSesion(Integer nroSesion, Integer idCurso, Integer idCampania, Integer mes, String dpi) {
        return repository.getObservacionesSesion(nroSesion, idCurso, idCampania, mes, dpi);
    }
}
