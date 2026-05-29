package com.cona.capacitacion.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.cona.capacitacion.model.Grupo;
import java.util.List;

@Repository
public interface AdminGrupoRepository extends JpaRepository<Grupo, Integer> {

	// ------------- META ----------------
	@Query(value = """
			SELECT c.id_campania AS idCampania,
			       CONCAT(c.codigo_campania, ' ', c.anio) AS nombre
			FROM tb_campania c
			ORDER BY c.anio DESC, c.codigo_campania DESC
			""", nativeQuery = true)
	List<Object[]> metaCampanias();

	@Query(value = """
			SELECT cc.id_curso_campania AS idCursoCampania,
			       cc.id_campania AS idCampania,
			       cu.nombre_curso AS cursoNombre
			FROM tb_curso_campania cc
			INNER JOIN tb_curso cu ON cu.id_curso = cc.id_curso
			ORDER BY cc.id_campania DESC, cu.nombre_curso ASC
			""", nativeQuery = true)
	List<Object[]> metaCursosCampania();

	@Query(value = """
			SELECT u.id_usuario AS idUsuario,
			       a.nombres AS nombres,
			       a.apellidos AS apellidos
			FROM tb_usuario u
			INNER JOIN tb_admin a ON a.id_usuario = u.id_usuario
			WHERE u.rol = 'ADMIN' AND u.estado = 'ACTIVO' AND a.activo = 1
			ORDER BY a.nombres ASC, a.apellidos ASC
			""", nativeQuery = true)
	List<Object[]> metaAdmins();

	// ------------- LIST (base sin responsables) ----------------
	@Query(value = """
			  SELECT
			    g.id_grupo AS idGrupo,
			    cc.id_campania AS idCampania,
			    g.id_curso_campania AS idCursoCampania,
			    g.codigo_grupo AS codigoGrupo,
			    g.nombre_grupo AS nombreGrupo,
			    g.estado AS estado,
			    g.capacidad_maxima AS capacidadMaxima,
			    cu.nombre_curso AS cursoNombre,
			    CONCAT(ca.codigo_campania, ' ', ca.anio) AS campaniaNombre,
			    (SELECT COUNT(*) FROM tb_registro r WHERE r.id_grupo = g.id_grupo) AS totalHistorico,
			    (SELECT COUNT(*) FROM tb_registro r
			      WHERE r.id_grupo = g.id_grupo
			        AND r.estado = 'PRE_REGISTRADO'
			        AND NOT EXISTS (SELECT 1 FROM tb_matricula m WHERE m.id_registro = r.id_registro)
			    ) AS totalPendientes,
			    (SELECT COUNT(*) FROM tb_registro r
			      WHERE r.id_grupo = g.id_grupo AND r.estado = 'APROBADO') AS totalAprobados,
			    (SELECT COUNT(*) FROM tb_registro r
			      WHERE r.id_grupo = g.id_grupo AND r.estado = 'RECHAZADO') AS totalRechazados,
			    (SELECT COUNT(*) FROM tb_matricula m WHERE m.id_grupo = g.id_grupo AND m.estado = 'VIGENTE') AS totalMatriculas,
			    GREATEST(g.capacidad_maxima -
			      (SELECT COUNT(*) FROM tb_matricula m WHERE m.id_grupo = g.id_grupo AND m.estado = 'VIGENTE'), 0) AS cuposDisponibles
			  FROM tb_grupo g
			  INNER JOIN tb_curso_campania cc ON cc.id_curso_campania = g.id_curso_campania
			  INNER JOIN tb_curso cu ON cu.id_curso = cc.id_curso
			  INNER JOIN tb_campania ca ON ca.id_campania = cc.id_campania
			  WHERE (:campania IS NULL OR cc.id_campania = :campania)
			    AND (:curso IS NULL OR g.id_curso_campania = :curso)
			    AND (:estado IS NULL OR g.estado = :estado)
			    AND (
			      :q IS NULL OR :q = '' OR
			      g.codigo_grupo LIKE CONCAT('%', :q, '%') OR
			      IFNULL(g.nombre_grupo,'') LIKE CONCAT('%', :q, '%') OR
			      cu.nombre_curso LIKE CONCAT('%', :q, '%') OR
			      EXISTS (
			        SELECT 1
			        FROM tb_grupo_responsable gr
			        INNER JOIN tb_admin ad ON ad.id_usuario = gr.id_usuario_admin
			        WHERE gr.id_grupo = g.id_grupo
			          AND (ad.nombres LIKE CONCAT('%', :q, '%') OR ad.apellidos LIKE CONCAT('%', :q, '%'))
			      )
			    )
			  ORDER BY cc.id_campania DESC, cu.nombre_curso ASC, g.codigo_grupo ASC
			""", countQuery = """
			  SELECT COUNT(*)
			  FROM tb_grupo g
			  INNER JOIN tb_curso_campania cc ON cc.id_curso_campania = g.id_curso_campania
			  INNER JOIN tb_curso cu ON cu.id_curso = cc.id_curso
			  WHERE (:campania IS NULL OR cc.id_campania = :campania)
			    AND (:curso IS NULL OR g.id_curso_campania = :curso)
			    AND (:estado IS NULL OR g.estado = :estado)
			    AND (
			      :q IS NULL OR :q = '' OR
			      g.codigo_grupo LIKE CONCAT('%', :q, '%') OR
			      IFNULL(g.nombre_grupo,'') LIKE CONCAT('%', :q, '%') OR
			      cu.nombre_curso LIKE CONCAT('%', :q, '%') OR
			      EXISTS (
			        SELECT 1
			        FROM tb_grupo_responsable gr
			        INNER JOIN tb_admin ad ON ad.id_usuario = gr.id_usuario_admin
			        WHERE gr.id_grupo = g.id_grupo
			          AND (ad.nombres LIKE CONCAT('%', :q, '%') OR ad.apellidos LIKE CONCAT('%', :q, '%'))
			      )
			    )
			""", nativeQuery = true)
	Page<Object[]> listBase(@Param("campania") Integer campania, @Param("curso") Integer curso,
			@Param("estado") String estado, @Param("q") String q, Pageable pageable);

