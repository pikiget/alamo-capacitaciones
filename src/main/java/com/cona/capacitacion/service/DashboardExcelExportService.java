package com.cona.capacitacion.service;

import com.cona.capacitacion.dto.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class DashboardExcelExportService {

    @Autowired
    private DashboardGeneralService generalService;

    @Autowired
    private DashboardRendimientoService rendimientoService;

    // ==================== BLOQUE 1: EXPORT DASHBOARD GENERAL ====================
    public byte[] exportDashboardGeneral(Integer idCampania, Integer anio, Integer mes, Integer idCurso) throws IOException {
        XSSFWorkbook workbook = new XSSFWorkbook();
        
        // Estilos
        CellStyle headerStyle = createHeaderStyle(workbook);
        CellStyle titleStyle = createTitleStyle(workbook);
        CellStyle dataStyle = createDataStyle(workbook);
        CellStyle numberStyle = createNumberStyle(workbook);
        
        // Hoja 1: KPIs y Resumen
        createKPIsSheet(workbook, idCampania, anio, mes, idCurso, headerStyle, titleStyle, dataStyle, numberStyle);
        
        // Hoja 2: Tendencia de Cursos
        createTendenciaCursosSheet(workbook, idCampania, anio, mes, idCurso, headerStyle, dataStyle, numberStyle);
        
        // Hoja 3: Matriculados por Mes
        createMatriculadosMesSheet(workbook, idCampania, anio, mes, idCurso, headerStyle, dataStyle, numberStyle);
        
        // Hoja 4: Matriculados por Campaña
        createMatriculadosCampaniaSheet(workbook, idCampania, anio, mes, idCurso, headerStyle, dataStyle, numberStyle);
        
        // Hoja 5: Estatus Académico por Curso
        createEstatusAcademicoCursoSheet(workbook, idCampania, anio, mes, idCurso, headerStyle, dataStyle, numberStyle);
        
        // Hoja 6: Detalle de Matriculados (si filtro de campaña aplicado)
        if (idCampania != null) {
            createDetalleMatriculadosSheet(workbook, idCampania, anio, mes, idCurso, headerStyle, dataStyle, numberStyle);
        }
        
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        workbook.write(outputStream);
        workbook.close();
        
        return outputStream.toByteArray();
    }

    // ==================== BLOQUE 2: EXPORT DASHBOARD RENDIMIENTO ====================
    public byte[] exportDashboardRendimiento(Integer idCurso, Integer idCampania, Integer mes, String dpi) throws IOException {
        XSSFWorkbook workbook = new XSSFWorkbook();
        
        CellStyle headerStyle = createHeaderStyle(workbook);
        CellStyle titleStyle = createTitleStyle(workbook);
        CellStyle dataStyle = createDataStyle(workbook);
        CellStyle numberStyle = createNumberStyle(workbook);
        
        // Hoja 1: KPIs Rendimiento
        createKPIsRendimientoSheet(workbook, idCurso, idCampania, mes, dpi, headerStyle, titleStyle, dataStyle, numberStyle);
        
        // Hoja 2: Estatus Académico Detallado
        createEstatusDetalladoSheet(workbook, idCurso, idCampania, mes, dpi, headerStyle, dataStyle, numberStyle);
        
        // Hoja 3: Evolución DPI
        createEvolucionDpiSheet(workbook, idCurso, idCampania, mes, dpi, headerStyle, dataStyle, numberStyle);
        
        // Hoja 4: Faltas por Mes
        createFaltasMesSheet(workbook, idCurso, idCampania, mes, dpi, headerStyle, dataStyle, numberStyle);
        
        // Hoja 5: Resumen DPI
        createResumenDpiSheet(workbook, idCurso, idCampania, mes, dpi, headerStyle, dataStyle, numberStyle);
        
        // Hoja 6: Notas Examen Final
        createNotasExamenSheet(workbook, idCurso, idCampania, mes, dpi, headerStyle, dataStyle, numberStyle);
        
        // Hoja 7: Llamadas por Mes
        createLlamadasMesSheet(workbook, idCurso, idCampania, mes, dpi, headerStyle, dataStyle, numberStyle);
        
        // Hojas 8-15: Datos por Sesión (1-8)
        for (int sesion = 1; sesion <= 8; sesion++) {
            createDatosSesionSheet(workbook, sesion, idCurso, idCampania, mes, dpi, headerStyle, dataStyle, numberStyle);
        }
        
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        workbook.write(outputStream);
        workbook.close();
        
        return outputStream.toByteArray();
    }

    // ==================== MÉTODOS AUXILIARES PARA HOJAS ====================
    
    private void createKPIsSheet(XSSFWorkbook workbook, Integer idCampania, Integer anio, Integer mes, Integer idCurso,
                                  CellStyle headerStyle, CellStyle titleStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("KPIs Generales");
        
        int rowNum = 0;
        
        // Título
        Row titleRow = sheet.createRow(rowNum++);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue("DASHBOARD GENERAL DE MATRICULADOS");
        titleCell.setCellStyle(titleStyle);
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 3));
        
        rowNum++;
        
        // Filtros Aplicados
        Row filterRow = sheet.createRow(rowNum++);
        filterRow.createCell(0).setCellValue("Filtros Aplicados:");
        filterRow.getCell(0).setCellStyle(headerStyle);
        
        Row filterDataRow1 = sheet.createRow(rowNum++);
        filterDataRow1.createCell(0).setCellValue("Campaña:");
        filterDataRow1.createCell(1).setCellValue(idCampania != null ? idCampania.toString() : "Todas");
        
        Row filterDataRow2 = sheet.createRow(rowNum++);
        filterDataRow2.createCell(0).setCellValue("Año:");
        filterDataRow2.createCell(1).setCellValue(anio != null ? anio.toString() : "Todos");
        
        Row filterDataRow3 = sheet.createRow(rowNum++);
        filterDataRow3.createCell(0).setCellValue("Mes:");
        filterDataRow3.createCell(1).setCellValue(mes != null ? mes.toString() : "Todos");
        
        Row filterDataRow4 = sheet.createRow(rowNum++);
        filterDataRow4.createCell(0).setCellValue("Curso:");
        filterDataRow4.createCell(1).setCellValue(idCurso != null ? idCurso.toString() : "Todos");
        
        rowNum++;
        
        // KPIs
        KpisGeneralesDTO kpis = generalService.getKpisGenerales(idCampania, anio, mes, idCurso);
        
        Row kpisHeaderRow = sheet.createRow(rowNum++);
        kpisHeaderRow.createCell(0).setCellValue("INDICADOR");
        kpisHeaderRow.createCell(1).setCellValue("VALOR");
        kpisHeaderRow.getCell(0).setCellStyle(headerStyle);
        kpisHeaderRow.getCell(1).setCellStyle(headerStyle);
        
        Row kpiRow1 = sheet.createRow(rowNum++);
        kpiRow1.createCell(0).setCellValue("Total Matriculados");
        Cell cell1 = kpiRow1.createCell(1);
        cell1.setCellValue(kpis.getTotalMatriculados());
        cell1.setCellStyle(numberStyle);
        
        Row kpiRow2 = sheet.createRow(rowNum++);
        kpiRow2.createCell(0).setCellValue("Total Aprobados");
        Cell cell2 = kpiRow2.createCell(1);
        cell2.setCellValue(kpis.getTotalAprobados());
        cell2.setCellStyle(numberStyle);
        
        Row kpiRow3 = sheet.createRow(rowNum++);
        kpiRow3.createCell(0).setCellValue("Total Desaprobados");
        Cell cell3 = kpiRow3.createCell(1);
        cell3.setCellValue(kpis.getTotalDesaprobados());
        cell3.setCellStyle(numberStyle);
        
        Row kpiRow4 = sheet.createRow(rowNum++);
        kpiRow4.createCell(0).setCellValue("Total Cursos");
        Cell cell4 = kpiRow4.createCell(1);
        cell4.setCellValue(kpis.getTotalCursos());
        cell4.setCellStyle(numberStyle);
        
        rowNum++;
        
        // Fecha de generación
        Row footerRow = sheet.createRow(rowNum++);
        footerRow.createCell(0).setCellValue("Fecha de Generación:");
        footerRow.createCell(1).setCellValue(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")));
        
        // Ajustar anchos de columna
        sheet.setColumnWidth(0, 6000);
        sheet.setColumnWidth(1, 4000);
    }

    private void createTendenciaCursosSheet(XSSFWorkbook workbook, Integer idCampania, Integer anio, Integer mes, Integer idCurso,
                                             CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("Tendencia Cursos");
        
        List<TendenciaCursosDTO> data = generalService.getTendenciaCursos(idCampania, anio, mes, idCurso);
        
        int rowNum = 0;
        
        // Headers
        Row headerRow = sheet.createRow(rowNum++);
        headerRow.createCell(0).setCellValue("Nombre Curso");
        headerRow.createCell(1).setCellValue("Año");
        headerRow.createCell(2).setCellValue("Mes");
        headerRow.createCell(3).setCellValue("Total Matriculados");
        
        for (int i = 0; i < 4; i++) {
            headerRow.getCell(i).setCellStyle(headerStyle);
        }
        
        // Data
        for (TendenciaCursosDTO item : data) {
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(item.getNombreCurso());
            Cell cellAnio = row.createCell(1);
            cellAnio.setCellValue(item.getAnio());
            cellAnio.setCellStyle(numberStyle);
            Cell cellMes = row.createCell(2);
            cellMes.setCellValue(item.getMes());
            cellMes.setCellStyle(numberStyle);
            Cell cellTotal = row.createCell(3);
            cellTotal.setCellValue(item.getTotalMatriculados());
            cellTotal.setCellStyle(numberStyle);
        }
        
        // Auto-size columns
        for (int i = 0; i < 4; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private void createMatriculadosMesSheet(XSSFWorkbook workbook, Integer idCampania, Integer anio, Integer mes, Integer idCurso,
                                             CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("Matriculados por Mes");
        
        List<MatriculadosPorMesDTO> data = generalService.getMatriculadosPorMes(idCampania, anio, mes, idCurso);
        
        int rowNum = 0;
        
        Row headerRow = sheet.createRow(rowNum++);
        headerRow.createCell(0).setCellValue("Periodo");
        headerRow.createCell(1).setCellValue("Año");
        headerRow.createCell(2).setCellValue("Mes");
        headerRow.createCell(3).setCellValue("Total Matriculados");
        
        for (int i = 0; i < 4; i++) {
            headerRow.getCell(i).setCellStyle(headerStyle);
        }
        
        for (MatriculadosPorMesDTO item : data) {
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(item.getPeriodo());
            Cell cellAnio = row.createCell(1);
            cellAnio.setCellValue(item.getAnio());
            cellAnio.setCellStyle(numberStyle);
            Cell cellMes = row.createCell(2);
            cellMes.setCellValue(item.getMes());
            cellMes.setCellStyle(numberStyle);
            Cell cellTotal = row.createCell(3);
            cellTotal.setCellValue(item.getTotalMatriculados());
            cellTotal.setCellStyle(numberStyle);
        }
        
        for (int i = 0; i < 4; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private void createMatriculadosCampaniaSheet(XSSFWorkbook workbook, Integer idCampania, Integer anio, Integer mes, Integer idCurso,
                                                  CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("Matriculados por Campaña");
        
        List<MatriculadosPorCampaniaDTO> data = generalService.getMatriculadosPorCampania(idCampania, anio, mes, idCurso);
        
        int rowNum = 0;
        
        Row headerRow = sheet.createRow(rowNum++);
        headerRow.createCell(0).setCellValue("Código Campaña");
        headerRow.createCell(1).setCellValue("Año");
        headerRow.createCell(2).setCellValue("Estado");
        headerRow.createCell(3).setCellValue("Total Matriculados");
        
        for (int i = 0; i < 4; i++) {
            headerRow.getCell(i).setCellStyle(headerStyle);
        }
        
        for (MatriculadosPorCampaniaDTO item : data) {
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(item.getCodigoCampania());
            Cell cellAnio = row.createCell(1);
            cellAnio.setCellValue(item.getAnio());
            cellAnio.setCellStyle(numberStyle);
            row.createCell(2).setCellValue(item.getEstadoCampania());
            Cell cellTotal = row.createCell(3);
            cellTotal.setCellValue(item.getTotalMatriculados());
            cellTotal.setCellStyle(numberStyle);
        }
        
        for (int i = 0; i < 4; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private void createEstatusAcademicoCursoSheet(XSSFWorkbook workbook, Integer idCampania, Integer anio, Integer mes, Integer idCurso,
                                                   CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("Estatus Académico");
        
        List<EstatusAcademicoPorCursoDTO> data = generalService.getEstatusAcademicoPorCurso(idCampania, anio, mes, idCurso);
        
        int rowNum = 0;
        
        Row headerRow = sheet.createRow(rowNum++);
        headerRow.createCell(0).setCellValue("Curso");
        headerRow.createCell(1).setCellValue("Total Matriculados");
        headerRow.createCell(2).setCellValue("Aprobados");
        headerRow.createCell(3).setCellValue("Desaprobados");
        headerRow.createCell(4).setCellValue("% Aprobados");
        headerRow.createCell(5).setCellValue("% Desaprobados");
        
        for (int i = 0; i < 6; i++) {
            headerRow.getCell(i).setCellStyle(headerStyle);
        }
        
        for (EstatusAcademicoPorCursoDTO item : data) {
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(item.getNombreCurso());
            Cell cell1 = row.createCell(1);
            cell1.setCellValue(item.getTotalMatriculados());
            cell1.setCellStyle(numberStyle);
            Cell cell2 = row.createCell(2);
            cell2.setCellValue(item.getTotalAprobados());
            cell2.setCellStyle(numberStyle);
            Cell cell3 = row.createCell(3);
            cell3.setCellValue(item.getTotalDesaprobados());
            cell3.setCellStyle(numberStyle);
            Cell cell4 = row.createCell(4);
            cell4.setCellValue(item.getPorcentajeAprobados());
            cell4.setCellStyle(createPercentStyle(workbook));
            Cell cell5 = row.createCell(5);
            cell5.setCellValue(item.getPorcentajeDesaprobados());
            cell5.setCellStyle(createPercentStyle(workbook));
        }
        
        for (int i = 0; i < 6; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private void createDetalleMatriculadosSheet(XSSFWorkbook workbook, Integer idCampania, Integer anio, Integer mes, Integer idCurso,
                                                 CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        // Esta hoja se puede implementar con un nuevo SP que traiga el detalle de matriculados
        XSSFSheet sheet = workbook.createSheet("Detalle Matriculados");
        
        Row headerRow = sheet.createRow(0);
        headerRow.createCell(0).setCellValue("NOTA: Implemente un stored procedure para obtener el detalle de matriculados por campaña");
        headerRow.getCell(0).setCellStyle(headerStyle);
        sheet.setColumnWidth(0, 20000);
    }

    // ==================== MÉTODOS PARA BLOQUE 2 (RENDIMIENTO) ====================
    
    private void createKPIsRendimientoSheet(XSSFWorkbook workbook, Integer idCurso, Integer idCampania, Integer mes, String dpi,
                                             CellStyle headerStyle, CellStyle titleStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("KPIs Rendimiento");
        
        int rowNum = 0;
        
        Row titleRow = sheet.createRow(rowNum++);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue("DASHBOARD DE RENDIMIENTO ACADÉMICO");
        titleCell.setCellStyle(titleStyle);
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 3));
        
        rowNum++;
        
        KpisRendimientoDTO kpis = rendimientoService.getKpisRendimiento(idCurso, idCampania, mes, dpi);
        
        Row kpisHeaderRow = sheet.createRow(rowNum++);
        kpisHeaderRow.createCell(0).setCellValue("INDICADOR");
        kpisHeaderRow.createCell(1).setCellValue("VALOR");
        kpisHeaderRow.getCell(0).setCellStyle(headerStyle);
        kpisHeaderRow.getCell(1).setCellStyle(headerStyle);
        
        Row kpiRow1 = sheet.createRow(rowNum++);
        kpiRow1.createCell(0).setCellValue("Total Alumnos");
        Cell cell1 = kpiRow1.createCell(1);
        cell1.setCellValue(kpis.getTotalAlumnos());
        cell1.setCellStyle(numberStyle);
        
        Row kpiRow2 = sheet.createRow(rowNum++);
        kpiRow2.createCell(0).setCellValue("Total Llamadas");
        Cell cell2 = kpiRow2.createCell(1);
        cell2.setCellValue(kpis.getTotalLlamadas());
        cell2.setCellStyle(numberStyle);
        
        Row kpiRow3 = sheet.createRow(rowNum++);
        kpiRow3.createCell(0).setCellValue("Total Campañas");
        Cell cell3 = kpiRow3.createCell(1);
        cell3.setCellValue(kpis.getTotalCampanias());
        cell3.setCellStyle(numberStyle);
        
        Row kpiRow4 = sheet.createRow(rowNum++);
        kpiRow4.createCell(0).setCellValue("Total Cursos");
        Cell cell4 = kpiRow4.createCell(1);
        cell4.setCellValue(kpis.getTotalCursos());
        cell4.setCellStyle(numberStyle);
        
        sheet.setColumnWidth(0, 6000);
        sheet.setColumnWidth(1, 4000);
    }

    private void createEstatusDetalladoSheet(XSSFWorkbook workbook, Integer idCurso, Integer idCampania, Integer mes, String dpi,
                                              CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("Estatus Detallado");
        
        EstatusAcademicoDetalladoDTO data = rendimientoService.getEstatusAcademicoDetallado(idCurso, idCampania, mes, dpi);
        
        int rowNum = 0;
        
        Row headerRow = sheet.createRow(rowNum++);
        headerRow.createCell(0).setCellValue("CATEGORÍA");
        headerRow.createCell(1).setCellValue("CANTIDAD");
        headerRow.createCell(2).setCellValue("PORCENTAJE");
        
        for (int i = 0; i < 3; i++) {
            headerRow.getCell(i).setCellStyle(headerStyle);
        }
        
        Row row1 = sheet.createRow(rowNum++);
        row1.createCell(0).setCellValue("Aprobados");
        Cell cell1 = row1.createCell(1);
        cell1.setCellValue(data.getTotalAprobados());
        cell1.setCellStyle(numberStyle);
        Cell cell1p = row1.createCell(2);
        cell1p.setCellValue(data.getPorcentajeAprobados() / 100);
        cell1p.setCellStyle(createPercentStyle(workbook));
        
        Row row2 = sheet.createRow(rowNum++);
        row2.createCell(0).setCellValue("Desaprobados");
        Cell cell2 = row2.createCell(1);
        cell2.setCellValue(data.getTotalDesaprobados());
        cell2.setCellStyle(numberStyle);
        
        Row row3 = sheet.createRow(rowNum++);
        row3.createCell(0).setCellValue("Desaprobados DPI");
        Cell cell3 = row3.createCell(1);
        cell3.setCellValue(data.getTotalDesaprobadosDpi());
        cell3.setCellStyle(numberStyle);
        Cell cell3p = row3.createCell(2);
        cell3p.setCellValue(data.getPorcentajeDpi() / 100);
        cell3p.setCellStyle(createPercentStyle(workbook));
        
        for (int i = 0; i < 3; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private void createEvolucionDpiSheet(XSSFWorkbook workbook, Integer idCurso, Integer idCampania, Integer mes, String dpi,
                                          CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("Evolución DPI");
        
        List<EvolucionDpiPorMesDTO> data = rendimientoService.getEvolucionDpiPorMes(idCurso, idCampania, mes, dpi);
        
        int rowNum = 0;
        
        Row headerRow = sheet.createRow(rowNum++);
        headerRow.createCell(0).setCellValue("Periodo");
        headerRow.createCell(1).setCellValue("Con DPI");
        headerRow.createCell(2).setCellValue("Sin DPI");
        headerRow.createCell(3).setCellValue("Sin Información");
        headerRow.createCell(4).setCellValue("Total");
        
        for (int i = 0; i < 5; i++) {
            headerRow.getCell(i).setCellStyle(headerStyle);
        }
        
        for (EvolucionDpiPorMesDTO item : data) {
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(item.getPeriodo());
            Cell cell1 = row.createCell(1);
            cell1.setCellValue(item.getConDpi());
            cell1.setCellStyle(numberStyle);
            Cell cell2 = row.createCell(2);
            cell2.setCellValue(item.getSinDpi());
            cell2.setCellStyle(numberStyle);
            Cell cell3 = row.createCell(3);
            cell3.setCellValue(item.getDpiNull());
            cell3.setCellStyle(numberStyle);
            Cell cell4 = row.createCell(4);
            cell4.setCellValue(item.getTotal());
            cell4.setCellStyle(numberStyle);
        }
        
        for (int i = 0; i < 5; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private void createFaltasMesSheet(XSSFWorkbook workbook, Integer idCurso, Integer idCampania, Integer mes, String dpi,
                                       CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("Faltas por Mes");
        
        List<CantidadFaltasPorMesDTO> data = rendimientoService.getCantidadFaltasPorMes(idCurso, idCampania, mes, dpi);
        
        int rowNum = 0;
        
        Row headerRow = sheet.createRow(rowNum++);
        headerRow.createCell(0).setCellValue("Periodo");
        headerRow.createCell(1).setCellValue("Total Faltas");
        headerRow.createCell(2).setCellValue("Total Alumnos");
        headerRow.createCell(3).setCellValue("Promedio Faltas/Alumno");
        
        for (int i = 0; i < 4; i++) {
            headerRow.getCell(i).setCellStyle(headerStyle);
        }
        
        for (CantidadFaltasPorMesDTO item : data) {
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(item.getPeriodo());
            Cell cell1 = row.createCell(1);
            cell1.setCellValue(item.getTotalFaltas());
            cell1.setCellStyle(numberStyle);
            Cell cell2 = row.createCell(2);
            cell2.setCellValue(item.getTotalAlumnos());
            cell2.setCellStyle(numberStyle);
            Cell cell3 = row.createCell(3);
            cell3.setCellValue(item.getPromedioFaltasPorAlumno());
            cell3.setCellStyle(createDecimalStyle(workbook));
        }
        
        for (int i = 0; i < 4; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private void createResumenDpiSheet(XSSFWorkbook workbook, Integer idCurso, Integer idCampania, Integer mes, String dpi,
                                        CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("Resumen DPI");
        
        List<ResumenDpiDTO> data = rendimientoService.getResumenDpi(idCurso, idCampania, mes, dpi);
        
        int rowNum = 0;
        
        Row headerRow = sheet.createRow(rowNum++);
        headerRow.createCell(0).setCellValue("Categoría DPI");
        headerRow.createCell(1).setCellValue("Total Alumnos");
        headerRow.createCell(2).setCellValue("Porcentaje");
        
        for (int i = 0; i < 3; i++) {
            headerRow.getCell(i).setCellStyle(headerStyle);
        }
        
        for (ResumenDpiDTO item : data) {
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(item.getCategoriaDpi());
            Cell cell1 = row.createCell(1);
            cell1.setCellValue(item.getTotalAlumnos());
            cell1.setCellStyle(numberStyle);
            Cell cell2 = row.createCell(2);
            cell2.setCellValue(item.getPorcentaje() / 100);
            cell2.setCellStyle(createPercentStyle(workbook));
        }
        
        for (int i = 0; i < 3; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private void createNotasExamenSheet(XSSFWorkbook workbook, Integer idCurso, Integer idCampania, Integer mes, String dpi,
                                         CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("Notas Examen Final");
        
        List<NotasExamenFinalDTO> data = rendimientoService.getNotasExamenFinal(idCurso, idCampania, mes, dpi);
        
        int rowNum = 0;
        
        Row headerRow = sheet.createRow(rowNum++);
        headerRow.createCell(0).setCellValue("Categoría Nota");
        headerRow.createCell(1).setCellValue("Total Alumnos");
        headerRow.createCell(2).setCellValue("Promedio Nota");
        headerRow.createCell(3).setCellValue("Porcentaje");
        
        for (int i = 0; i < 4; i++) {
            headerRow.getCell(i).setCellStyle(headerStyle);
        }
        
        for (NotasExamenFinalDTO item : data) {
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(item.getCategoriaNota());
            Cell cell1 = row.createCell(1);
            cell1.setCellValue(item.getTotalAlumnos());
            cell1.setCellStyle(numberStyle);
            Cell cell2 = row.createCell(2);
            cell2.setCellValue(item.getPromedioNota());
            cell2.setCellStyle(createDecimalStyle(workbook));
            Cell cell3 = row.createCell(3);
            cell3.setCellValue(item.getPorcentaje() / 100);
            cell3.setCellStyle(createPercentStyle(workbook));
        }
        
        for (int i = 0; i < 4; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private void createLlamadasMesSheet(XSSFWorkbook workbook, Integer idCurso, Integer idCampania, Integer mes, String dpi,
                                         CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("Llamadas por Mes");
        
        List<LlamadasPorMesDTO> data = rendimientoService.getLlamadasPorMes(idCurso, idCampania, mes, dpi);
        
        int rowNum = 0;
        
        Row headerRow = sheet.createRow(rowNum++);
        headerRow.createCell(0).setCellValue("Periodo");
        headerRow.createCell(1).setCellValue("Contestó");
        headerRow.createCell(2).setCellValue("No Contestó");
        headerRow.createCell(3).setCellValue("Total Llamadas");
        
        for (int i = 0; i < 4; i++) {
            headerRow.getCell(i).setCellStyle(headerStyle);
        }
        
        for (LlamadasPorMesDTO item : data) {
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(item.getPeriodo());
            Cell cell1 = row.createCell(1);
            cell1.setCellValue(item.getTotalContesto());
            cell1.setCellStyle(numberStyle);
            Cell cell2 = row.createCell(2);
            cell2.setCellValue(item.getTotalNoContesto());
            cell2.setCellStyle(numberStyle);
            Cell cell3 = row.createCell(3);
            cell3.setCellValue(item.getTotalLlamadas());
            cell3.setCellStyle(numberStyle);
        }
        
        for (int i = 0; i < 4; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private void createDatosSesionSheet(XSSFWorkbook workbook, int nroSesion, Integer idCurso, Integer idCampania, Integer mes, String dpi,
                                         CellStyle headerStyle, CellStyle dataStyle, CellStyle numberStyle) {
        XSSFSheet sheet = workbook.createSheet("Sesión " + nroSesion);
        
        List<DatosSesionDTO> datosAsistencia = rendimientoService.getDatosSesion(nroSesion, idCurso, idCampania, mes, dpi);
        List<CondicionLlamadaSesionDTO> datosCondicion = rendimientoService.getCondicionLlamadaSesion(nroSesion, idCurso, idCampania, mes, dpi);
        List<ObservacionesSesionDTO> observaciones = rendimientoService.getObservacionesSesion(nroSesion, idCurso, idCampania, mes, dpi);
        
        int rowNum = 0;
        
        // Título
        Row titleRow = sheet.createRow(rowNum++);
        titleRow.createCell(0).setCellValue("SESIÓN " + nroSesion);
        titleRow.getCell(0).setCellStyle(createTitleStyle(workbook));
        rowNum++;
        
        // Datos de asistencia
        if (!datosAsistencia.isEmpty()) {
            DatosSesionDTO asistencia = datosAsistencia.get(0);
            
            Row headerRow1 = sheet.createRow(rowNum++);
            headerRow1.createCell(0).setCellValue("CONCEPTO");
            headerRow1.createCell(1).setCellValue("CANTIDAD");
            headerRow1.getCell(0).setCellStyle(headerStyle);
            headerRow1.getCell(1).setCellStyle(headerStyle);
            
            Row row1 = sheet.createRow(rowNum++);
            row1.createCell(0).setCellValue("Asistencias");
            Cell cell1 = row1.createCell(1);
            cell1.setCellValue(asistencia.getTotalAsistencias());
            cell1.setCellStyle(numberStyle);
            
            Row row2 = sheet.createRow(rowNum++);
            row2.createCell(0).setCellValue("Faltas");
            Cell cell2 = row2.createCell(1);
            cell2.setCellValue(asistencia.getTotalFaltas());
            cell2.setCellStyle(numberStyle);
            
            Row row3 = sheet.createRow(rowNum++);
            row3.createCell(0).setCellValue("Tardanzas");
            Cell cell3 = row3.createCell(1);
            cell3.setCellValue(asistencia.getTotalTardanzas());
            cell3.setCellStyle(numberStyle);
            
            rowNum++;
        }
        
        // Condición de llamada
        if (!datosCondicion.isEmpty()) {
            Row headerRow2 = sheet.createRow(rowNum++);
            headerRow2.createCell(0).setCellValue("CONDICIÓN LLAMADA");
            headerRow2.createCell(1).setCellValue("TOTAL");
            headerRow2.createCell(2).setCellValue("PORCENTAJE");
            headerRow2.getCell(0).setCellStyle(headerStyle);
            headerRow2.getCell(1).setCellStyle(headerStyle);
            headerRow2.getCell(2).setCellStyle(headerStyle);
            
            for (CondicionLlamadaSesionDTO cond : datosCondicion) {
                Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(cond.getCondicionLlamada());
                Cell cell1 = row.createCell(1);
                cell1.setCellValue(cond.getTotal());
                cell1.setCellStyle(numberStyle);
                Cell cell2 = row.createCell(2);
                cell2.setCellValue(cond.getPorcentaje() / 100);
                cell2.setCellStyle(createPercentStyle(workbook));
            }
            rowNum++;
        }
        
        // Observaciones
        if (!observaciones.isEmpty()) {
            Row headerRow3 = sheet.createRow(rowNum++);
            headerRow3.createCell(0).setCellValue("OBSERVACIÓN");
            headerRow3.createCell(1).setCellValue("OCURRENCIAS");
            headerRow3.getCell(0).setCellStyle(headerStyle);
            headerRow3.getCell(1).setCellStyle(headerStyle);
            
            for (ObservacionesSesionDTO obs : observaciones) {
                Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(obs.getObservacion());
                Cell cell = row.createCell(1);
                cell.setCellValue(obs.getTotalOcurrencias());
                cell.setCellStyle(numberStyle);
            }
        }
        
        for (int i = 0; i < 3; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    // ==================== ESTILOS ====================
    
    private CellStyle createHeaderStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        font.setFontHeightInPoints((short) 12);
        style.setFont(font);
        style.setFillForegroundColor(new XSSFColor(new byte[]{(byte) 33, (byte) 6, (byte) 114}, null)); // #210672
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        return style;
    }

    private CellStyle createTitleStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 16);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(new XSSFColor(new byte[]{(byte) 255, (byte) 143, (byte) 0}, null)); // #FF8F00
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        return style;
    }

    private CellStyle createDataStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setAlignment(HorizontalAlignment.LEFT);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        return style;
    }

    private CellStyle createNumberStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        DataFormat format = workbook.createDataFormat();
        style.setDataFormat(format.getFormat("#,##0"));
        style.setAlignment(HorizontalAlignment.RIGHT);
        return style;
    }

    private CellStyle createPercentStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        DataFormat format = workbook.createDataFormat();
        style.setDataFormat(format.getFormat("0.00%"));
        style.setAlignment(HorizontalAlignment.RIGHT);
        return style;
    }

    private CellStyle createDecimalStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        DataFormat format = workbook.createDataFormat();
        style.setDataFormat(format.getFormat("#,##0.00"));
        style.setAlignment(HorizontalAlignment.RIGHT);
        return style;
    }
}