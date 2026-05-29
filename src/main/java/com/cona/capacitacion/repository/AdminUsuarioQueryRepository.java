package com.cona.capacitacion.repository;

import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import com.cona.capacitacion.model.Usuario;

public interface AdminUsuarioQueryRepository extends Repository<Usuario, Integer> {

	@Query(value = """
			SELECT
			  u.id_usuario              AS idUsuario,
			  p.id_persona              AS idPersona,
			  p.dni                     AS dni,
			  p.nombres                 AS nombres,
			  p.apellidos               AS apellidos,
			  p.telefono                AS telefono,
			  u.correo                  AS correo,
			  u.estado                  AS estado,
			  COALESCE(docs.doc_count, 0) AS docCount,
			  CASE WHEN b.id_documento IS NULL THEN 0 ELSE 1 END AS tieneBoleta,
			  b.estado_revision         AS boletaEstado,
			  
			  
			CAST(
			  GREATEST(
			    COALESCE(regs.max_reg, TIMESTAMP('1900-01-01 00:00:00')),
			    COALESCE(docs.max_doc, TIMESTAMP('1900-01-01 00:00:00')),
			    u.date_create
			  ) AS DATETIME
			) AS ultimaActividad
			  
			  
			FROM tb_usuario u
			LEFT JOIN tb_persona p ON p.id_persona = u.id_persona

			LEFT JOIN (
			  SELECT d.id_persona,
			         COUNT(*) AS doc_count,
			         MAX(d.date_create) AS max_doc
			  FROM tb_documento d
			  WHERE d.estado_revision != 'ELIMINADO'
			  GROUP BY d.id_persona
			) docs ON docs.id_persona = p.id_persona

			LEFT JOIN (
			  SELECT r.id_usuario,
			         MAX(r.date_create) AS max_reg
			  FROM tb_registro r
			  GROUP BY r.id_usuario
			) regs ON regs.id_usuario = u.id_usuario

			LEFT JOIN (
			  SELECT d1.*
			  FROM tb_documento d1
			  JOIN tb_tipo_documento td ON td.id_tipo_documento = d1.id_tipo_documento
			  JOIN (
			     SELECT d.id_persona, MAX(d.date_create) AS max_date
			     FROM tb_documento d
			     JOIN tb_tipo_documento t ON t.id_tipo_documento = d.id_tipo_documento
			     WHERE t.descripcion = 'BOLETA DE PAGO'
			       AND d.estado_revision != 'ELIMINADO'
			     GROUP BY d.id_persona
			  ) x ON x.id_persona = d1.id_persona AND x.max_date = d1.date_create
			  JOIN tb_tipo_documento td2 ON td2.id_tipo_documento = d1.id_tipo_documento
			  WHERE td2.descripcion = 'BOLETA DE PAGO'
			    AND d1.estado_revision != 'ELIMINADO'
			) b ON b.id_persona = p.id_persona

			WHERE u.rol = 'CLIENTE'
			ORDER BY ultimaActividad DESC
			""", nativeQuery = true)
	List<IAdminUsuarioResumenProjection> listarResumen();
}