	@Query(value = """
			SELECT COUNT(*)
			FROM tb_grupo g
			INNER JOIN tb_curso_campania cc ON cc.id_curso_campania = g.id_curso_campania
			INNER JOIN tb_curso cu ON cu.id_curso = cc.id_curso
			WHERE (:campania IS NULL OR cc.id_campania = :campania)
			  AND (:curso IS NULL OR g.id_curso_campania = :curso)
			  AND (:estado IS NULL OR g.estado = :estado)
			  AND (
			        :q IS NULL OR :q = '' OR
			        g.codigo_grupo LIKE CONCAT('%', :q, '%') OR
			        IFNULL(g.nombre_grupo,'') LIKE CONCAT('%', :q, '%') OR
			        cu.nombre_curso LIKE CONCAT('%', :q, '%') OR
			        EXISTS (
			            SELECT 1
			            FROM tb_grupo_responsable gr
			            INNER JOIN tb_admin ad ON ad.id_usuario = gr.id_usuario_admin
			            WHERE gr.id_grupo = g.id_grupo
			              AND (ad.nombres LIKE CONCAT('%', :q, '%') OR ad.apellidos LIKE CONCAT('%', :q, '%'))
			        )
			  )
			""", nativeQuery = true)
	long countTotal(@Param("campania") Integer campania, @Param("curso") Integer curso, @Param("estado") String estado, @Param("q") String q);
	
	
	boolean existsByIdCursoCampaniaAndCodigoGrupo(Integer idCursoCampania, String codigoGrupo);
	
	
	// Para Least-loaded en rebalanceo (cuenta todos los registros)
	@Query(value = """
			  SELECT g.id_grupo AS idGrupo,
			         g.codigo_grupo AS codigoGrupo,
			         COUNT(r.id_registro) AS carga
			  FROM tb_grupo g
			  LEFT JOIN tb_registro r ON r.id_grupo = g.id_grupo
			  WHERE g.id_curso_campania = :idCursoCampania
			    AND g.estado = 'ABIERTO'
			  GROUP BY g.id_grupo, g.codigo_grupo
			  ORDER BY carga ASC, g.codigo_grupo ASC
			""", nativeQuery = true)
	List<Object[]> openGroupsWithLoad(@Param("idCursoCampania") Integer idCursoCampania);

