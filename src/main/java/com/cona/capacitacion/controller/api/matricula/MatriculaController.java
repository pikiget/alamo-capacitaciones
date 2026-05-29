package com.cona.capacitacion.controller.api.matricula;

import com.cona.capacitacion.dto.matricula.ImportacionAsistenciaErrorDto;
import com.cona.capacitacion.dto.matricula.ImportacionAsistenciaResponseDto;
import com.cona.capacitacion.dto.matricula.ImportacionAsistenciaResumenDto;
import com.cona.capacitacion.service.asistencia.MatriculaCsvService;
import com.cona.capacitacion.service.asistencia.MatriculaCsvService.CabecerasInvalidasException;
import com.cona.capacitacion.service.asistencia.MatriculaCsvService.LimiteSuperadoException;
import com.cona.capacitacion.web.util.WebSessionUtil;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/matricula")
@RequiredArgsConstructor
public class MatriculaController {

    private final JdbcTemplate jdbc;
    private final MatriculaCsvService service;
    private final WebSessionUtil webSessionUtil;
    
    @GetMapping("/exists/{idRegistro}")
    public ResponseEntity<?> exists(@PathVariable Integer idRegistro) {
        Integer c = jdbc.queryForObject(
                "SELECT COUNT(*) FROM tb_matricula WHERE id_registro = ?", Integer.class, idRegistro);
        boolean exists = (c != null && c > 0);
        return ResponseEntity.ok(Map.of("exists", exists));
    }

    // -------------------------------------------------------
    // POST /api/matricula/importar-csv
    // -------------------------------------------------------
    @PostMapping(value = "/importar-csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportacionAsistenciaResponseDto> importarCsv(
            @RequestParam("file") MultipartFile file,
            HttpSession session) {

        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(ImportacionAsistenciaResponseDto.builder()
                    .ok(false)
                    .message("El archivo CSV está vacío.")
                    .data(null)
                    .build());
        }

        Integer idAdmin = webSessionUtil.getUserId(session);

