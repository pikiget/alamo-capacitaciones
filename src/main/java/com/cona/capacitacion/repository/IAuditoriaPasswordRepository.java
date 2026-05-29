// ── IAuditoriaPasswordRepository.java ────────────────────────────
package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.AuditoriaPassword;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface IAuditoriaPasswordRepository extends JpaRepository<AuditoriaPassword, Long> {

    List<AuditoriaPassword> findByUsuario_IdUsuarioOrderByFechaDesc(Integer idUsuario);
}