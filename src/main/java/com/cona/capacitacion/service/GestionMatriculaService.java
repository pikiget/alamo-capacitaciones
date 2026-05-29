package com.cona.capacitacion.service;

import com.cona.capacitacion.dto.matricula.GestionMatriculaActualizarRequest;
import com.cona.capacitacion.dto.matricula.GestionMatriculaDetalleDto;
import com.cona.capacitacion.dto.matricula.GestionMatriculaListadoDto;
import com.cona.capacitacion.model.Matricula;
import com.cona.capacitacion.model.Seguimiento;
import com.cona.capacitacion.repository.IMatriculaRepository;
import com.cona.capacitacion.repository.ISeguimientoRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class GestionMatriculaService {

    @PersistenceContext
    private EntityManager em;

    private final IMatriculaRepository matriculaRepo;
    private final ISeguimientoRepository seguimientoRepo;

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Set<String> ESTADOS_MATRICULA = Set.of("VIGENTE", "CANCELADO", "CULMINADO");
    private static final Set<String> ESTADOS_ACADEMICO  = Set.of("APROBADO", "DESAPROBADO", "INDETERMINADO");

    // -------------------------------------------------------------------------
    // LISTADO PAGINADO
    // -------------------------------------------------------------------------

    public Map<String, Object> obtenerListadoPaginado(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String estadoAcademico, String busqueda,
            int page, int size) {

        List<GestionMatriculaListadoDto> todos = ejecutarListado(
                idCampania, idCurso, idGrupo, estadoAcademico, busqueda);

        int total  = todos.size();
        int offset = page * size;
        List<GestionMatriculaListadoDto> pagina =
                todos.subList(Math.min(offset, total), Math.min(offset + size, total));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content",       pagina);
        result.put("totalElements", total);
        result.put("totalPages",    size == 0 ? 0 : (int) Math.ceil((double) total / size));
        result.put("page",          page);
        result.put("size",          size);
        return result;
    }

    // -------------------------------------------------------------------------
    // LISTADO COMPLETO (para Excel)
    // -------------------------------------------------------------------------

    public List<GestionMatriculaListadoDto> obtenerListadoCompleto(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String estadoAcademico, String busqueda) {
        return ejecutarListado(idCampania, idCurso, idGrupo, estadoAcademico, busqueda);
    }

    // -------------------------------------------------------------------------
    // EXPORTAR EXCEL
    // -------------------------------------------------------------------------

    public byte[] exportarExcel(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String estadoAcademico, String busqueda) {

        List<GestionMatriculaListadoDto> todos =
                ejecutarListado(idCampania, idCurso, idGrupo, estadoAcademico, busqueda);

        try (Workbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = wb.createSheet("Matrículas");
            CellStyle headerStyle = crearHeaderStyle(wb);

            String[] headers = {
                    "DNI", "Trabajador", "Teléfono", "Correo",
                    "Campaña", "Curso", "Grupo",
                    "Estado académico", "Fecha matrícula", "Código matrícula"
            };

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, 5000);
            }

            int r = 1;
            for (GestionMatriculaListadoDto dto : todos) {
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(nullSafe(dto.getDni()));
                row.createCell(1).setCellValue(nullSafe(dto.getTrabajador()));
                row.createCell(2).setCellValue(nullSafe(dto.getTelefono()));
                row.createCell(3).setCellValue(nullSafe(dto.getCorreo()));
                row.createCell(4).setCellValue(nullSafe(dto.getCampania()));
                row.createCell(5).setCellValue(nullSafe(dto.getCurso()));
                row.createCell(6).setCellValue(nullSafe(dto.getGrupo()));
                row.createCell(7).setCellValue(nullSafe(dto.getEstadoAcademico()));
                row.createCell(8).setCellValue(nullSafe(dto.getFechaMatricula()));
                row.createCell(9).setCellValue(nullSafe(dto.getCodigoMatricula()));
            }

            wb.write(out);
            return out.toByteArray();

        } catch (Exception e) {
            throw new RuntimeException("Error al generar Excel de matrículas", e);
        }
    }

    // -------------------------------------------------------------------------
    // DETALLE PARA MODAL DE EDICIÓN
    // -------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    public GestionMatriculaDetalleDto obtenerDetalle(Integer idMatricula) {
        String sql = """
                SELECT
                    m.id_matricula,
                    p.dni,
                    CONCAT(p.nombres,' ',p.apellidos) AS trabajador,
                    p.telefono,
                    u.correo,
                    CONCAT(c.codigo_campania,' ',c.anio) AS campania,
                    cu.nombre_curso,
                    COALESCE(g.codigo_grupo,'') AS grupo,
                    m.estado AS estado_matricula,
                    s.estado_academico,
                    m.fecha_matricula,
                    m.codigo_matricula,
                    r.id_registro,
                    CASE WHEN s.id_seguimiento IS NOT NULL THEN 1 ELSE 0 END AS tiene_seguimiento
                FROM tb_matricula m
                INNER JOIN tb_registro r        ON r.id_registro     = m.id_registro
                INNER JOIN tb_usuario u          ON u.id_usuario      = m.id_usuario
                INNER JOIN tb_persona p          ON p.id_persona      = u.id_persona
                INNER JOIN tb_curso_campania cc  ON cc.id_curso_campania = m.id_curso_campania
                INNER JOIN tb_curso cu           ON cu.id_curso       = cc.id_curso
                INNER JOIN tb_campania c         ON c.id_campania     = cc.id_campania
                LEFT  JOIN tb_grupo g            ON g.id_grupo        = r.id_grupo
                LEFT  JOIN tb_seguimiento s      ON s.id_registro     = r.id_registro
                WHERE m.id_matricula = :idMatricula
                """;

        Query query = em.createNativeQuery(sql);
        query.setParameter("idMatricula", idMatricula);

        List<Object[]> rows = query.getResultList();
        if (rows.isEmpty()) return null;

        Object[] row = rows.get(0);
        GestionMatriculaDetalleDto dto = new GestionMatriculaDetalleDto();
        dto.setIdMatricula(toInt(row[0]));
        dto.setDni(str(row[1]));
        dto.setTrabajador(str(row[2]));
        dto.setTelefono(str(row[3]));
        dto.setCorreo(str(row[4]));
        dto.setCampania(str(row[5]));
        dto.setCurso(str(row[6]));
        dto.setGrupo(str(row[7]));
        dto.setEstadoMatricula(str(row[8]));
        dto.setEstadoAcademico(normalizarEstadoAcademico(str(row[9])));
        dto.setFechaMatricula(strDate(row[10]));
        dto.setCodigoMatricula(str(row[11]));
        dto.setIdRegistro(toInt(row[12]));
        dto.setTieneSeguimiento(toInt(row[13]) == 1);
        return dto;
    }

    // -------------------------------------------------------------------------
    // ACTUALIZAR ESTADO MATRÍCULA Y/O ESTADO ACADÉMICO
    // -------------------------------------------------------------------------

    @Transactional
    public void actualizar(Integer idMatricula, GestionMatriculaActualizarRequest req, Integer idAdmin) {

        Matricula m = matriculaRepo.findById(idMatricula)
                .orElseThrow(() -> new IllegalArgumentException("Matrícula no encontrada: " + idMatricula));

        // --- Estado matrícula ---
        if (hasValue(req.getEstadoMatricula())) {
            String est = req.getEstadoMatricula().trim().toUpperCase();
            if (!ESTADOS_MATRICULA.contains(est)) {
                throw new IllegalArgumentException("Estado de matrícula inválido: " + req.getEstadoMatricula());
            }
            m.setEstado(Matricula.Estado.valueOf(est));
        }

        m.setDateUpdate(LocalDateTime.now());
        m.setUserUpdate(idAdmin);
        matriculaRepo.save(m);

        // --- Estado académico ---
        if (req.getEstadoAcademico() != null) {
            String ea = req.getEstadoAcademico().trim().toUpperCase();

            if (!ea.isEmpty() && !ESTADOS_ACADEMICO.contains(ea)) {
                throw new IllegalArgumentException("Estado académico inválido: " + req.getEstadoAcademico());
            }

            Integer idRegistro = m.getRegistro().getIdRegistro();
            Seguimiento seg = seguimientoRepo.findByRegistro_IdRegistro(idRegistro)
                    .orElseThrow(() -> new IllegalStateException(
                            "Esta matrícula no tiene seguimiento registrado. No se puede editar el estado académico."));

            // INDETERMINADO o vacío → persistir NULL
            String valorPersistir = (ea.isEmpty() || "INDETERMINADO".equals(ea)) ? null : ea;
            seg.setEstadoAcademico(valorPersistir);
            seg.setDateUpdate(LocalDateTime.now());
            seg.setUserUpdate(idAdmin);
            seguimientoRepo.save(seg);
        }
    }

    // =========================================================================
    // QUERY CORE
    // =========================================================================

    @SuppressWarnings("unchecked")
    private List<GestionMatriculaListadoDto> ejecutarListado(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String estadoAcademico, String busqueda) {

        StringBuilder sql = new StringBuilder("""
                SELECT
                    m.id_matricula,
                    p.dni,
                    CONCAT(p.nombres,' ',p.apellidos)      AS trabajador,
                    p.telefono,
                    u.correo,
                    CONCAT(c.codigo_campania,' ',c.anio)   AS campania,
                    cu.nombre_curso,
                    COALESCE(g.codigo_grupo,'')            AS grupo,
                    m.estado                               AS estado_matricula,
                    s.estado_academico,
                    m.fecha_matricula,
                    m.codigo_matricula,
                    CASE WHEN m.id_curso_campania <> r.id_curso_campania THEN 1 ELSE 0 END AS inconsistencia_cc
                FROM tb_matricula m
                INNER JOIN tb_registro r        ON r.id_registro        = m.id_registro
                INNER JOIN tb_usuario u          ON u.id_usuario         = m.id_usuario
                INNER JOIN tb_persona p          ON p.id_persona         = u.id_persona
                INNER JOIN tb_curso_campania cc  ON cc.id_curso_campania = m.id_curso_campania
                INNER JOIN tb_curso cu           ON cu.id_curso          = cc.id_curso
                INNER JOIN tb_campania c         ON c.id_campania        = cc.id_campania
                LEFT  JOIN tb_grupo g            ON g.id_grupo           = r.id_grupo
                LEFT  JOIN tb_seguimiento s      ON s.id_registro        = r.id_registro
                WHERE 1=1
                """);

        Map<String, Object> params = new HashMap<>();

        if (idCampania != null) {
            sql.append("AND cc.id_campania = :idCampania ");
            params.put("idCampania", idCampania);
        }
        if (idCurso != null) {
            sql.append("AND cc.id_curso = :idCurso ");
            params.put("idCurso", idCurso);
        }
        if (idGrupo != null) {
            sql.append("AND r.id_grupo = :idGrupo ");
            params.put("idGrupo", idGrupo);
        }

        if (hasValue(estadoAcademico)) {
            switch (estadoAcademico.trim().toUpperCase()) {
                case "APROBADO"    -> sql.append("AND s.estado_academico = 'APROBADO' ");
                case "DESAPROBADO" -> sql.append("AND s.estado_academico = 'DESAPROBADO' ");
                case "INDETERMINADO" -> sql.append(
                        "AND (s.estado_academico IS NULL " +
                        "OR s.estado_academico NOT IN ('APROBADO','DESAPROBADO')) ");
            }
        }

        if (hasValue(busqueda)) {
            String like = "%" + busqueda.trim() + "%";
            sql.append("AND (p.dni LIKE :busq " +
                    "OR p.nombres LIKE :busq " +
                    "OR p.apellidos LIKE :busq " +
                    "OR CONCAT(p.nombres,' ',p.apellidos) LIKE :busq " +
                    "OR p.telefono LIKE :busq " +
                    "OR u.correo LIKE :busq) ");
            params.put("busq", like);
        }

        sql.append("ORDER BY c.anio DESC, c.codigo_campania ASC, p.apellidos ASC, p.nombres ASC ");

        Query query = em.createNativeQuery(sql.toString());
        params.forEach(query::setParameter);

        List<Object[]> rows = query.getResultList();
        List<GestionMatriculaListadoDto> result = new ArrayList<>(rows.size());

        for (Object[] row : rows) {
            GestionMatriculaListadoDto dto = new GestionMatriculaListadoDto();
            dto.setIdMatricula(toInt(row[0]));
            dto.setDni(str(row[1]));
            dto.setTrabajador(str(row[2]));
            dto.setTelefono(str(row[3]));
            dto.setCorreo(str(row[4]));
            dto.setCampania(str(row[5]));
            dto.setCurso(str(row[6]));
            dto.setGrupo(str(row[7]));
            dto.setEstadoMatricula(str(row[8]));
            dto.setEstadoAcademico(normalizarEstadoAcademico(str(row[9])));
            dto.setFechaMatricula(strDate(row[10]));
            dto.setCodigoMatricula(str(row[11]));
            dto.setInconsistenciaCursoCampania(toInt(row[12]) == 1);
            dto.setInconsistenciaGrupo(false); // reservado para futura implementación
            result.add(dto);
        }
        return result;
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private static String normalizarEstadoAcademico(String raw) {
        if ("APROBADO".equals(raw))    return "APROBADO";
        if ("DESAPROBADO".equals(raw)) return "DESAPROBADO";
        return "INDETERMINADO";
    }

    private static boolean hasValue(String s) {
        return s != null && !s.isBlank();
    }

    private static String str(Object val) {
        return val == null ? null : String.valueOf(val);
    }

    private static String nullSafe(String val) {
        return val == null ? "" : val;
    }

    private static Integer toInt(Object val) {
        if (val == null) return null;
        if (val instanceof Number n) return n.intValue();
        if (val instanceof BigInteger bi) return bi.intValue();
        try { return Integer.parseInt(String.valueOf(val)); } catch (NumberFormatException e) { return null; }
    }

    private static String strDate(Object val) {
        if (val == null) return null;
        if (val instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime().format(FMT);
        }
        if (val instanceof java.time.LocalDateTime ldt) {
            return ldt.format(FMT);
        }
        return String.valueOf(val);
    }

    private static CellStyle crearHeaderStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        return style;
    }
}
