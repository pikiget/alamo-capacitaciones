package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.EmpresaContacto;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface IEmpresaContactoRepository extends JpaRepository<EmpresaContacto, Integer> {
    List<EmpresaContacto> findByEmpresaIdEmpresaOrderByDateCreateAsc(Integer idEmpresa);
    Optional<EmpresaContacto> findByEmpresaIdEmpresaAndTipoContactoAndValor(Integer idEmpresa, String tipoContacto, String valor);
}
