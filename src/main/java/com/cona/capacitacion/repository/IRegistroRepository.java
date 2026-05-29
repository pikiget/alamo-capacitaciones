package com.cona.capacitacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.Registro;
import org.springframework.data.domain.Pageable;

@Repository
public interface IRegistroRepository extends JpaRepository<Registro, Integer> {

    // Para obtener el registro por usuario + campaña
    Optional<Registro> findByUsuario_IdUsuarioAndCampania_IdCampania(Integer idUsuario, Integer idCampania);  
    
    // Si quieres también validar existencia previa:
    boolean existsByUsuario_IdUsuarioAndCampania_IdCampania(Integer idUsuario, Integer idCampania);
    
    
    @Modifying
    @Query("DELETE FROM Registro r WHERE r.idRegistro = :idRegistro")
    void deleteByIdRegistro(@Param("idRegistro") Integer idRegistro);
    
    
    // Para el panel de usuario
    List<Registro> findByUsuario_IdUsuarioOrderByDateCreateDesc(Integer idUsuario);
    
    @Query(value = "CALL sp_listar_clientes_registro_v2()", nativeQuery = true)
    List<Object[]> listarClientesRegistro();
    
    
	// Para asignaciones automaticas

    @Query(value = """
			  SELECT r.id_registro
			  FROM tb_registro r
			  WHERE r.id_curso_campania = :idCursoCampania
			    AND r.id_grupo IS NULL
			  ORDER BY r.id_registro ASC
			""", nativeQuery = true)
	List<Integer> findUnassignedIdsByCursoCampania(@Param("idCursoCampania") int idCursoCampania, Pageable pageable);

	@Modifying(flushAutomatically = true, clearAutomatically = false)
	@Query(value = """
			  UPDATE tb_registro
			  SET id_grupo = :idGrupo
			  WHERE id_registro IN (:ids)
			    AND id_grupo IS NULL
			""", nativeQuery = true)
	int assignGrupoToRegistros(@Param("idGrupo") int idGrupo, @Param("ids") List<Integer> ids);

	@Modifying(flushAutomatically = true, clearAutomatically = false)
	@Query(value = """
			  UPDATE tb_registro
			  SET id_grupo = :idGrupo
			  WHERE id_registro = :idRegistro
			    AND id_grupo IS NULL
			""", nativeQuery = true)
	int assignGrupoToRegistro(@Param("idRegistro") int idRegistro, @Param("idGrupo") int idGrupo);
	
	
	
	// Para reasignacion con dos o más grupos

	// 1) Tomar IDs movibles desde un grupo (SAFE)
	// Guard: solo PRE_REGISTRADO sin seguimiento iniciado y SIN matrícula existente.
	@Query(value = """
			  SELECT r.id_registro
			  FROM tb_registro r
			  INNER JOIN tb_seguimiento s ON s.id_registro = r.id_registro
			  WHERE r.id_curso_campania = :idCursoCampania
			    AND r.id_grupo = :idGrupoFrom
			    AND r.estado = 'PRE_REGISTRADO'
			    AND r.date_update IS NULL
			    AND s.fecha_llamada IS NULL
			    AND s.condicion_llamada IS NULL
			    AND s.observacion IS NULL
			    AND s.date_update IS NULL
			    AND s.etapa = 'NUEVO'
			    AND s.ultimo_contacto_dt IS NULL
			    AND s.ultimo_evento_tipo IS NULL
			    AND NOT EXISTS (
			      SELECT 1 FROM tb_matricula m WHERE m.id_registro = r.id_registro
			    )
			  ORDER BY r.id_registro DESC
			""", nativeQuery = true)
	List<Integer> pickMoviblesFromGrupo(@Param("idCursoCampania") int idCursoCampania, @Param("idGrupoFrom") int idGrupoFrom, Pageable pageable);

	// 3) Tomar IDs de TODOS los PRE_REGISTRADO de un grupo (FORZADO)
	// Guard: nunca mover registros que ya tienen matrícula.
	@Query(value = """
			  SELECT r.id_registro
			  FROM tb_registro r
			  WHERE r.id_curso_campania = :idCursoCampania
			    AND r.id_grupo = :idGrupoFrom
			    AND r.estado = 'PRE_REGISTRADO'
			    AND NOT EXISTS (
			      SELECT 1 FROM tb_matricula m WHERE m.id_registro = r.id_registro
			    )
			  ORDER BY r.id_registro DESC
			""", nativeQuery = true)
	List<Integer> pickAllFromGrupo(@Param("idCursoCampania") int idCursoCampania,
			@Param("idGrupoFrom") int idGrupoFrom, Pageable pageable);

	// 2) Mover IDs de un grupo a otro (con guard: id_grupo actual = from)
	@Modifying(flushAutomatically = true, clearAutomatically = false)
	@Query(value = """
			  UPDATE tb_registro
			  SET id_grupo = :idGrupoTo
			  WHERE id_registro IN (:ids)
			    AND id_grupo = :idGrupoFrom
			""", nativeQuery = true)
	int moveRegistrosGrupo(@Param("idGrupoFrom") int idGrupoFrom, @Param("idGrupoTo") int idGrupoTo, @Param("ids") List<Integer> ids);

	// Asignar grupo a un registro de forma forzada (sin guard de NULL).
	// Usar cuando el registro ya tiene grupo asignado y necesita cambiarse por cupo.
	@Modifying(flushAutomatically = true, clearAutomatically = false)
	@Query(value = """
			  UPDATE tb_registro
			  SET id_grupo = :idGrupo
			  WHERE id_registro = :idRegistro
			""", nativeQuery = true)
	int assignGrupoToRegistroForzado(@Param("idRegistro") int idRegistro, @Param("idGrupo") int idGrupo);

	// Devuelve IDs de registros PRE_REGISTRADO sin matrícula de un grupo específico.
	// Utilizado por GrupoCupoService para reubicar pendientes al cerrar un grupo.
	@Query(value = """
			  SELECT r.id_registro
			  FROM tb_registro r
			  WHERE r.id_grupo = :idGrupo
			    AND r.estado = 'PRE_REGISTRADO'
			    AND NOT EXISTS (
			      SELECT 1 FROM tb_matricula m WHERE m.id_registro = r.id_registro
			    )
			  ORDER BY r.id_registro ASC
			""", nativeQuery = true)
	List<Integer> findPendientesSinMatriculaByGrupo(@Param("idGrupo") int idGrupo, Pageable pageable);

}