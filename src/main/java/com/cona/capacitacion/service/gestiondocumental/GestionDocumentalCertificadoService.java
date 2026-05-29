package com.cona.capacitacion.service.gestiondocumental;

import com.cona.capacitacion.dto.gestiondocumental.GestionDocumentalCertificadoDetalleDto;
import com.cona.capacitacion.dto.gestiondocumental.GestionDocumentalCertificadoListadoDto;
import com.cona.capacitacion.dto.gestiondocumental.GestionDocumentalCertificadoResumenDto;
import com.cona.capacitacion.model.Certificado;
import com.cona.capacitacion.model.TbCargaCertificacion;
import com.cona.capacitacion.repository.ICargaCertificacionRepository;
import com.cona.capacitacion.repository.ICertificadoRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Workbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

@Service
@RequiredArgsConstructor
public class GestionDocumentalCertificadoService {

    @PersistenceContext
    private EntityManager em;

    private final ICertificadoRepository certificadoRepo;
    private final ICargaCertificacionRepository cargaRepo;

    @Value("${app.files.certificados-dir}")
    private String certBaseDir;

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    // -------------------------------------------------------------------------
    // RESUMEN
    // -------------------------------------------------------------------------

    public GestionDocumentalCertificadoResumenDto obtenerResumen(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String tieneCertificado, String estadoAcademico, String busqueda,
            String fechaDesde, String fechaHasta) {

        List<GestionDocumentalCertificadoListadoDto> todos = ejecutarListado(
                idCampania, idCurso, idGrupo, tieneCertificado, estadoAcademico,
                busqueda, fechaDesde, fechaHasta);

        long conCert = todos.stream().filter(d -> "CARGADO".equals(d.getEstadoCertificado())).count();
        long sinCert = todos.size() - conCert;

        long totalAprobadas = todos.stream()
                .filter(d -> "APROBADO".equalsIgnoreCase(d.getEstadoAcademico()))
                .count();

        long conCertAprobadas = todos.stream()
                .filter(d -> "APROBADO".equalsIgnoreCase(d.getEstadoAcademico()))
                .filter(d -> "CARGADO".equals(d.getEstadoCertificado()))
                .count();

        GestionDocumentalCertificadoResumenDto r = new GestionDocumentalCertificadoResumenDto();
        r.setTotalMatriculas(todos.size());
        r.setTotalMatriculasAprobadas(totalAprobadas);
        r.setConCertificado(conCert);
        r.setSinCertificado(sinCert);
        r.setPorcentajeAvance(totalAprobadas == 0 ? 0.0 : Math.round((conCertAprobadas * 100.0 / totalAprobadas) * 10.0) / 10.0);

        return r;
    }

    // -------------------------------------------------------------------------
    // LISTADO PAGINADO
    // -------------------------------------------------------------------------

    public Map<String, Object> obtenerListadoPaginado(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String tieneCertificado, String estadoAcademico, String busqueda,
            String fechaDesde, String fechaHasta,
            int page, int size) {

        List<GestionDocumentalCertificadoListadoDto> todos = ejecutarListado(
                idCampania, idCurso, idGrupo, tieneCertificado, estadoAcademico,
                busqueda, fechaDesde, fechaHasta);

        int total = todos.size();
        int offset = page * size;
        List<GestionDocumentalCertificadoListadoDto> pagina =
                todos.subList(Math.min(offset, total), Math.min(offset + size, total));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", pagina);
        result.put("totalElements", total);
        result.put("totalPages", size == 0 ? 0 : (int) Math.ceil((double) total / size));
        result.put("page", page);
        result.put("size", size);
        return result;
    }

    // -------------------------------------------------------------------------
    // DETALLE POR MATRICULA
    // -------------------------------------------------------------------------

