package com.cona.capacitacion.service.gestiondocumental;

import com.cona.capacitacion.dto.gestiondocumental.GestionDocumentalDocumentoDetalleDto;
import com.cona.capacitacion.dto.gestiondocumental.GestionDocumentalDocumentoHistorialItemDto;
import com.cona.capacitacion.dto.gestiondocumental.GestionDocumentalDocumentoListadoDto;
import com.cona.capacitacion.dto.gestiondocumental.GestionDocumentalDocumentoResumenDto;
import com.cona.capacitacion.model.Documento;
import com.cona.capacitacion.repository.IDocumentoRepository;
import com.cona.capacitacion.service.DocumentoService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Workbook;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import java.io.ByteArrayOutputStream;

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
public class GestionDocumentalDocumentoService {

    @PersistenceContext
    private EntityManager em;

    private final IDocumentoRepository documentoRepo;
    private final DocumentoService documentoService;

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    // -------------------------------------------------------------------------
    // RESUMEN
    // -------------------------------------------------------------------------

    public GestionDocumentalDocumentoResumenDto obtenerResumen(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String estadoRegistro, String estadoDocumental,
            String busqueda, String telefono,
            String fechaDesde, String fechaHasta, String tipoFaltante) {

        List<GestionDocumentalDocumentoListadoDto> todos = ejecutarListado(
                idCampania, idCurso, idGrupo, estadoRegistro, estadoDocumental,
                busqueda, telefono, fechaDesde, fechaHasta, tipoFaltante,
                0, Integer.MAX_VALUE);

        GestionDocumentalDocumentoResumenDto r = new GestionDocumentalDocumentoResumenDto();
        r.setTotalPersonas(todos.size());

        long completos = todos.stream().filter(d -> "COMPLETO".equals(d.getEstadoDocumental())).count();
        long dniParcial = todos.stream().filter(d -> "DNI_PARCIAL".equals(d.getEstadoDocumental())).count();
        long sinDoc = todos.stream().filter(d -> "SIN_DOCUMENTOS".equals(d.getEstadoDocumental())).count();
        long incompletos = todos.size() - completos;
        long conDni = todos.stream().filter(d -> "COMPLETO".equals(d.getEstadoDni())).count();
        long conBoleta = todos.stream().filter(GestionDocumentalDocumentoListadoDto::isTieneBoleta).count();
        long conCarnet = todos.stream().filter(GestionDocumentalDocumentoListadoDto::isTieneCarnet).count();

        r.setCompletos(completos);
        r.setIncompletos(incompletos);
        r.setDniParcial(dniParcial);
        r.setSinDocumentos(sinDoc);
        r.setConDniCompleto(conDni);
        r.setConBoleta(conBoleta);
        r.setConCarnet(conCarnet);
        r.setPorcentajeCompletitud(todos.isEmpty() ? 0.0
                : Math.round((completos * 100.0 / todos.size()) * 10.0) / 10.0);

        return r;
    }

    // -------------------------------------------------------------------------
    // LISTADO PAGINADO
    // -------------------------------------------------------------------------

