package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.EmpresaActividad;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface IEmpresaActividadRepository extends JpaRepository<EmpresaActividad, Integer> {
    List<EmpresaActividad> findByEmpresaIdEmpresaOrderByDateCreateAsc(Integer idEmpresa);
    Optional<EmpresaActividad> findByEmpresaIdEmpresaAndActividad(Integer idEmpresa, String actividad);
}