    public GestionDocumentalCertificadoDetalleDto obtenerDetalle(Integer idMatricula) {
        // Base data via query
        String sql = """
                SELECT
                    m.id_matricula,
                    p.dni,
                    CONCAT(p.apellidos, ' ', p.nombres),
                    CONCAT(c.codigo_campania,' ',c.anio),
                    cu.nombre_curso,
                    COALESCE(g.codigo_grupo,''),
                    s.estado_academico
                FROM tb_matricula m
                INNER JOIN tb_registro r ON r.id_registro = m.id_registro
                INNER JOIN tb_usuario u ON u.id_usuario = m.id_usuario
                INNER JOIN tb_persona p ON p.id_persona = u.id_persona
                INNER JOIN tb_curso_campania cc ON cc.id_curso_campania = m.id_curso_campania
                INNER JOIN tb_campania c ON c.id_campania = cc.id_campania
                INNER JOIN tb_curso cu ON cu.id_curso = cc.id_curso
                LEFT JOIN tb_grupo g ON g.id_grupo = r.id_grupo
                LEFT JOIN tb_seguimiento s ON s.id_registro = r.id_registro
                WHERE m.id_matricula = :idMat
                """;
        Query q = em.createNativeQuery(sql);
        q.setParameter("idMat", idMatricula);
        List<Object[]> rows = q.getResultList();
        if (rows.isEmpty()) return null;

        Object[] row = rows.get(0);
        GestionDocumentalCertificadoDetalleDto dto = new GestionDocumentalCertificadoDetalleDto();
        dto.setIdMatricula(idMatricula);
        dto.setDni(str(row[1]));
        dto.setNombreCompleto(str(row[2]));
        dto.setCampania(str(row[3]));
        dto.setCurso(str(row[4]));
        dto.setGrupo(str(row[5]));
        dto.setEstadoAcademico(normalizarEstadoAcademico(str(row[6])));

        Path baseDir = Paths.get(certBaseDir).toAbsolutePath().normalize();

        // Certificado ACTIVO
        Optional<Certificado> certOpt = certificadoRepo
                .findFirstByIdMatriculaAndEstadoOrderByIdCertificadoDesc(idMatricula, Certificado.EstadoCertificado.ACTIVO);

        if (certOpt.isPresent()) {
            Certificado cert = certOpt.get();
            dto.setIdCertificado(cert.getIdCertificado());
            dto.setOrigenCertificado("CERTIFICADO");
            dto.setFuente("TRAZADO");
            dto.setArchivo(cert.getArchivo());
            dto.setFechaCarga(cert.getFechaCarga() != null ? cert.getFechaCarga().format(FMT) : "");
            dto.setUsuarioCarga(cert.getUsuarioCarga());
            dto.setEstadoCertificado("CARGADO");
            dto.setArchivoDisponible(archivoExiste(baseDir, cert.getRutaRelativa()));
            return dto;
        }

        // Histórico (el más reciente OK para esta matrícula)
        List<TbCargaCertificacion> historicos = cargaRepo
                .findByDniAndEstadoOrderByFechaCargaDesc(dto.getDni(), TbCargaCertificacion.EstadoCarga.OK);

        Optional<TbCargaCertificacion> histOpt = historicos.stream()
                .filter(a -> a.getIdMatricula() != null && a.getIdMatricula().equals(idMatricula))
                .findFirst();

        if (histOpt.isPresent()) {
            TbCargaCertificacion hist = histOpt.get();
            dto.setIdCertificado(hist.getId());
            dto.setOrigenCertificado("AUDITORIA");
            dto.setFuente("HISTORICO");
            dto.setArchivo(hist.getArchivo());
            dto.setFechaCarga(hist.getFechaCarga() != null ? hist.getFechaCarga().format(FMT) : "");
            dto.setUsuarioCarga(hist.getUsuarioCarga());
            dto.setEstadoCertificado("CARGADO");
            dto.setArchivoDisponible(archivoExiste(baseDir, hist.getRutaRelativa()));
            return dto;
        }

        dto.setEstadoCertificado("SIN_CERTIFICADO");
        dto.setArchivoDisponible(false);
        return dto;
    }

    
    