    public Map<String, Object> obtenerListadoPaginado(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String estadoRegistro, String estadoDocumental,
            String busqueda, String telefono,
            String fechaDesde, String fechaHasta, String tipoFaltante,
            int page, int size) {

        List<GestionDocumentalDocumentoListadoDto> todos = ejecutarListado(
                idCampania, idCurso, idGrupo, estadoRegistro, estadoDocumental,
                busqueda, telefono, fechaDesde, fechaHasta, tipoFaltante,
                0, Integer.MAX_VALUE);

        int total = todos.size();
        int offset = page * size;
        List<GestionDocumentalDocumentoListadoDto> pagina =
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
    // DETALLE POR PERSONA
    // -------------------------------------------------------------------------

    public GestionDocumentalDocumentoDetalleDto obtenerDetalle(Integer idPersona) {
        // Cargar todos los documentos no eliminados
        List<Documento> docs = documentoRepo.findByPersona_IdPersona(idPersona).stream()
                .filter(d -> !"ELIMINADO".equalsIgnoreCase(d.getEstadoRevision()))
                .toList();

        GestionDocumentalDocumentoDetalleDto dto = new GestionDocumentalDocumentoDetalleDto();
        dto.setIdPersona(idPersona);

        // Buscar datos persona via primer documento o con query
        String[] personaData = cargarDatosPersona(idPersona);
        dto.setDni(personaData[0]);
        dto.setNombres(personaData[1]);
        dto.setApellidos(personaData[2]);
        dto.setTelefono(personaData[3]);

        // Historial por tipo
        dto.setHistorialBoletas(filtrarHistorial(docs, 1));
        dto.setHistorialCarnets(filtrarHistorial(docs, 2));
        dto.setHistorialDni(filtrarHistorial(docs, 4));
        dto.setHistorialDniFrontal(filtrarHistorial(docs, 6));
        dto.setHistorialDniTrasero(filtrarHistorial(docs, 7));

        // Estado calculado
        boolean tieneBoleta = docs.stream().anyMatch(d ->
                d.getTipoDocumento() != null && d.getTipoDocumento().getIdTipoDocumento() == 1
                && esEstadoValido(d.getEstadoRevision()));
        boolean tieneCarnet = docs.stream().anyMatch(d ->
                d.getTipoDocumento() != null && d.getTipoDocumento().getIdTipoDocumento() == 2
                && esEstadoValido(d.getEstadoRevision()));
        boolean tieneDni4 = docs.stream().anyMatch(d ->
                d.getTipoDocumento() != null && d.getTipoDocumento().getIdTipoDocumento() == 4
                && esEstadoValido(d.getEstadoRevision()));
        boolean tieneDni6 = docs.stream().anyMatch(d ->
                d.getTipoDocumento() != null && d.getTipoDocumento().getIdTipoDocumento() == 6
                && esEstadoValido(d.getEstadoRevision()));
        boolean tieneDni7 = docs.stream().anyMatch(d ->
                d.getTipoDocumento() != null && d.getTipoDocumento().getIdTipoDocumento() == 7
                && esEstadoValido(d.getEstadoRevision()));

        boolean dniCompleto = tieneDni4 || (tieneDni6 && tieneDni7);
        boolean dniParcial = !dniCompleto && (tieneDni4 || tieneDni6 || tieneDni7);

        dto.setTieneBoleta(tieneBoleta);
        dto.setTieneCarnet(tieneCarnet);
        dto.setEstadoDni(dniCompleto ? "COMPLETO" : dniParcial ? "PARCIAL" : "FALTANTE");
        dto.setEstadoDocumental(calcularEstadoDocumental(tieneBoleta, tieneCarnet, dniCompleto, dniParcial,
                !tieneBoleta && !tieneCarnet && !tieneDni4 && !tieneDni6 && !tieneDni7));

        return dto;
    }

    
    
    
    public byte[] exportarExcelDocumentos(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String estadoRegistro, String estadoDocumental,
            String busqueda, String telefono,
            String fechaDesde, String fechaHasta, String tipoFaltante) {

        List<GestionDocumentalDocumentoListadoDto> todos = ejecutarListado(
                idCampania, idCurso, idGrupo,
                estadoRegistro, estadoDocumental,
                busqueda, telefono, fechaDesde, fechaHasta, tipoFaltante,
                0, Integer.MAX_VALUE);

        try (Workbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = wb.createSheet("Documentos");

            CellStyle headerStyle = crearHeaderStyle(wb);

            String[] headers = {
                    "DNI",
                    "Trabajador",
                    "Teléfono",
                    "Boleta",
                    "Carnet CONA",
                    "DNI",
                    "Estado documental",
                    "Últ. carga"
            };

            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (GestionDocumentalDocumentoListadoDto dto : todos) {
                Row row = sheet.createRow(rowIdx++);

                row.createCell(0).setCellValue(nvl(dto.getDni()));
                row.createCell(1).setCellValue(nvl(dto.getNombreCompleto()));
                row.createCell(2).setCellValue(nvl(dto.getTelefono()));
                row.createCell(3).setCellValue(dto.isTieneBoleta() ? "APROBADO" : "NO TIENE");
                row.createCell(4).setCellValue(dto.isTieneCarnet() ? "APROBADO" : "NO TIENE");
                row.createCell(5).setCellValue(nvl(dto.getEstadoDni()));
                row.createCell(6).setCellValue(nvl(dto.getEstadoDocumental()));
                row.createCell(7).setCellValue(nvl(dto.getFechaUltimaCarga()));
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("No se pudo generar el Excel de documentos", e);
        }
    }
    
    
    // -------------------------------------------------------------------------
    // QUERY CORE
    // -------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private List<GestionDocumentalDocumentoListadoDto> ejecutarListado(
            Integer idCampania, Integer idCurso, Integer idGrupo,
            String estadoRegistro, String estadoDocumental,
            String busqueda, String telefono,
            String fechaDesde, String fechaHasta, String tipoFaltante,
            int offset, int limit) {

        boolean necesitaRegistro = idCampania != null || idCurso != null
                || idGrupo != null || hasValue(estadoRegistro);

        StringBuilder sql = new StringBuilder();
        Map<String, Object> params = new HashMap<>();

        sql.append("""
                SELECT
                    p.id_persona,
                    p.dni,
                    p.nombres,
                    p.apellidos,
                    p.telefono,
                    MAX(CASE WHEN d.id_tipo_documento = 1 AND d.estado_revision IN ('APROBADO', 'SUBIDO') THEN 1 ELSE 0 END) AS tiene_boleta,
                    MAX(CASE WHEN d.id_tipo_documento = 2 AND d.estado_revision IN ('APROBADO', 'SUBIDO') THEN 1 ELSE 0 END) AS tiene_carnet,
                    MAX(CASE WHEN d.id_tipo_documento = 4 AND d.estado_revision IN ('APROBADO', 'SUBIDO') THEN 1 ELSE 0 END) AS tiene_dni4,
                    MAX(CASE WHEN d.id_tipo_documento = 6 AND d.estado_revision IN ('APROBADO', 'SUBIDO') THEN 1 ELSE 0 END) AS tiene_dni6,
                    MAX(CASE WHEN d.id_tipo_documento = 7 AND d.estado_revision IN ('APROBADO', 'SUBIDO') THEN 1 ELSE 0 END) AS tiene_dni7,
                    MAX(CASE WHEN d.estado_revision != 'ELIMINADO' THEN d.date_create ELSE NULL END) AS fecha_ultima_carga
                """);

        if (necesitaRegistro) {
            sql.append(", r.estado AS estado_registro, c.codigo_campania, c.anio, cu.nombre_curso, g.codigo_grupo ");
        }

        sql.append("""
                FROM tb_persona p
                INNER JOIN tb_usuario u ON u.id_persona = p.id_persona
                LEFT JOIN tb_documento d ON d.id_persona = p.id_persona AND d.estado_revision != 'ELIMINADO'
                """);

        if (necesitaRegistro) {
            sql.append("INNER JOIN tb_registro r ON r.id_usuario = u.id_usuario ");
            sql.append("INNER JOIN tb_campania c ON c.id_campania = r.id_campania ");
            sql.append("INNER JOIN tb_curso_campania cc ON cc.id_curso_campania = r.id_curso_campania ");
            sql.append("INNER JOIN tb_curso cu ON cu.id_curso = cc.id_curso ");
            sql.append("LEFT JOIN tb_grupo g ON g.id_grupo = r.id_grupo ");
        }

        sql.append("WHERE 1=1 ");

        // Filtros sobre registro/contexto
        if (idCampania != null) {
            sql.append("AND r.id_campania = :idCampania ");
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
        if (hasValue(estadoRegistro)) {
            sql.append("AND r.estado = :estadoRegistro ");
            params.put("estadoRegistro", estadoRegistro);
        }

        // Búsqueda por texto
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

        if (hasValue(telefono)) {
            sql.append("AND p.telefono LIKE :telefono ");
            params.put("telefono", "%" + telefono.trim() + "%");
        }

        // Filtro fecha de carga documental
        if (hasValue(fechaDesde)) {
            sql.append("AND d.date_create >= :fechaDesde ");
            params.put("fechaDesde", fechaDesde);
        }
        if (hasValue(fechaHasta)) {
            sql.append("AND d.date_create <= :fechaHasta ");
            params.put("fechaHasta", fechaHasta + " 23:59:59");
        }

        if (necesitaRegistro) {
            sql.append("GROUP BY p.id_persona, p.dni, p.nombres, p.apellidos, p.telefono, r.estado, c.codigo_campania, c.anio, cu.nombre_curso, g.codigo_grupo ");
        } else {
            sql.append("GROUP BY p.id_persona, p.dni, p.nombres, p.apellidos, p.telefono ");
        }

        sql.append("ORDER BY p.apellidos ASC, p.nombres ASC ");

        Query query = em.createNativeQuery(sql.toString());
        params.forEach(query::setParameter);

        List<Object[]> rows = query.getResultList();

        // Mapear a DTOs y calcular estado documental
        List<GestionDocumentalDocumentoListadoDto> result = new ArrayList<>();
        for (Object[] row : rows) {
            GestionDocumentalDocumentoListadoDto dto = mapRowToDocumentoDto(row, necesitaRegistro);

            // Filtro tipo faltante (post-proceso)
            if (!pasaFiltroTipoFaltante(dto, tipoFaltante)) continue;

            // Filtro estado documental (post-proceso)
            if (hasValue(estadoDocumental) && !estadoDocumental.equals(dto.getEstadoDocumental())) continue;

            result.add(dto);
        }

        // Paginación en memoria
        if (limit == Integer.MAX_VALUE) return result;
        int from = Math.min(offset, result.size());
        int to = Math.min(offset + limit, result.size());
        return result.subList(from, to);
    }

    private GestionDocumentalDocumentoListadoDto mapRowToDocumentoDto(Object[] row, boolean conContexto) {
        GestionDocumentalDocumentoListadoDto dto = new GestionDocumentalDocumentoListadoDto();
        dto.setIdPersona(toInt(row[0]));
        dto.setDni(str(row[1]));
        dto.setNombres(str(row[2]));
        dto.setApellidos(str(row[3]));
        dto.setNombreCompleto((str(row[3]) + " " + str(row[2])).trim());
        dto.setTelefono(str(row[4]));

        boolean tieneBoleta = toBool(row[5]);
        boolean tieneCarnet = toBool(row[6]);
        boolean tieneDni4 = toBool(row[7]);
        boolean tieneDni6 = toBool(row[8]);
        boolean tieneDni7 = toBool(row[9]);

        String fechaUltima = row[10] != null ? formatDate(row[10]) : null;

        boolean dniCompleto = tieneDni4 || (tieneDni6 && tieneDni7);
        boolean dniParcial = !dniCompleto && (tieneDni4 || tieneDni6 || tieneDni7);
        boolean sinNada = !tieneBoleta && !tieneCarnet && !tieneDni4 && !tieneDni6 && !tieneDni7;

        dto.setTieneBoleta(tieneBoleta);
        dto.setTieneCarnet(tieneCarnet);
        dto.setEstadoDni(dniCompleto ? "COMPLETO" : dniParcial ? "PARCIAL" : "FALTANTE");
        dto.setEstadoDocumental(calcularEstadoDocumental(tieneBoleta, tieneCarnet, dniCompleto, dniParcial, sinNada));
        dto.setFechaUltimaCarga(fechaUltima);

        if (conContexto && row.length > 11) {
            dto.setEstadoRegistro(str(row[11]));
            String codCamp = str(row[12]);
            Integer anio = toInt(row[13]);
            dto.setCampania(anio != null ? codCamp + " " + anio : codCamp);
            dto.setCurso(str(row[14]));
            dto.setGrupo(str(row[15]));
        }

        return dto;
    }

    private String calcularEstadoDocumental(boolean tieneBoleta, boolean tieneCarnet,
            boolean dniCompleto, boolean dniParcial, boolean sinNada) {
        if (sinNada) return "SIN_DOCUMENTOS";
        if (dniCompleto && (tieneBoleta || tieneCarnet)) return "COMPLETO";
        if (dniParcial && !dniCompleto) return "DNI_PARCIAL";
        return "INCOMPLETO";
    }

    private boolean pasaFiltroTipoFaltante(GestionDocumentalDocumentoListadoDto dto, String tipoFaltante) {
        if (!hasValue(tipoFaltante)) return true;
        return switch (tipoFaltante.toUpperCase()) {
            case "SIN_BOLETA" -> !dto.isTieneBoleta();
            case "SIN_CARNET" -> !dto.isTieneCarnet();
            case "SIN_DNI" -> !"COMPLETO".equals(dto.getEstadoDni());
            case "SIN_DOCUMENTOS" -> "SIN_DOCUMENTOS".equals(dto.getEstadoDocumental());
            default -> true;
        };
    }

    // -------------------------------------------------------------------------
    // HELPERS
    // -------------------------------------------------------------------------

    private String[] cargarDatosPersona(Integer idPersona) {
        Query q = em.createNativeQuery(
                "SELECT p.dni, p.nombres, p.apellidos, p.telefono FROM tb_persona p WHERE p.id_persona = :id");
        q.setParameter("id", idPersona);
        List<Object[]> res = q.getResultList();
        if (res.isEmpty()) return new String[]{"", "", "", ""};
        Object[] r = res.get(0);
        return new String[]{str(r[0]), str(r[1]), str(r[2]), str(r[3])};
    }

    private List<GestionDocumentalDocumentoHistorialItemDto> filtrarHistorial(List<Documento> docs, int idTipo) {
        return docs.stream()
                .filter(d -> d.getTipoDocumento() != null && d.getTipoDocumento().getIdTipoDocumento() == idTipo)
                .sorted((a, b) -> {
                    if (a.getDateCreate() == null && b.getDateCreate() == null) return 0;
                    if (a.getDateCreate() == null) return 1;
                    if (b.getDateCreate() == null) return -1;
                    return b.getDateCreate().compareTo(a.getDateCreate());
                })
                .map(d -> {
                    GestionDocumentalDocumentoHistorialItemDto item = new GestionDocumentalDocumentoHistorialItemDto();
                    item.setIdDocumento(d.getIdDocumento());
                    item.setTipo(d.getTipoDocumento().getDescripcion());
                    // nombre del archivo desde la ruta
                    String path = d.getArchivoPath();
                    item.setNombreArchivo(path != null && path.contains("/") ? path.substring(path.lastIndexOf('/') + 1) : path);
                    item.setEstadoRevision(d.getEstadoRevision());
                    item.setFechaCarga(d.getDateCreate() != null ? d.getDateCreate().format(FMT) : "");
                    // verificar archivo físico
                    try {
                        Path abs = documentoService.resolveFromRelative(d.getArchivoPath());
                        item.setArchivoDisponible(abs != null && Files.exists(abs));
                    } catch (Exception e) {
                        item.setArchivoDisponible(false);
                    }
                    return item;
                })
                .toList();
    }

    private boolean esEstadoValido(String estado) {
        return "APROBADO".equalsIgnoreCase(estado) || "SUBIDO".equalsIgnoreCase(estado);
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

    private boolean toBool(Object o) {
        if (o == null) return false;
        if (o instanceof Number n) return n.intValue() == 1;
        return false;
    }

    private String formatDate(Object o) {
        if (o == null) return null;
        try {
            if (o instanceof LocalDateTime ldt) return ldt.format(FMT);
            // Para Timestamp de JDBC
            if (o instanceof java.sql.Timestamp ts) return ts.toLocalDateTime().format(FMT);
            return String.valueOf(o);
        } catch (Exception e) {
            return String.valueOf(o);
        }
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
