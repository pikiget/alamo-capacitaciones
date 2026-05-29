package com.cona.capacitacion.controller.dash;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import com.cona.capacitacion.dto.CampaniaDTO;
import com.cona.capacitacion.dto.CantidadFaltasPorMesDTO;
import com.cona.capacitacion.dto.CondicionLlamadaSesionDTO;
import com.cona.capacitacion.dto.CursoDTO;
import com.cona.capacitacion.dto.DatosSesionDTO;
import com.cona.capacitacion.dto.EstatusAcademicoDetalladoDTO;
import com.cona.capacitacion.dto.EstatusAcademicoPorCursoDTO;
import com.cona.capacitacion.dto.EvolucionDpiPorMesDTO;
import com.cona.capacitacion.dto.KpisGeneralesDTO;
import com.cona.capacitacion.dto.KpisRendimientoDTO;
import com.cona.capacitacion.dto.LlamadasPorMesDTO;
import com.cona.capacitacion.dto.MatriculadosPorCampaniaDTO;
import com.cona.capacitacion.dto.MatriculadosPorMesDTO;
import com.cona.capacitacion.dto.NotasExamenFinalDTO;
import com.cona.capacitacion.dto.ObservacionesSesionDTO;
import com.cona.capacitacion.dto.ResumenDpiDTO;
import com.cona.capacitacion.dto.TendenciaCursosDTO;
import com.cona.capacitacion.service.DashboardGeneralService;
import com.cona.capacitacion.service.DashboardRendimientoService;
import com.cona.capacitacion.service.DashboardExcelExportService;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import java.util.List;

@Controller
@RequestMapping("/dashboard")
public class DashboardGeneralController {

    @Autowired
    private DashboardGeneralService service;

    @Autowired
    private DashboardRendimientoService rendimientoService;

    @Autowired
    private DashboardExcelExportService excelExportService;

    // Renderizar la vista principal
    @GetMapping("/general")
    public String dashboardGeneral(Model model) {
        return "dashboard-general";
    }

    // ==================== ENDPOINTS REST ====================