    public byte[] exportarExcelCertificados(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String tieneCertificado, String estadoAcademico, String busqueda,
            String fechaDesde, String fechaHasta) {

        List<GestionDocumentalCertificadoListadoDto> todos = ejecutarListado(
                idCampania, idCurso, idGrupo,
                tieneCertificado, estadoAcademico, busqueda, fechaDesde, fechaHasta);

        try (Workbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = wb.createSheet("Certificados");

            CellStyle headerStyle = crearHeaderStyle(wb);

            String[] headers = {
                    "DNI",
                    "Trabajador",
                    "Campaña",
                    "Curso",
                    "Grupo",
                    "Estado académico",
                    "Certificado",
                    "Fecha carga"
            };

            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (GestionDocumentalCertificadoListadoDto dto : todos) {
                Row row = sheet.createRow(rowIdx++);

                row.createCell(0).setCellValue(nvl(dto.getDni()));
                row.createCell(1).setCellValue(nvl(dto.getNombreCompleto()));
                row.createCell(2).setCellValue(nvl(dto.getCampania()));
                row.createCell(3).setCellValue(nvl(dto.getCurso()));
                row.createCell(4).setCellValue(nvl(dto.getGrupo()));
                row.createCell(5).setCellValue(nvl(dto.getEstadoAcademico()));
                row.createCell(6).setCellValue(nvl(dto.getEstadoCertificado()));
                row.createCell(7).setCellValue(nvl(dto.getFechaCarga()));
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("No se pudo generar el Excel de certificados", e);
        }
    }
    
    // -------------------------------------------------------------------------
    // QUERY CORE
    // -------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private List<GestionDocumentalCertificadoListadoDto> ejecutarListado(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String tieneCertificado, String estadoAcademico, String busqueda,
            String fechaDesde, String fechaHasta) {

        Map<String, Object> params = new HashMap<>();

        /*
         * Query base: una fila por matrícula.
         * Se join con tb_certificado (ACTIVO) y con la mejor auditoría histórica
         * (usando ROW_NUMBER para tomar la más reciente por matrícula).
         * Prioridad: ACTIVO > HISTÓRICO.
         */
        StringBuilder sql = new StringBuilder("""
                SELECT
                    m.id_matricula,
                    p.dni,
                    CONCAT(p.apellidos,' ',p.nombres) AS nombre_completo,
                    CONCAT(c.codigo_campania,' ',c.anio) AS campania,
                    cu.nombre_curso,
                    COALESCE(g.codigo_grupo,'') AS grupo,
                    s.estado_academico,
                    cert.id_certificado,
                    cert.archivo AS cert_archivo,
                    cert.ruta_relativa AS cert_ruta,
                    cert.fecha_carga AS cert_fecha,
                    cert.usuario_carga AS cert_usuario,
                    audt.id AS audt_id,
                    audt.archivo AS audt_archivo,
                    audt.ruta_relativa AS audt_ruta,
                    audt.fecha_carga AS audt_fecha,
                    audt.usuario_carga AS audt_usuario
                FROM tb_matricula m
                INNER JOIN tb_registro r ON r.id_registro = m.id_registro
                INNER JOIN tb_usuario u ON u.id_usuario = m.id_usuario
                INNER JOIN tb_persona p ON p.id_persona = u.id_persona
                INNER JOIN tb_curso_campania cc ON cc.id_curso_campania = m.id_curso_campania
                INNER JOIN tb_campania c ON c.id_campania = cc.id_campania
                INNER JOIN tb_curso cu ON cu.id_curso = cc.id_curso
                LEFT JOIN tb_grupo g ON g.id_grupo = r.id_grupo
                LEFT JOIN tb_seguimiento s ON s.id_registro = r.id_registro
                LEFT JOIN tb_certificado cert
                    ON cert.id_matricula = m.id_matricula AND cert.estado = 'ACTIVO'
                LEFT JOIN (
                    SELECT id_matricula, id, archivo, ruta_relativa, fecha_carga, usuario_carga
                    FROM (
                        SELECT id_matricula, id, archivo, ruta_relativa, fecha_carga, usuario_carga,
                               ROW_NUMBER() OVER (PARTITION BY id_matricula ORDER BY fecha_carga DESC, id DESC) AS rn
                        FROM tb_carga_certificacion
                        WHERE estado = 'OK'
                    ) ranked
                    WHERE rn = 1
                ) audt ON audt.id_matricula = m.id_matricula
                WHERE 1=1
                """);

        if (idCampania != null) {
            sql.append("AND c.id_campania = :idCampania ");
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
        
        if (hasValue(busqueda)) {
            String like = "%" + busqueda.trim() + "%";
            sql.append("AND (p.dni LIKE :busq OR p.nombres LIKE :busq OR p.apellidos LIKE :busq OR CONCAT(p.nombres,' ',p.apellidos) LIKE :busq) ");
            params.put("busq", like);
        }

        if (hasValue(busqueda)) {
            String like = "%" + busqueda.trim() + "%";
            sql.append("""
                AND (
                    p.dni LIKE :busq
                    OR p.nombres LIKE :busq
                    OR p.apellidos LIKE :busq
                    OR CONCAT(p.nombres,' ',p.apellidos) LIKE :busq
                    OR CONCAT(p.apellidos,' ',p.nombres) LIKE :busq
                )
            """);
            params.put("busq", like);
        }
        
        // Filtro fecha (sobre certificado activo o auditoría)
        if (hasValue(fechaDesde)) {
            sql.append("AND (cert.fecha_carga >= :fechaDesde OR audt.fecha_carga >= :fechaDesde) ");
            params.put("fechaDesde", fechaDesde);
        }
        if (hasValue(fechaHasta)) {
            sql.append("AND (cert.fecha_carga <= :fechaHasta OR audt.fecha_carga <= :fechaHasta) ");
            params.put("fechaHasta", fechaHasta + " 23:59:59");
        }

        sql.append("ORDER BY c.anio DESC, c.codigo_campania ASC, p.apellidos ASC, p.nombres ASC ");

        Query query = em.createNativeQuery(sql.toString());
        params.forEach(query::setParameter);

        List<Object[]> rows = query.getResultList();
        Path baseDir = Paths.get(certBaseDir).toAbsolutePath().normalize();

        List<GestionDocumentalCertificadoListadoDto> result = new ArrayList<>();
        for (Object[] row : rows) {
            GestionDocumentalCertificadoListadoDto dto = mapRowToCertDto(row, baseDir);

            if (hasValue(estadoAcademico)) {
                String norm = normalizarEstadoAcademico(dto.getEstadoAcademico());
                if (!estadoAcademico.equalsIgnoreCase(norm)) continue;
            }
            
            // Filtro tieneCertificado
            if (hasValue(tieneCertificado)) {
                boolean tiene = "CARGADO".equals(dto.getEstadoCertificado());
                if ("SI".equalsIgnoreCase(tieneCertificado) && !tiene) continue;
                if ("NO".equalsIgnoreCase(tieneCertificado) && tiene) continue;
            }

            result.add(dto);
        }
        return result;
    }

    private GestionDocumentalCertificadoListadoDto mapRowToCertDto(Object[] row, Path baseDir) {
        GestionDocumentalCertificadoListadoDto dto = new GestionDocumentalCertificadoListadoDto();
        dto.setIdMatricula(toInt(row[0]));
        dto.setDni(str(row[1]));
        dto.setNombreCompleto(str(row[2]));
        dto.setCampania(str(row[3]));
        dto.setCurso(str(row[4]));
        dto.setGrupo(str(row[5]));
        dto.setEstadoAcademico(normalizarEstadoAcademico(str(row[6])));

        Integer idCert = toInt(row[7]);
        String certRuta = str(row[9]);
        Object certFecha = row[10];

        Integer audtId = toInt(row[12]);
        String audtRuta = str(row[14]);
        Object audtFecha = row[15];

        if (idCert != null) {
            dto.setIdCertificado(idCert);
            dto.setOrigenCertificado("CERTIFICADO");
            dto.setFuente("TRAZADO");
            dto.setFechaCarga(formatDate(certFecha));
            dto.setEstadoCertificado("CARGADO");
            dto.setArchivoDisponible(archivoExiste(baseDir, certRuta));
        } else if (audtId != null) {
            dto.setIdCertificado(audtId);
            dto.setOrigenCertificado("AUDITORIA");
            dto.setFuente("HISTORICO");
            dto.setFechaCarga(formatDate(audtFecha));
            dto.setEstadoCertificado("CARGADO");
            dto.setArchivoDisponible(archivoExiste(baseDir, audtRuta));
        } else {
            dto.setEstadoCertificado("SIN_CERTIFICADO");
            dto.setArchivoDisponible(false);
        }

        return dto;
    }

    // -------------------------------------------------------------------------
    // DESCARGA/VISTA CERTIFICADO (para admin)
    // -------------------------------------------------------------------------

    public Path resolverArchivoCertificado(String origen, Integer id) {
        Path baseDir = Paths.get(certBaseDir).toAbsolutePath().normalize();
        String rutaRelativa;

        if ("CERTIFICADO".equalsIgnoreCase(origen)) {
            Certificado cert = certificadoRepo.findById(id).orElse(null);
            if (cert == null || cert.getEstado() != Certificado.EstadoCertificado.ACTIVO) return null;
            rutaRelativa = cert.getRutaRelativa();
        } else if ("AUDITORIA".equalsIgnoreCase(origen)) {
            TbCargaCertificacion audt = cargaRepo.findById(id).orElse(null);
            if (audt == null || audt.getEstado() != TbCargaCertificacion.EstadoCarga.OK) return null;
            // Blindaje: si ya tiene ACTIVO, no servir el histórico
            if (audt.getIdMatricula() != null) {
                Optional<Certificado> activo = certificadoRepo
                        .findFirstByIdMatriculaAndEstadoOrderByIdCertificadoDesc(
                                audt.getIdMatricula(), Certificado.EstadoCertificado.ACTIVO);
                if (activo.isPresent()) return null;
            }
            rutaRelativa = audt.getRutaRelativa();
        } else {
            return null;
        }

        if (rutaRelativa == null || rutaRelativa.isBlank()) return null;
        Path filePath = baseDir.resolve(rutaRelativa).normalize();
        if (!filePath.startsWith(baseDir)) return null;
        if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) return null;
        return filePath;
    }

