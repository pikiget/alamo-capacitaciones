package com.cona.capacitacion.service.asistencia;

import com.cona.capacitacion.dto.matricula.ImportacionAsistenciaErrorDto;
import com.cona.capacitacion.dto.matricula.ImportacionAsistenciaResumenDto;
import com.cona.capacitacion.service.grupo.GrupoHistoricoCsvService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.input.BOMInputStream;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class MatriculaCsvService {

    private static final int MAX_FILAS = 5000;

    // Alias de cabeceras obligatorias
    private static final Map<String, String> ALIAS_CAMPANIA   = aliasOf("CAMPAÑA", "CAMPANA", "CAMPANIA");
    private static final Map<String, String> ALIAS_ANIO       = aliasOf("ANIO", "AÑO", "ANO", "YEAR");
    private static final Map<String, String> ALIAS_CODIGO     = aliasOf("CODIGO", "CÓDIGO", "CODIGO GRUPO", "CÓDIGO GRUPO");
    private static final Map<String, String> ALIAS_CURSO      = aliasOf("CURSO");
    private static final Map<String, String> ALIAS_GRUPO      = aliasOf("GRUPO");
    private static final Map<String, String> ALIAS_DNI        = aliasOf("DNI");

    private static final Set<String> ESTADOS_VALIDOS = Set.of("A", "F", "T");
    private static final Set<String> CONDICIONES_VALIDAS = Set.of("ASISTIO", "NO RESPONDIO", "SI RESPONDIO", "FALTA");

    private final JdbcTemplate jdbcTemplate;
    private final GrupoHistoricoCsvService grupoHistoricoCsvService;
    
    // -------------------------------------------------------
    // Punto de entrada principal
    // -------------------------------------------------------
    public ImportacionAsistenciaResumenDto importarDesdeCsv(MultipartFile file, Integer idUsuarioAdmin) throws Exception {

        String idCarga = UUID.randomUUID().toString();
        String nombreArchivo = file.getOriginalFilename();

        // Registro inicial en historial
        jdbcTemplate.update("""
            INSERT INTO tb_importacion_asistencia
                (id_carga, nombre_archivo, estado, id_usuario_admin, user_create, fecha_inicio)
            VALUES (?, ?, 'PROCESADO', ?, 'admin', NOW())
            """, idCarga, nombreArchivo, idUsuarioAdmin);

        try {
            return procesarArchivo(file, idCarga, nombreArchivo, idUsuarioAdmin);
        } catch (CabecerasInvalidasException e) {
            jdbcTemplate.update("""
                UPDATE tb_importacion_asistencia
                SET estado = 'RECHAZADO_CABECERAS', fecha_fin = NOW()
                WHERE id_carga = ?
                """, idCarga);
            throw e;
        } catch (Exception e) {
            log.error("[importar-csv] Error general idCarga={}", idCarga, e);
            jdbcTemplate.update("""
                UPDATE tb_importacion_asistencia
                SET estado = 'ERROR_GENERAL', fecha_fin = NOW(),
                    mensaje = ?
                WHERE id_carga = ?
                """, truncar(e.getMessage(), 490), idCarga);
            throw e;
        }
    }

    private ImportacionAsistenciaResumenDto procesarArchivo(
            MultipartFile file, String idCarga, String nombreArchivo, Integer idUsuarioAdmin) throws Exception {

        // Leer bytes para detectar separador
        byte[] bytes = file.getBytes();
        char separador = detectarSeparador(bytes);

        // Truncar temporales
        jdbcTemplate.execute("TRUNCATE TABLE temp_matricula_csv");
        jdbcTemplate.execute("TRUNCATE TABLE temp_matricula_error");

        List<ImportacionAsistenciaErrorDto> erroresJava = new ArrayList<>();

        try (
            BOMInputStream bomIs = BOMInputStream.builder()
                    .setInputStream(file.getInputStream()).get();
            Reader reader = new InputStreamReader(bomIs, StandardCharsets.UTF_8);
            CSVParser parser = CSVFormat.DEFAULT.builder()
                    .setDelimiter(separador)
                    .setHeader()
                    .setSkipHeaderRecord(true)
                    .setIgnoreSurroundingSpaces(true)
                    .setTrim(true)
                    .build()
                    .parse(reader)
        ) {
            Map<String, String> headerMap = construirMapaHeaders(parser);

            // Validar cabeceras obligatorias
            List<String> faltantes = validarCabeceras(headerMap);
            if (!faltantes.isEmpty()) {
                List<String> detectadas = new ArrayList<>(headerMap.keySet());
                throw new CabecerasInvalidasException(faltantes, detectadas);
            }

            // Leer todas las filas para poder detectar duplicados
            List<CSVRecord> registros = parser.getRecords();

            if (registros.isEmpty()) {
                finalizarConError(idCarga, "CSV_SIN_FILAS", "El archivo no contiene filas de datos.");
                return resumenVacio(idCarga, nombreArchivo, "CSV_SIN_FILAS");
            }

            if (registros.size() > MAX_FILAS) {
                finalizarConError(idCarga,
                        "CSV_SUPERA_LIMITE_FILAS",
                        "El archivo supera el límite de " + MAX_FILAS + " filas. Contiene: " + registros.size());
                throw new LimiteSuperadoException(registros.size(), MAX_FILAS);
            }

            // Detectar duplicados (DNI+CURSO+CAMPAÑA+AÑO)
            Map<String, List<Integer>> claveAFilas = new LinkedHashMap<>();
            for (int i = 0; i < registros.size(); i++) {
                CSVRecord r = registros.get(i);
                String clave = buildClaveDuplicado(r, headerMap);
                claveAFilas.computeIfAbsent(clave, k -> new ArrayList<>()).add(i + 1);
            }
            Set<Integer> filasDuplicadas = new HashSet<>();
            for (Map.Entry<String, List<Integer>> entry : claveAFilas.entrySet()) {
                if (entry.getValue().size() > 1) {
                    filasDuplicadas.addAll(entry.getValue());
                }
            }

            // Procesar filas
            List<Object[]> batchCsv    = new ArrayList<>();
            List<Object[]> batchErrors = new ArrayList<>();

            int nroFila = 0;
            for (CSVRecord r : registros) {
                nroFila++;

                String campania  = get(r, headerMap, "CAMPANA");
                String anioStr   = get(r, headerMap, "ANIO");
                String codigo    = get(r, headerMap, "CODIGO");
                String curso     = get(r, headerMap, "CURSO");
                String grupo     = get(r, headerMap, "GRUPO");
                String dniRaw    = get(r, headerMap, "DNI");

                // --- Duplicado ---
                if (filasDuplicadas.contains(nroFila)) {
                    batchErrors.add(errorRow(idCarga, nroFila, dniRaw, campania, parseAnioSafe(anioStr),
                            curso, grupo, "ERROR", "DUPLICADO_EN_CSV",
                            "El alumno aparece más de una vez para el mismo curso, campaña y año.",
                            "DNI", dniRaw));
                }

                // --- Validación DNI ---
                DniResultado dniRes = validarDni(dniRaw);
                if (dniRes.error != null) {
                    batchErrors.add(errorRow(idCarga, nroFila, dniRaw, campania, parseAnioSafe(anioStr),
                            curso, grupo, "ERROR", dniRes.error,
                            mensajeDni(dniRes.error, dniRaw), "DNI", dniRaw));
                } else if (dniRes.warning != null) {
                    batchErrors.add(errorRow(idCarga, nroFila, dniRes.dniNormalizado, campania, parseAnioSafe(anioStr),
                            curso, grupo, "WARNING", dniRes.warning,
                            "El DNI fue completado con ceros a la izquierda: " + dniRaw + " → " + dniRes.dniNormalizado,
                            "DNI", dniRaw));
                }

                // --- Validación CAMPAÑA ---
                if (campania == null || campania.isBlank()) {
                    batchErrors.add(errorRow(idCarga, nroFila, dniRes.dniNormalizado, campania, parseAnioSafe(anioStr),
                            curso, grupo, "ERROR", "CAMPANIA_VACIA",
                            "La columna CAMPAÑA está vacía.", "CAMPANIA", campania));
                }

                // --- Validación AÑO ---
                Integer anio = null;
                if (anioStr == null || anioStr.isBlank()) {
                    batchErrors.add(errorRow(idCarga, nroFila, dniRes.dniNormalizado, campania, null,
                            curso, grupo, "ERROR", "ANIO_VACIO",
                            "La columna AÑO está vacía.", "ANIO", anioStr));
                } else {
                    anio = parseAnio(anioStr);
                    if (anio == null) {
                        batchErrors.add(errorRow(idCarga, nroFila, dniRes.dniNormalizado, campania, null,
                                curso, grupo, "ERROR", "ANIO_INVALIDO",
                                "El valor de AÑO no es un número válido: " + anioStr, "ANIO", anioStr));
                    }
                }

                // --- Validación CURSO ---
                if (curso == null || curso.isBlank()) {
                    batchErrors.add(errorRow(idCarga, nroFila, dniRes.dniNormalizado, campania, anio,
                            curso, grupo, "ERROR", "CURSO_VACIO",
                            "La columna CURSO está vacía.", "CURSO", curso));
                }

                // --- Validación sesiones ---
                for (int s = 1; s <= 8; s++) {
                    String estadoRaw  = get(r, headerMap, String.valueOf(s));
                    String condRaw    = get(r, headerMap, "CONDICION " + s);

                    // Estado
                    if (estadoRaw != null && !estadoRaw.isBlank()) {
                        String estadoNorm = normalizarEstado(estadoRaw);
                        if (!ESTADOS_VALIDOS.contains(estadoNorm)) {
                            batchErrors.add(errorRow(idCarga, nroFila, dniRes.dniNormalizado, campania, anio,
                                    curso, grupo, "ERROR", "ESTADO_ASISTENCIA_INVALIDO",
                                    "Estado inválido en sesión " + s + ": " + estadoRaw,
                                    "SESION_" + s, estadoRaw));
                        }
                    }

                    // Condición
                    if (condRaw != null && !condRaw.isBlank()) {
                        String condNorm = normalizarCondicion(condRaw);
                        if (!CONDICIONES_VALIDAS.contains(condNorm)) {
                            batchErrors.add(errorRow(idCarga, nroFila, dniRes.dniNormalizado, campania, anio,
                                    curso, grupo, "ERROR", "CONDICION_INVALIDA",
                                    "Condición inválida en sesión " + s + ": " + condRaw,
                                    "CONDICION_" + s, condRaw));
                        }
                    }
                }

                // --- Insertar en temp_matricula_csv ---
                batchCsv.add(new Object[]{
                    campania, codigo, curso, grupo, dniRes.dniNormalizado,
                    normalizarEstadoSafe(get(r, headerMap, "1")),
                    normalizarCondicionSafe(get(r, headerMap, "CONDICION 1")),
                    limpiarObservacion(get(r, headerMap, "OBSERVACION 1")),
                    normalizarEstadoSafe(get(r, headerMap, "2")),
                    normalizarCondicionSafe(get(r, headerMap, "CONDICION 2")),
                    limpiarObservacion(get(r, headerMap, "OBSERVACION 2")),
                    normalizarEstadoSafe(get(r, headerMap, "3")),
                    normalizarCondicionSafe(get(r, headerMap, "CONDICION 3")),
                    limpiarObservacion(get(r, headerMap, "OBSERVACION 3")),
                    normalizarEstadoSafe(get(r, headerMap, "4")),
                    normalizarCondicionSafe(get(r, headerMap, "CONDICION 4")),
                    limpiarObservacion(get(r, headerMap, "OBSERVACION 4")),
                    normalizarEstadoSafe(get(r, headerMap, "5")),
                    normalizarCondicionSafe(get(r, headerMap, "CONDICION 5")),
                    limpiarObservacion(get(r, headerMap, "OBSERVACION 5")),
                    normalizarEstadoSafe(get(r, headerMap, "6")),
                    normalizarCondicionSafe(get(r, headerMap, "CONDICION 6")),
                    limpiarObservacion(get(r, headerMap, "OBSERVACION 6")),
                    normalizarEstadoSafe(get(r, headerMap, "7")),
                    normalizarCondicionSafe(get(r, headerMap, "CONDICION 7")),
                    limpiarObservacion(get(r, headerMap, "OBSERVACION 7")),
                    normalizarEstadoSafe(get(r, headerMap, "8")),
                    normalizarCondicionSafe(get(r, headerMap, "CONDICION 8")),
                    limpiarObservacion(get(r, headerMap, "OBSERVACION 8")),
                    idCarga, nroFila, anio
                });
            }

            // Batch insert temp_matricula_csv
            jdbcTemplate.batchUpdate("""
                INSERT INTO temp_matricula_csv
                (campania, codigo_grupo, curso, grupo, dni,
                 sesion1, condicion1, observacion1,
                 sesion2, condicion2, observacion2,
                 sesion3, condicion3, observacion3,
                 sesion4, condicion4, observacion4,
                 sesion5, condicion5, observacion5,
                 sesion6, condicion6, observacion6,
                 sesion7, condicion7, observacion7,
                 sesion8, condicion8, observacion8,
                 id_carga, nro_fila, anio)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """, batchCsv);

            // Batch insert errores Java
            if (!batchErrors.isEmpty()) {
                jdbcTemplate.batchUpdate("""
                    INSERT IGNORE INTO temp_matricula_error
                    (id_carga, nro_fila, dni, campania, anio, curso, grupo,
                     severidad, codigo_error, motivo, campo, valor_recibido, date_create)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,NOW())
                    """, batchErrors);
            }

            // Resolver grupos históricos desde CSV (crear faltantes, asignar registros sin grupo)
            grupoHistoricoCsvService.prepararGruposHistoricosDesdeCsv(idCarga, idUsuarioAdmin);

            // Llamar SP principal
            int[] spConteos = {0, 0, 0};
            jdbcTemplate.query("CALL sp_procesar_excel_matricula(?)", rs -> {
                spConteos[0] = rs.getInt("matriculas_creadas");
                spConteos[1] = rs.getInt("asistencias_insertadas");
                spConteos[2] = rs.getInt("asistencias_actualizadas");
            }, idCarga);
            
            // Recalcular resultados académicos de matrículas afectadas
            List<Integer> matriculasAfectadas = jdbcTemplate.queryForList(
                "SELECT DISTINCT id_matricula FROM tb_asistencia WHERE id_matricula IN " +
                "(SELECT m.id_matricula FROM tb_matricula m " +
                " INNER JOIN tb_registro r ON r.id_registro = m.id_registro " +
                " INNER JOIN tb_persona p ON p.id_persona = (SELECT id_persona FROM tb_usuario WHERE id_usuario = m.id_usuario) " +
                " INNER JOIN temp_matricula_csv t ON t.id_carga = ? AND t.dni = p.dni)",
                Integer.class, idCarga);

            for (Integer idMatricula : matriculasAfectadas) {
                try {
                    jdbcTemplate.execute("CALL sp_calcular_resultado_academico(" + idMatricula + ")");
                } catch (Exception ex) {
                    log.warn("[importar-csv] Error recalculando resultado id_matricula={}: {}", idMatricula, ex.getMessage());
                }
            }

            // Leer errores finales desde temp
            List<ImportacionAsistenciaErrorDto> erroresFinales = jdbcTemplate.query("""
                SELECT nro_fila, dni, campania, anio, curso, grupo,
                       severidad, codigo_error, motivo, campo, valor_recibido
                FROM temp_matricula_error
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

            // Calcular filas afectadas
            Set<Integer> filasConError = new HashSet<>();
            int totalErrors = 0, totalWarnings = 0;
            for (ImportacionAsistenciaErrorDto e : erroresFinales) {
                if ("ERROR".equals(e.getSeveridad())) {
                    totalErrors++;
                    if (e.getNroFila() != null) filasConError.add(e.getNroFila());
                } else {
                    totalWarnings++;
                }
            }

            int totalFilas        = registros.size();
            int filasNoProcesadas = filasConError.size();
            int filasProcesadas   = totalFilas - filasNoProcesadas;

            // Copiar errores permanentes
            Long idImportacion = jdbcTemplate.queryForObject(
                "SELECT id_importacion FROM tb_importacion_asistencia WHERE id_carga = ?",
                Long.class, idCarga);

            if (!erroresFinales.isEmpty()) {
                List<Object[]> batchPermanente = new ArrayList<>();
                for (ImportacionAsistenciaErrorDto e : erroresFinales) {
                    batchPermanente.add(new Object[]{
                        idImportacion, idCarga,
                        e.getNroFila(), e.getDni(), e.getCampania(), e.getAnio(),
                        e.getCurso(), e.getGrupo(),
                        e.getSeveridad(), e.getCodigoError(), e.getMotivo(),
                        e.getCampo(), e.getValorRecibido()
                    });
                }
                jdbcTemplate.batchUpdate("""
                    INSERT IGNORE INTO tb_importacion_asistencia_error
                    (id_importacion, id_carga, nro_fila, dni, campania, anio, curso, grupo,
                     severidad, codigo_error, motivo, campo, valor_recibido)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """, batchPermanente);
            }

            // Estado final
            String estado = (totalErrors == 0 && totalWarnings == 0)
                    ? "PROCESADO"
                    : "PROCESADO_CON_OBSERVACIONES";

            String mensaje = (totalErrors == 0 && totalWarnings == 0)
                    ? "CSV procesado correctamente. Todas las filas fueron cargadas."
                    : "CSV procesado con observaciones. Algunas filas requieren revisión.";

            jdbcTemplate.update("""
                UPDATE tb_importacion_asistencia
                SET estado = ?, fecha_fin = NOW(), mensaje = ?,
                    total_filas = ?, filas_procesadas = ?, filas_no_procesadas = ?,
                    total_errores = ?, total_warnings = ?,
                    matriculas_creadas = ?, asistencias_insertadas = ?, asistencias_actualizadas = ?
                WHERE id_carga = ?
                """,
                estado, mensaje,
                totalFilas, filasProcesadas, filasNoProcesadas,
                totalErrors, totalWarnings,
                spConteos[0], spConteos[1], spConteos[2],
                idCarga);

            // Solo 200 errores en respuesta inline
            List<ImportacionAsistenciaErrorDto> erroresRespuesta = erroresFinales.size() > 200
                    ? erroresFinales.subList(0, 200)
                    : erroresFinales;

            return ImportacionAsistenciaResumenDto.builder()
                    .idCarga(idCarga)
                    .nombreArchivo(nombreArchivo)
                    .filasLeidas(totalFilas)
                    .filasProcesadas(filasProcesadas)
                    .filasNoProcesadas(filasNoProcesadas)
                    .totalErrores(totalErrors)
                    .totalWarnings(totalWarnings)
                    .matriculasCreadas(spConteos[0])
                    .asistenciasInsertadas(spConteos[1])
                    .asistenciasActualizadas(spConteos[2])
                    .errores(erroresRespuesta)
                    .build();
        }
    }

    // -------------------------------------------------------
    // Detectar separador CSV
    // -------------------------------------------------------
    private char detectarSeparador(byte[] bytes) {
        String primeraLinea;
        try {
            primeraLinea = new String(bytes, StandardCharsets.UTF_8).lines().findFirst().orElse("");
        } catch (Exception e) {
            return ',';
        }
        long comas      = primeraLinea.chars().filter(c -> c == ',').count();
        long puntoYcoma = primeraLinea.chars().filter(c -> c == ';').count();
        return puntoYcoma > comas ? ';' : ',';
    }

    // -------------------------------------------------------
    // Construcción del mapa de cabeceras normalizadas
    // -------------------------------------------------------
    private Map<String, String> construirMapaHeaders(CSVParser parser) {
        Map<String, String> mapa = new HashMap<>();
        for (String h : parser.getHeaderMap().keySet()) {
            mapa.put(normalizarHeader(h), h);
        }
        return mapa;
    }

    // -------------------------------------------------------
    // Validar cabeceras obligatorias
    // -------------------------------------------------------
    private List<String> validarCabeceras(Map<String, String> headerMap) {
        List<String> faltantes = new ArrayList<>();
        if (!tieneAlias(headerMap, ALIAS_CAMPANIA))  faltantes.add("CAMPAÑA");
        if (!tieneAlias(headerMap, ALIAS_ANIO))      faltantes.add("ANIO/AÑO");
        if (!tieneAlias(headerMap, ALIAS_CODIGO))    faltantes.add("CODIGO");
        if (!tieneAlias(headerMap, ALIAS_CURSO))     faltantes.add("CURSO");
        if (!tieneAlias(headerMap, ALIAS_GRUPO))     faltantes.add("GRUPO");
        if (!tieneAlias(headerMap, ALIAS_DNI))       faltantes.add("DNI");
        return faltantes;
    }

    private boolean tieneAlias(Map<String, String> headerMap, Map<String, String> alias) {
        return alias.keySet().stream().anyMatch(headerMap::containsKey);
    }

    // -------------------------------------------------------
    // Obtener valor de celda por alias
    // -------------------------------------------------------
    private String get(CSVRecord r, Map<String, String> headerMap, String key) {
        // key puede ser un alias canónico o uno de los alias registrados
        Map<String, String> aliasGroup = getAliasGroup(key);
        for (String alias : aliasGroup.keySet()) {
            String headerReal = headerMap.get(alias);
            if (headerReal != null && r.isMapped(headerReal)) {
                String val = r.get(headerReal);
                return val == null ? null : val.trim();
            }
        }
        return null;
    }

    private Map<String, String> getAliasGroup(String key) {
        return switch (key) {
            case "CAMPANA"   -> ALIAS_CAMPANIA;
            case "ANIO"      -> ALIAS_ANIO;
            case "CODIGO"    -> ALIAS_CODIGO;
            case "CURSO"     -> ALIAS_CURSO;
            case "GRUPO"     -> ALIAS_GRUPO;
            case "DNI"       -> ALIAS_DNI;
            // Sesiones y condiciones: clave directa
            default          -> Map.of(normalizarHeader(key), key);
        };
    }

    // -------------------------------------------------------
    // Clave de duplicado
    // -------------------------------------------------------
    private String buildClaveDuplicado(CSVRecord r, Map<String, String> headerMap) {
        return String.join("|",
                nullSafe(get(r, headerMap, "DNI")).toUpperCase(),
                nullSafe(get(r, headerMap, "CURSO")).toUpperCase(),
                nullSafe(get(r, headerMap, "CAMPANA")).toUpperCase(),
                nullSafe(get(r, headerMap, "ANIO"))
        );
    }

    // -------------------------------------------------------
    // Validación y normalización de DNI
    // -------------------------------------------------------
    private DniResultado validarDni(String dniRaw) {
        if (dniRaw == null || dniRaw.isBlank()) {
            return DniResultado.error("DNI_VACIO");
        }

        String limpio = dniRaw.trim().replaceAll("\\s+", "");

        // Formato Excel decimal: 12345678.0
        if (limpio.matches("\\d+\\.0+")) {
            limpio = limpio.substring(0, limpio.indexOf('.'));
        }

        if (!limpio.matches("\\d+")) {
            return DniResultado.error("DNI_FORMATO_INVALIDO");
        }

        if (limpio.length() > 8) {
            return DniResultado.error("DNI_LONGITUD_INVALIDA");
        }

        if (limpio.length() < 8) {
            String padded = String.format("%08d", Long.parseLong(limpio));
            return DniResultado.warning("DNI_NORMALIZADO", padded);
        }

        return DniResultado.ok(limpio);
    }

    private String mensajeDni(String codigo, String valor) {
        return switch (codigo) {
            case "DNI_VACIO"            -> "El DNI está vacío.";
            case "DNI_FORMATO_INVALIDO" -> "El DNI contiene caracteres no numéricos: " + valor;
            case "DNI_LONGITUD_INVALIDA"-> "El DNI tiene más de 8 dígitos: " + valor;
            default                     -> "DNI inválido: " + valor;
        };
    }

    // -------------------------------------------------------
    // Normalización de estados
    // -------------------------------------------------------
    private String normalizarEstado(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return switch (normalizarHeader(raw)) {
            case "A", "ASISTIO", "ASISTIÓ", "PRESENTE" -> "A";
            case "F", "FALTA", "AUSENTE"               -> "F";
            case "T"                                   -> "T";
            default                                    -> raw.trim().toUpperCase();
        };
    }

    private String normalizarEstadoSafe(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String n = normalizarEstado(raw);
        return ESTADOS_VALIDOS.contains(n) ? n : null;
    }

    private String normalizarCondicion(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return switch (normalizarHeader(raw)) {
            case "ASISTIO", "ASISTIÓ"       -> "ASISTIO";
            case "NO RESPONDIO"             -> "NO RESPONDIO";
            case "SI RESPONDIO"             -> "SI RESPONDIO";
            case "FALTA"                    -> "FALTA";
            default                         -> normalizarHeader(raw);
        };
    }

    private String normalizarCondicionSafe(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String n = normalizarCondicion(raw);
        return CONDICIONES_VALIDAS.contains(n) ? n : null;
    }

    private String limpiarObservacion(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return raw.trim().replaceAll("\\s+", " ").replaceAll("[\\r\\n]+", " ");
    }

    // -------------------------------------------------------
    // Normalización de cabecera
    // -------------------------------------------------------
    private static String normalizarHeader(String s) {
        if (s == null) return "";
        String sinBom = s.replace("﻿", "").trim();
        String sinTildes = Normalizer.normalize(sinBom, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return sinTildes.replaceAll("\\s+", " ").toUpperCase();
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------
    private static Map<String, String> aliasOf(String... keys) {
        Map<String, String> m = new LinkedHashMap<>();

        for (String k : keys) {
            m.put(normalizarHeader(k), k);
        }

        return Collections.unmodifiableMap(m);
    }
    
    private Object[] errorRow(String idCarga, int nroFila, String dni,
                               String campania, Integer anio, String curso, String grupo,
                               String severidad, String codigo, String motivo,
                               String campo, String valor) {
        return new Object[]{idCarga, nroFila, dni, campania, anio, curso, grupo,
                            severidad, codigo, motivo, campo, valor};
    }

    private Integer parseAnio(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            // manejar "2025.0"
            String limpio = s.trim();
            if (limpio.matches("\\d+\\.0+")) limpio = limpio.substring(0, limpio.indexOf('.'));
            return Integer.parseInt(limpio);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseAnioSafe(String s) {
        try { return parseAnio(s); } catch (Exception e) { return null; }
    }

    private String nullSafe(String s) { return s == null ? "" : s; }

    private String truncar(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }

    private ImportacionAsistenciaResumenDto resumenVacio(String idCarga, String nombreArchivo, String codigoError) {
        return ImportacionAsistenciaResumenDto.builder()
                .idCarga(idCarga).nombreArchivo(nombreArchivo)
                .filasLeidas(0).filasProcesadas(0).filasNoProcesadas(0)
                .totalErrores(0).totalWarnings(0)
                .matriculasCreadas(0).asistenciasInsertadas(0).asistenciasActualizadas(0)
                .errores(List.of())
                .build();
    }

    private void finalizarConError(String idCarga, String codigo, String mensaje) {
        jdbcTemplate.update("""
            UPDATE tb_importacion_asistencia
            SET estado = 'ERROR_GENERAL', fecha_fin = NOW(), mensaje = ?
            WHERE id_carga = ?
            """, mensaje, idCarga);
    }

    // -------------------------------------------------------
    // Inner classes
    // -------------------------------------------------------
    private record DniResultado(String dniNormalizado, String error, String warning) {
        static DniResultado ok(String dni)                       { return new DniResultado(dni, null, null); }
        static DniResultado error(String code)                   { return new DniResultado(null, code, null); }
        static DniResultado warning(String code, String dni)     { return new DniResultado(dni, null, code); }
    }

    public static class CabecerasInvalidasException extends RuntimeException {
        public final List<String> faltantes;
        public final List<String> detectadas;
        public CabecerasInvalidasException(List<String> faltantes, List<String> detectadas) {
            super("Cabeceras obligatorias no encontradas: " + faltantes);
            this.faltantes = faltantes;
            this.detectadas = detectadas;
        }
    }

    public static class LimiteSuperadoException extends RuntimeException {
        public final int total;
        public final int limite;
        public LimiteSuperadoException(int total, int limite) {
            super("El archivo tiene " + total + " filas, supera el límite de " + limite);
            this.total = total;
            this.limite = limite;
        }
    }
}