    @GetMapping("/api/kpis-generales")
    @ResponseBody
    public ResponseEntity<KpisGeneralesDTO> getKpisGenerales(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer anio,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) Integer idCurso) {
        try {
            KpisGeneralesDTO kpis = service.getKpisGenerales(idCampania, anio, mes, idCurso);
            return ResponseEntity.ok(kpis);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/tendencia-cursos")
    @ResponseBody
    public ResponseEntity<List<TendenciaCursosDTO>> getTendenciaCursos(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer anio,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) Integer idCurso) {
        try {
            List<TendenciaCursosDTO> data = service.getTendenciaCursos(idCampania, anio, mes, idCurso);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/matriculados-por-mes")
    @ResponseBody
    public ResponseEntity<List<MatriculadosPorMesDTO>> getMatriculadosPorMes(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer anio,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) Integer idCurso) {
        try {
            List<MatriculadosPorMesDTO> data = service.getMatriculadosPorMes(idCampania, anio, mes, idCurso);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/matriculados-por-campania")
    @ResponseBody
    public ResponseEntity<List<MatriculadosPorCampaniaDTO>> getMatriculadosPorCampania(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer anio,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) Integer idCurso) {
        try {
            List<MatriculadosPorCampaniaDTO> data = service.getMatriculadosPorCampania(idCampania, anio, mes, idCurso);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/estatus-academico-por-curso")
    @ResponseBody
    public ResponseEntity<List<EstatusAcademicoPorCursoDTO>> getEstatusAcademicoPorCurso(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer anio,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) Integer idCurso) {
        try {
            List<EstatusAcademicoPorCursoDTO> data = service.getEstatusAcademicoPorCurso(idCampania, anio, mes, idCurso);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    // ==================== ENDPOINTS AUXILIARES ====================

    @GetMapping("/api/campanias")
    @ResponseBody
    public ResponseEntity<List<CampaniaDTO>> getCampanias() {
        try {
            List<CampaniaDTO> campanias = service.getCampanias();
            return ResponseEntity.ok(campanias);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/anios")
    @ResponseBody
    public ResponseEntity<List<Integer>> getAnios() {
        try {
            List<Integer> anios = service.getAnios();
            return ResponseEntity.ok(anios);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/cursos")
    @ResponseBody
    public ResponseEntity<List<CursoDTO>> getCursos() {
        try {
            List<CursoDTO> cursos = service.getCursos();
            return ResponseEntity.ok(cursos);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    //DPI CONTROLLER
    
    @GetMapping("/api/kpis-rendimiento")
    @ResponseBody
    public ResponseEntity<KpisRendimientoDTO> getKpisRendimiento(
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) String dpi) {
        try {
            KpisRendimientoDTO kpis = rendimientoService.getKpisRendimiento(idCurso, idCampania, mes, dpi);
            return ResponseEntity.ok(kpis);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/estatus-academico-detallado")
    @ResponseBody
    public ResponseEntity<EstatusAcademicoDetalladoDTO> getEstatusAcademicoDetallado(
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) String dpi) {
        try {
            EstatusAcademicoDetalladoDTO data = rendimientoService.getEstatusAcademicoDetallado(idCurso, idCampania, mes, dpi);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/evolucion-dpi-por-mes")
    @ResponseBody
    public ResponseEntity<List<EvolucionDpiPorMesDTO>> getEvolucionDpiPorMes(
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) String dpi) {
        try {
            List<EvolucionDpiPorMesDTO> data = rendimientoService.getEvolucionDpiPorMes(idCurso, idCampania, mes, dpi);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/cantidad-faltas-por-mes")
    @ResponseBody
    public ResponseEntity<List<CantidadFaltasPorMesDTO>> getCantidadFaltasPorMes(
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) String dpi) {
        try {
            List<CantidadFaltasPorMesDTO> data = rendimientoService.getCantidadFaltasPorMes(idCurso, idCampania, mes, dpi);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/resumen-dpi")
    @ResponseBody
    public ResponseEntity<List<ResumenDpiDTO>> getResumenDpi(
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) String dpi) {
        try {
            List<ResumenDpiDTO> data = rendimientoService.getResumenDpi(idCurso, idCampania, mes, dpi);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/notas-examen-final")
    @ResponseBody
    public ResponseEntity<List<NotasExamenFinalDTO>> getNotasExamenFinal(
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) String dpi) {
        try {
            List<NotasExamenFinalDTO> data = rendimientoService.getNotasExamenFinal(idCurso, idCampania, mes, dpi);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/llamadas-por-mes")
    @ResponseBody
    public ResponseEntity<List<LlamadasPorMesDTO>> getLlamadasPorMes(
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) String dpi) {
        try {
            List<LlamadasPorMesDTO> data = rendimientoService.getLlamadasPorMes(idCurso, idCampania, mes, dpi);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/datos-sesion")
    @ResponseBody
    public ResponseEntity<List<DatosSesionDTO>> getDatosSesion(
            @RequestParam Integer nroSesion,
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) String dpi) {
        try {
            List<DatosSesionDTO> data = rendimientoService.getDatosSesion(nroSesion, idCurso, idCampania, mes, dpi);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/condicion-llamada-sesion")
    @ResponseBody
    public ResponseEntity<List<CondicionLlamadaSesionDTO>> getCondicionLlamadaSesion(
            @RequestParam Integer nroSesion,
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) String dpi) {
        try {
            List<CondicionLlamadaSesionDTO> data = rendimientoService.getCondicionLlamadaSesion(nroSesion, idCurso, idCampania, mes, dpi);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/api/observaciones-sesion")
    @ResponseBody
    public ResponseEntity<List<ObservacionesSesionDTO>> getObservacionesSesion(
            @RequestParam Integer nroSesion,
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) String dpi) {
        try {
            List<ObservacionesSesionDTO> data = rendimientoService.getObservacionesSesion(nroSesion, idCurso, idCampania, mes, dpi);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    
 // ==================== EXPORTAR DASHBOARD GENERAL A EXCEL ====================
    @GetMapping("/exportar/general")
    public ResponseEntity<Resource> exportarDashboardGeneral(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer anio,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) Integer idCurso) {
        try {
            byte[] excelBytes = excelExportService.exportDashboardGeneral(idCampania, anio, mes, idCurso);
            
            ByteArrayResource resource = new ByteArrayResource(excelBytes);
            
            String filename = String.format("Dashboard_General_%s.xlsx", 
                java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")));
            
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                    .body(resource);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    // ==================== EXPORTAR DASHBOARD RENDIMIENTO A EXCEL ====================
    @GetMapping("/exportar/rendimiento")
    public ResponseEntity<Resource> exportarDashboardRendimiento(
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) String dpi) {
        try {
            byte[] excelBytes = excelExportService.exportDashboardRendimiento(idCurso, idCampania, mes, dpi);
            
            ByteArrayResource resource = new ByteArrayResource(excelBytes);
            
            String filename = String.format("Dashboard_Rendimiento_%s.xlsx", 
                java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")));
            
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                    .body(resource);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
}