    // -------------------------------------------------------------------------
    // HELPERS
    // -------------------------------------------------------------------------

    private boolean archivoExiste(Path baseDir, String ruta) {
        if (ruta == null || ruta.isBlank()) return false;
        try {
            Path p = baseDir.resolve(ruta).normalize();
            return p.startsWith(baseDir) && Files.exists(p) && Files.isRegularFile(p);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean hasValue(String s) {
        return s != null && !s.isBlank();
    }

    private String str(Object o) {
        return o != null ? String.valueOf(o) : "";
    }

    private Integer toInt(Object o) {
        if (o == null) return null;
        if (o instanceof Number n) return n.intValue();
        try { return Integer.parseInt(String.valueOf(o)); } catch (Exception e) { return null; }
    }

    private String formatDate(Object o) {
        if (o == null) return null;
        try {
            if (o instanceof LocalDateTime ldt) return ldt.format(FMT);
            if (o instanceof java.sql.Timestamp ts) return ts.toLocalDateTime().format(FMT);
            return String.valueOf(o);
        } catch (Exception e) {
            return String.valueOf(o);
        }
    }
    
    private String normalizarEstadoAcademico(String estado) {
        String s = str(estado).trim().toUpperCase();
        if ("APROBADO".equals(s)) return "APROBADO";
        if ("DESAPROBADO".equals(s)) return "DESAPROBADO";
        return "INDETERMINADO";
    }
    
    private CellStyle crearHeaderStyle(Workbook wb) {
        Font font = wb.createFont();
        font.setBold(true);

        CellStyle style = wb.createCellStyle();
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        return style;
    }

    private String nvl(String value) {
        return value == null ? "" : value;
    }
}