        try {
            ImportacionAsistenciaResumenDto resumen = service.importarDesdeCsv(file, idAdmin);

            boolean sinObservaciones = resumen.getTotalErrores() == 0 && resumen.getTotalWarnings() == 0;
            String mensaje = sinObservaciones
                    ? "CSV procesado correctamente. Todas las filas fueron cargadas."
                    : "CSV procesado con observaciones. Algunas filas requieren revisión.";

            return ResponseEntity.ok(ImportacionAsistenciaResponseDto.builder()
                    .ok(true)
                    .message(mensaje)
                    .data(resumen)
                    .build());

        } catch (CabecerasInvalidasException e) {
            return ResponseEntity.badRequest().body(ImportacionAsistenciaResponseDto.builder()
                    .ok(false)
                    .message("El CSV no pudo procesarse porque faltan cabeceras obligatorias.")
                    .data(Map.of(
                            "cabecerasFaltantes", e.faltantes,
                            "cabecerasDetectadas", e.detectadas))
                    .build());

        } catch (LimiteSuperadoException e) {
            return ResponseEntity.badRequest().body(ImportacionAsistenciaResponseDto.builder()
                    .ok(false)
                    .message("El archivo supera el límite de " + e.limite + " filas. Contiene: " + e.total + " filas.")
                    .data(null)
                    .build());

        } catch (Exception e) {
            log.error("[importar-csv] Error inesperado", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ImportacionAsistenciaResponseDto.builder()
                            .ok(false)
                            .message("Ocurrió un error interno al procesar la importación.")
                            .data(null)
                            .build());
        }
    }

    // -------------------------------------------------------
    // GET /api/matricula/importaciones/{idCarga}/errores.xlsx
    // -------------------------------------------------------
    @GetMapping("/importaciones/{idCarga}/errores.xlsx")
    public ResponseEntity<byte[]> descargarErroresExcel(@PathVariable String idCarga) {
        try {
            List<ImportacionAsistenciaErrorDto> errores = jdbc.query("""
                SELECT nro_fila, dni, campania, anio, curso, grupo,
                       severidad, codigo_error, motivo, campo, valor_recibido
                FROM tb_importacion_asistencia_error
                WHERE id_carga = ?
                ORDER BY nro_fila, severidad
                """,
                (rs, rowNum) -> ImportacionAsistenciaErrorDto.builder()
                        .nroFila(rs.getObject("nro_fila", Integer.class))
                        .dni(rs.getString("dni"))
                        .campania(rs.getString("campania"))
                        .anio(rs.getObject("anio", Integer.class))
                        .curso(rs.getString("curso"))
                        .grupo(rs.getString("grupo"))
                        .severidad(rs.getString("severidad"))
                        .codigoError(rs.getString("codigo_error"))
                        .motivo(rs.getString("motivo"))
                        .campo(rs.getString("campo"))
                        .valorRecibido(rs.getString("valor_recibido"))
                        .build(),
                idCarga);

            byte[] xlsx = generarExcelErrores(errores);

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"errores_importacion_asistencia_" + idCarga + ".xlsx\"")
                    .contentType(MediaType.parseMediaType(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(xlsx);

        } catch (Exception e) {
            log.error("[errores-xlsx] Error generando Excel idCarga={}", idCarga, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    // -------------------------------------------------------
    // Generar Excel de errores con POI
    // -------------------------------------------------------
    private byte[] generarExcelErrores(List<ImportacionAsistenciaErrorDto> errores) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = wb.createSheet("Errores");

            // Estilos
            CellStyle headerStyle = wb.createCellStyle();
            Font headerFont = wb.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            CellStyle errorStyle = wb.createCellStyle();
            Font errorFont = wb.createFont();
            errorFont.setColor(IndexedColors.RED.getIndex());
            errorStyle.setFont(errorFont);

            CellStyle warnStyle = wb.createCellStyle();
            Font warnFont = wb.createFont();
            warnFont.setColor(IndexedColors.DARK_YELLOW.getIndex());
            warnStyle.setFont(warnFont);

            // Cabecera
            String[] cols = {"Fila", "DNI", "Campaña", "Año", "Curso", "Grupo",
                             "Severidad", "Código", "Detalle", "Campo", "Valor recibido"};
            Row header = sheet.createRow(0);
            for (int i = 0; i < cols.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(cols[i]);
                cell.setCellStyle(headerStyle);
            }

            // Datos
            int rowIdx = 1;
            for (ImportacionAsistenciaErrorDto e : errores) {
                Row row = sheet.createRow(rowIdx++);
                CellStyle rowStyle = "ERROR".equals(e.getSeveridad()) ? errorStyle : warnStyle;

                setCell(row, 0, e.getNroFila() != null ? String.valueOf(e.getNroFila()) : "", rowStyle);
                setCell(row, 1, nullSafe(e.getDni()), rowStyle);
                setCell(row, 2, nullSafe(e.getCampania()), rowStyle);
                setCell(row, 3, e.getAnio() != null ? String.valueOf(e.getAnio()) : "", rowStyle);
                setCell(row, 4, nullSafe(e.getCurso()), rowStyle);
                setCell(row, 5, nullSafe(e.getGrupo()), rowStyle);
                setCell(row, 6, nullSafe(e.getSeveridad()), rowStyle);
                setCell(row, 7, nullSafe(e.getCodigoError()), rowStyle);
                setCell(row, 8, nullSafe(e.getMotivo()), rowStyle);
                setCell(row, 9, nullSafe(e.getCampo()), rowStyle);
                setCell(row, 10, nullSafe(e.getValorRecibido()), rowStyle);
            }

            // Autosize
            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        }
    }

    private void setCell(Row row, int col, String value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value != null ? value : "");
        cell.setCellStyle(style);
    }

    private String nullSafe(String s) { return s == null ? "" : s; }
}
