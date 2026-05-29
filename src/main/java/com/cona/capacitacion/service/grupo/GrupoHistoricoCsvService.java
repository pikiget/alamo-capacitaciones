package com.cona.capacitacion.service.grupo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Servicio de modo histórico para CSV de asistencias.
 *
 * Responsabilidad: resolver grupos históricos desde temp_matricula_csv,
 * crear grupos faltantes con codigo_grupo del CSV, asignar registros sin
 * grupo y sincronizar matrículas existentes sin grupo.
 *
 * NO interfiere con la lógica normal de cupos (GrupoCupoService /
 * RegistroGrupoAssignService), que sigue siendo usada en operaciones
 * ordinarias de inscripción.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GrupoHistoricoCsvService {

    private final JdbcTemplate jdbc;

    // -----------------------------------------------------------------------
    // Punto de entrada
    // -----------------------------------------------------------------------

    /**
     * Prepara grupos históricos para todas las filas válidas de la carga.
     * Debe llamarse ANTES de invocar sp_procesar_excel_matricula.
     *
     * @param idCarga        UUID de la carga actual
     * @param idUsuarioAdmin ID del admin que realiza la carga (puede ser null)
     */
    @Transactional
    public void prepararGruposHistoricosDesdeCsv(String idCarga, Integer idUsuarioAdmin) {

        // 1. Marcar error las filas cuyo registro no tiene grupo y el CSV no trae código
        registrarErrorSinGrupoNiCodigo(idCarga);

        // 2. Crear grupos históricos faltantes (basados en codigo_grupo del CSV)
        int gruposCreados = crearGruposHistoricosFaltantes(idCarga, idUsuarioAdmin);
        if (gruposCreados > 0) {
            log.info("[historico-csv] {} grupo(s) histórico(s) creado(s) para idCarga={}", gruposCreados, idCarga);
        }

        // 3. Detectar registros que ya tienen grupo pero el CSV trae otro código → WARNING
        registrarWarningGrupoDifiere(idCarga);

        // 4. Asignar registros sin grupo al grupo histórico del CSV
        int registrosAsignados = asignarRegistrosSinGrupo(idCarga, idUsuarioAdmin);
        if (registrosAsignados > 0) {
            log.info("[historico-csv] {} registro(s) asignado(s) a grupo histórico para idCarga={}", registrosAsignados, idCarga);
        }

        // 5. Actualizar matrículas existentes que no tienen id_grupo
        int matriculasActualizadas = actualizarMatriculasSinGrupo(idCarga, idUsuarioAdmin);
        if (matriculasActualizadas > 0) {
            log.info("[historico-csv] {} matrícula(s) sin grupo actualizadas para idCarga={}", matriculasActualizadas, idCarga);
        }
    }

    // -----------------------------------------------------------------------
    // 1. Error: registro sin grupo Y CSV sin código de grupo
    // -----------------------------------------------------------------------

    private void registrarErrorSinGrupoNiCodigo(String idCarga) {
        jdbc.update("""
            INSERT IGNORE INTO temp_matricula_error
                (id_carga, nro_fila, dni, campania, anio, curso, grupo,
                 codigo_error, motivo, campo, valor_recibido, severidad, date_create)
            SELECT
                t.id_carga, t.nro_fila, t.dni, t.campania, t.anio, t.curso, t.grupo,
                'REGISTRO_SIN_GRUPO_Y_CSV_SIN_CODIGO',
                'El registro no tiene grupo asignado y el CSV no contiene código de grupo histórico válido.',
                'CODIGO_GRUPO', t.codigo_grupo, 'ERROR', NOW()
            FROM temp_matricula_csv t
            INNER JOIN tb_persona p ON p.dni = t.dni
            INNER JOIN tb_usuario u ON u.id_persona = p.id_persona
            INNER JOIN tb_campania ca
                ON UPPER(TRIM(ca.codigo_campania)) = UPPER(TRIM(t.campania))
               AND ca.anio = t.anio
            INNER JOIN tb_curso c
                ON UPPER(TRIM(c.nombre_curso)) = UPPER(TRIM(t.curso))
            INNER JOIN tb_curso_campania cc
                ON cc.id_curso = c.id_curso
               AND cc.id_campania = ca.id_campania
            INNER JOIN tb_registro r
                ON r.id_usuario = u.id_usuario
               AND r.id_campania = ca.id_campania
               AND r.id_curso_campania = cc.id_curso_campania
            WHERE t.id_carga = ?
              AND r.id_grupo IS NULL
              AND TRIM(IFNULL(t.codigo_grupo, '')) = ''
              AND NOT EXISTS (
                  SELECT 1 FROM temp_matricula_error e
                  WHERE e.id_carga = t.id_carga
                    AND e.nro_fila = t.nro_fila
                    AND e.severidad = 'ERROR'
              )
            """, idCarga);
    }

    // -----------------------------------------------------------------------
    // 2. Crear grupos históricos faltantes
    // -----------------------------------------------------------------------

    private int crearGruposHistoricosFaltantes(String idCarga, Integer idUsuarioAdmin) {
        return jdbc.update("""
            INSERT INTO tb_grupo
                (id_curso_campania, codigo_grupo, nombre_grupo, estado, capacidad_maxima, user_create)
            SELECT
                x.id_curso_campania,
                x.codigo_grupo,
                MAX(x.nombre_grupo) AS nombre_grupo,
                'ABIERTO',
                GREATEST(45, COUNT(*)) AS capacidad_maxima,
                ?
            FROM (
                SELECT DISTINCT
                    cc.id_curso_campania,
                    TRIM(t.codigo_grupo)       AS codigo_grupo,
                    NULLIF(TRIM(t.grupo), '')   AS nombre_grupo,
                    t.nro_fila
                FROM temp_matricula_csv t
                INNER JOIN tb_campania ca
                    ON UPPER(TRIM(ca.codigo_campania)) = UPPER(TRIM(t.campania))
                   AND ca.anio = t.anio
                INNER JOIN tb_curso c
                    ON UPPER(TRIM(c.nombre_curso)) = UPPER(TRIM(t.curso))
                INNER JOIN tb_curso_campania cc
                    ON cc.id_curso = c.id_curso
                   AND cc.id_campania = ca.id_campania
                WHERE t.id_carga = ?
                  AND TRIM(IFNULL(t.codigo_grupo, '')) <> ''
                  AND NOT EXISTS (
                      SELECT 1 FROM temp_matricula_error e
                      WHERE e.id_carga = t.id_carga
                        AND e.nro_fila = t.nro_fila
                        AND e.severidad = 'ERROR'
                  )
            ) x
            WHERE NOT EXISTS (
                SELECT 1 FROM tb_grupo g
                WHERE g.id_curso_campania = x.id_curso_campania
                  AND g.codigo_grupo = x.codigo_grupo
            )
            GROUP BY x.id_curso_campania, x.codigo_grupo
            """, idUsuarioAdmin, idCarga);
    }

    // -----------------------------------------------------------------------
    // 3. Warning: registro ya tiene grupo pero CSV difiere
    // -----------------------------------------------------------------------

    private void registrarWarningGrupoDifiere(String idCarga) {
        jdbc.update("""
            INSERT IGNORE INTO temp_matricula_error
                (id_carga, nro_fila, dni, campania, anio, curso, grupo,
                 codigo_error, motivo, campo, valor_recibido, severidad, date_create)
            SELECT
                t.id_carga, t.nro_fila, t.dni, t.campania, t.anio, t.curso, t.grupo,
                'GRUPO_CSV_DIFIERE_DEL_SISTEMA',
                CONCAT('El registro tiene grupo "', g_actual.codigo_grupo,
                       '" en el sistema; el CSV indica "', TRIM(t.codigo_grupo), '". Se respeta el sistema.'),
                'CODIGO_GRUPO', TRIM(t.codigo_grupo), 'WARNING', NOW()
            FROM temp_matricula_csv t
            INNER JOIN tb_persona p ON p.dni = t.dni
            INNER JOIN tb_usuario u ON u.id_persona = p.id_persona
            INNER JOIN tb_campania ca
                ON UPPER(TRIM(ca.codigo_campania)) = UPPER(TRIM(t.campania))
               AND ca.anio = t.anio
            INNER JOIN tb_curso c
                ON UPPER(TRIM(c.nombre_curso)) = UPPER(TRIM(t.curso))
            INNER JOIN tb_curso_campania cc
                ON cc.id_curso = c.id_curso
               AND cc.id_campania = ca.id_campania
            INNER JOIN tb_registro r
                ON r.id_usuario = u.id_usuario
               AND r.id_campania = ca.id_campania
               AND r.id_curso_campania = cc.id_curso_campania
            INNER JOIN tb_grupo g_actual ON g_actual.id_grupo = r.id_grupo
            WHERE t.id_carga = ?
              AND r.id_grupo IS NOT NULL
              AND TRIM(IFNULL(t.codigo_grupo, '')) <> ''
              AND g_actual.codigo_grupo <> TRIM(t.codigo_grupo)
              AND NOT EXISTS (
                  SELECT 1 FROM temp_matricula_error e
                  WHERE e.id_carga = t.id_carga
                    AND e.nro_fila = t.nro_fila
                    AND e.severidad = 'ERROR'
              )
            """, idCarga);
    }

    // -----------------------------------------------------------------------
    // 4. Asignar registros sin grupo al grupo histórico CSV
    // -----------------------------------------------------------------------

    private int asignarRegistrosSinGrupo(String idCarga, Integer idUsuarioAdmin) {
        String userUpdate = idUsuarioAdmin == null ? null : String.valueOf(idUsuarioAdmin);

        int filas = jdbc.update("""
            UPDATE tb_registro r
            INNER JOIN tb_usuario u ON u.id_usuario = r.id_usuario
            INNER JOIN tb_persona p ON p.id_persona = u.id_persona
            INNER JOIN temp_matricula_csv t ON t.dni = p.dni
            INNER JOIN tb_campania ca
                ON UPPER(TRIM(ca.codigo_campania)) = UPPER(TRIM(t.campania))
               AND ca.anio = t.anio
            INNER JOIN tb_curso c
                ON UPPER(TRIM(c.nombre_curso)) = UPPER(TRIM(t.curso))
            INNER JOIN tb_curso_campania cc
                ON cc.id_curso = c.id_curso
               AND cc.id_campania = ca.id_campania
            INNER JOIN tb_grupo g
                ON g.id_curso_campania = cc.id_curso_campania
               AND g.codigo_grupo = TRIM(t.codigo_grupo)
            SET r.id_grupo = g.id_grupo,
                r.date_update = NOW(),
                r.user_update = ?
            WHERE t.id_carga = ?
              AND r.id_grupo IS NULL
              AND TRIM(IFNULL(t.codigo_grupo, '')) <> ''
              AND r.id_campania = ca.id_campania
              AND r.id_curso_campania = cc.id_curso_campania
              AND NOT EXISTS (
                  SELECT 1 FROM temp_matricula_error e
                  WHERE e.id_carga = t.id_carga
                    AND e.nro_fila = t.nro_fila
                    AND e.severidad = 'ERROR'
              )
            """, idUsuarioAdmin, idCarga);

        if (filas > 0) {
            // Registrar warnings y eventos para los registros asignados
            registrarWarningRegistroAsignado(idCarga);
            registrarEventosAsignacionGrupo(idCarga, idUsuarioAdmin);
        }

        return filas;
    }

    private void registrarWarningRegistroAsignado(String idCarga) {
        jdbc.update("""
            INSERT IGNORE INTO temp_matricula_error
                (id_carga, nro_fila, dni, campania, anio, curso, grupo,
                 codigo_error, motivo, campo, valor_recibido, severidad, date_create)
            SELECT
                t.id_carga, t.nro_fila, t.dni, t.campania, t.anio, t.curso, t.grupo,
                'REGISTRO_ASIGNADO_GRUPO_CSV',
                CONCAT('El registro fue asignado al grupo histórico "', TRIM(t.codigo_grupo),
                       '" según el CSV.'),
                'CODIGO_GRUPO', TRIM(t.codigo_grupo), 'WARNING', NOW()
            FROM temp_matricula_csv t
            INNER JOIN tb_persona p ON p.dni = t.dni
            INNER JOIN tb_usuario u ON u.id_persona = p.id_persona
            INNER JOIN tb_campania ca
                ON UPPER(TRIM(ca.codigo_campania)) = UPPER(TRIM(t.campania))
               AND ca.anio = t.anio
            INNER JOIN tb_curso c
                ON UPPER(TRIM(c.nombre_curso)) = UPPER(TRIM(t.curso))
            INNER JOIN tb_curso_campania cc
                ON cc.id_curso = c.id_curso
               AND cc.id_campania = ca.id_campania
            INNER JOIN tb_registro r
                ON r.id_usuario = u.id_usuario
               AND r.id_campania = ca.id_campania
               AND r.id_curso_campania = cc.id_curso_campania
            INNER JOIN tb_grupo g ON g.id_grupo = r.id_grupo
            WHERE t.id_carga = ?
              AND TRIM(IFNULL(t.codigo_grupo, '')) <> ''
              AND g.codigo_grupo = TRIM(t.codigo_grupo)
              AND r.date_update >= DATE_SUB(NOW(), INTERVAL 10 SECOND)
              AND NOT EXISTS (
                  SELECT 1 FROM temp_matricula_error e
                  WHERE e.id_carga = t.id_carga
                    AND e.nro_fila = t.nro_fila
                    AND e.severidad = 'ERROR'
              )
            """, idCarga);
    }

    private void registrarEventosAsignacionGrupo(String idCarga, Integer idUsuarioAdmin) {
        // Obtener registros recién asignados
        List<Map<String, Object>> registrosAsignados = jdbc.queryForList("""
            SELECT DISTINCT r.id_registro, g.codigo_grupo
            FROM temp_matricula_csv t
            INNER JOIN tb_persona p ON p.dni = t.dni
            INNER JOIN tb_usuario u ON u.id_persona = p.id_persona
            INNER JOIN tb_campania ca
                ON UPPER(TRIM(ca.codigo_campania)) = UPPER(TRIM(t.campania))
               AND ca.anio = t.anio
            INNER JOIN tb_curso c
                ON UPPER(TRIM(c.nombre_curso)) = UPPER(TRIM(t.curso))
            INNER JOIN tb_curso_campania cc
                ON cc.id_curso = c.id_curso
               AND cc.id_campania = ca.id_campania
            INNER JOIN tb_registro r
                ON r.id_usuario = u.id_usuario
               AND r.id_campania = ca.id_campania
               AND r.id_curso_campania = cc.id_curso_campania
            INNER JOIN tb_grupo g ON g.id_grupo = r.id_grupo
            WHERE t.id_carga = ?
              AND TRIM(IFNULL(t.codigo_grupo, '')) <> ''
              AND g.codigo_grupo = TRIM(t.codigo_grupo)
              AND r.date_update >= DATE_SUB(NOW(), INTERVAL 10 SECOND)
            """, idCarga);

        for (Map<String, Object> row : registrosAsignados) {
            Integer idRegistro = ((Number) row.get("id_registro")).intValue();
            String codigoGrupo = (String) row.get("codigo_grupo");
            try {
                jdbc.update("""
                    INSERT INTO tb_evento_seguimiento
                        (id_registro, id_admin, tipo_evento, categoria, canal, direccion,
                         resultado, detalle, fecha_evento, user_create)
                    VALUES (?, ?, 'REGISTRO_ASIGNADO_GRUPO_CSV', 'SISTEMA', 'SISTEMA', 'N_A',
                            'NO_APLICA', ?, NOW(), ?)
                    """,
                    idRegistro, idUsuarioAdmin,
                    "Registro asignado al grupo histórico \"" + codigoGrupo + "\" durante importación CSV de asistencias.",
                    idUsuarioAdmin);
            } catch (Exception ex) {
                log.warn("[historico-csv] No se pudo registrar evento para id_registro={}: {}", idRegistro, ex.getMessage());
            }
        }
    }

    // -----------------------------------------------------------------------
    // 5. Actualizar matrículas existentes sin id_grupo
    // -----------------------------------------------------------------------

    private int actualizarMatriculasSinGrupo(String idCarga, Integer idUsuarioAdmin) {
        int filas = jdbc.update("""
            UPDATE tb_matricula m
            INNER JOIN tb_registro r ON r.id_registro = m.id_registro
            SET m.id_grupo = r.id_grupo,
                m.date_update = NOW(),
                m.user_update = ?
            WHERE m.id_grupo IS NULL
              AND r.id_grupo IS NOT NULL
              AND EXISTS (
                  SELECT 1
                  FROM temp_matricula_csv t
                  INNER JOIN tb_usuario u ON u.id_usuario = r.id_usuario
                  INNER JOIN tb_persona p ON p.id_persona = u.id_persona
                  WHERE t.id_carga = ?
                    AND t.dni = p.dni
                    AND NOT EXISTS (
                        SELECT 1 FROM temp_matricula_error e
                        WHERE e.id_carga = t.id_carga
                          AND e.nro_fila = t.nro_fila
                          AND e.severidad = 'ERROR'
                    )
              )
            """, idUsuarioAdmin, idCarga);

        if (filas > 0) {
            registrarWarningMatriculaSinGrupoActualizada(idCarga);
            registrarEventosMatriculaGrupoActualizada(idCarga, idUsuarioAdmin);
        }

        return filas;
    }

    private void registrarWarningMatriculaSinGrupoActualizada(String idCarga) {
        jdbc.update("""
            INSERT IGNORE INTO temp_matricula_error
                (id_carga, nro_fila, dni, campania, anio, curso, grupo,
                 codigo_error, motivo, campo, valor_recibido, severidad, date_create)
            SELECT
                t.id_carga, t.nro_fila, t.dni, t.campania, t.anio, t.curso, t.grupo,
                'MATRICULA_SIN_GRUPO_ACTUALIZADA',
                CONCAT('La matrícula existente no tenía grupo asignado. Se sincronizó con el grupo del registro: "',
                       g.codigo_grupo, '".'),
                'ID_GRUPO', CAST(m.id_grupo AS CHAR), 'WARNING', NOW()
            FROM temp_matricula_csv t
            INNER JOIN tb_persona p ON p.dni = t.dni
            INNER JOIN tb_usuario u ON u.id_persona = p.id_persona
            INNER JOIN tb_campania ca
                ON UPPER(TRIM(ca.codigo_campania)) = UPPER(TRIM(t.campania))
               AND ca.anio = t.anio
            INNER JOIN tb_curso c
                ON UPPER(TRIM(c.nombre_curso)) = UPPER(TRIM(t.curso))
            INNER JOIN tb_curso_campania cc
                ON cc.id_curso = c.id_curso
               AND cc.id_campania = ca.id_campania
            INNER JOIN tb_registro r
                ON r.id_usuario = u.id_usuario
               AND r.id_campania = ca.id_campania
               AND r.id_curso_campania = cc.id_curso_campania
            INNER JOIN tb_matricula m ON m.id_registro = r.id_registro
            INNER JOIN tb_grupo g ON g.id_grupo = m.id_grupo
            WHERE t.id_carga = ?
              AND m.date_update >= DATE_SUB(NOW(), INTERVAL 10 SECOND)
              AND NOT EXISTS (
                  SELECT 1 FROM temp_matricula_error e
                  WHERE e.id_carga = t.id_carga
                    AND e.nro_fila = t.nro_fila
                    AND e.severidad = 'ERROR'
              )
            """, idCarga);
    }

    private void registrarEventosMatriculaGrupoActualizada(String idCarga, Integer idUsuarioAdmin) {
        List<Map<String, Object>> matriculasActualizadas = jdbc.queryForList("""
            SELECT DISTINCT r.id_registro, g.codigo_grupo
            FROM temp_matricula_csv t
            INNER JOIN tb_persona p ON p.dni = t.dni
            INNER JOIN tb_usuario u ON u.id_persona = p.id_persona
            INNER JOIN tb_campania ca
                ON UPPER(TRIM(ca.codigo_campania)) = UPPER(TRIM(t.campania))
               AND ca.anio = t.anio
            INNER JOIN tb_curso c
                ON UPPER(TRIM(c.nombre_curso)) = UPPER(TRIM(t.curso))
            INNER JOIN tb_curso_campania cc
                ON cc.id_curso = c.id_curso
               AND cc.id_campania = ca.id_campania
            INNER JOIN tb_registro r
                ON r.id_usuario = u.id_usuario
               AND r.id_campania = ca.id_campania
               AND r.id_curso_campania = cc.id_curso_campania
            INNER JOIN tb_matricula m ON m.id_registro = r.id_registro
            INNER JOIN tb_grupo g ON g.id_grupo = m.id_grupo
            WHERE t.id_carga = ?
              AND m.date_update >= DATE_SUB(NOW(), INTERVAL 10 SECOND)
            """, idCarga);

        for (Map<String, Object> row : matriculasActualizadas) {
            Integer idRegistro = ((Number) row.get("id_registro")).intValue();
            String codigoGrupo = (String) row.get("codigo_grupo");
            try {
                jdbc.update("""
                    INSERT INTO tb_evento_seguimiento
                        (id_registro, id_admin, tipo_evento, categoria, canal, direccion,
                         resultado, detalle, fecha_evento, user_create)
                    VALUES (?, ?, 'MATRICULA_SIN_GRUPO_ACTUALIZADA', 'SISTEMA', 'SISTEMA', 'N_A',
                            'NO_APLICA', ?, NOW(), ?)
                    """,
                    idRegistro, idUsuarioAdmin,
                    "Matrícula existente sin grupo sincronizada con grupo \"" + codigoGrupo + "\" durante importación CSV.",
                    idUsuarioAdmin);
            } catch (Exception ex) {
                log.warn("[historico-csv] No se pudo registrar evento matrícula id_registro={}: {}", idRegistro, ex.getMessage());
            }
        }
    }
}