	// Para asignación cupo-aware: grupos ABIERTOS con matrículas vigentes < capacidad_maxima.
	// Orden: menor carga de registros PRE_REGISTRADO → menor matrícula vigente → código ASC.
	@Query(value = """
			  SELECT g.id_grupo AS idGrupo,
			         g.codigo_grupo AS codigoGrupo,
			         COUNT(r.id_registro) AS carga,
			         (SELECT COUNT(*) FROM tb_matricula m
			          WHERE m.id_grupo = g.id_grupo AND m.estado = 'VIGENTE') AS matriculasVigentes
			  FROM tb_grupo g
			  LEFT JOIN tb_registro r ON r.id_grupo = g.id_grupo
			  WHERE g.id_curso_campania = :idCursoCampania
			    AND g.estado = 'ABIERTO'
			    AND (SELECT COUNT(*) FROM tb_matricula m
			         WHERE m.id_grupo = g.id_grupo AND m.estado = 'VIGENTE') < g.capacidad_maxima
			  GROUP BY g.id_grupo, g.codigo_grupo, g.capacidad_maxima
			  ORDER BY carga ASC, matriculasVigentes ASC, g.codigo_grupo ASC
			""", nativeQuery = true)
	List<Object[]> openGroupsWithCupoParaMatricula(@Param("idCursoCampania") Integer idCursoCampania);

	// Para rebalanceo: todos los grupos del curso-campaña con sus stats operativas.
	// Devuelve: idGrupo[0], codigoGrupo[1], estado[2], capacidadMaxima[3],
	//           pendientesMovibles[4], matriculasVigentes[5], cuposDisponibles[6]
	@Query(value = """
			  SELECT
			    g.id_grupo AS idGrupo,
			    g.codigo_grupo AS codigoGrupo,
			    g.estado AS estado,
			    g.capacidad_maxima AS capacidadMaxima,
			    (SELECT COUNT(*) FROM tb_registro r
			      WHERE r.id_grupo = g.id_grupo
			        AND r.estado = 'PRE_REGISTRADO'
			        AND NOT EXISTS (SELECT 1 FROM tb_matricula m WHERE m.id_registro = r.id_registro)
			    ) AS pendientesMovibles,
			    (SELECT COUNT(*) FROM tb_matricula m
			      WHERE m.id_grupo = g.id_grupo AND m.estado = 'VIGENTE') AS matriculasVigentes,
			    GREATEST(g.capacidad_maxima -
			      (SELECT COUNT(*) FROM tb_matricula m
			        WHERE m.id_grupo = g.id_grupo AND m.estado = 'VIGENTE'), 0) AS cuposDisponibles
			  FROM tb_grupo g
			  WHERE g.id_curso_campania = :idCursoCampania
			  ORDER BY g.codigo_grupo ASC
			""", nativeQuery = true)
	List<Object[]> groupsForRebalance(@Param("idCursoCampania") Integer idCursoCampania);

	// Para creación automática de grupos: busca el mayor número correlativo GRUPO-NNN
	@Query(value = """
			  SELECT g.codigo_grupo
			  FROM tb_grupo g
			  WHERE g.id_curso_campania = :idCursoCampania
			    AND g.codigo_grupo LIKE :patron
			  ORDER BY g.codigo_grupo DESC
			  LIMIT 1
			""", nativeQuery = true)
	String findMaxCodigoAutoByPattern(@Param("idCursoCampania") Integer idCursoCampania, @Param("patron") String patron);

}
