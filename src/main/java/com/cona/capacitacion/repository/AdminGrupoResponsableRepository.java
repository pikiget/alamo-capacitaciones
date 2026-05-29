package com.cona.capacitacion.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.GrupoResponsable;
import com.cona.capacitacion.model.GrupoResponsableId;

import java.util.List;

@Repository
public interface AdminGrupoResponsableRepository extends JpaRepository<GrupoResponsable, GrupoResponsableId> {

	@Query(value = """
			SELECT
			  gr.id_grupo AS idGrupo,
			  gr.id_usuario_admin AS idUsuario,
			  a.nombres AS nombres,
			  a.apellidos AS apellidos,
			  gr.rol AS rol,
			  gr.activo AS activo
			FROM tb_grupo_responsable gr
			INNER JOIN tb_admin a ON a.id_usuario = gr.id_usuario_admin
			WHERE gr.id_grupo IN (:ids)
			ORDER BY gr.id_grupo ASC,
			         CASE gr.rol WHEN 'PRINCIPAL' THEN 0 ELSE 1 END,
			         a.nombres ASC, a.apellidos ASC
			""", nativeQuery = true)
	List<Object[]> responsablesByGrupos(@Param("ids") List<Integer> ids);

	@Modifying
	@Query(value = "DELETE FROM tb_grupo_responsable WHERE id_grupo = :idGrupo", nativeQuery = true)
	void deleteByGrupo(@Param("idGrupo") Integer idGrupo);
}