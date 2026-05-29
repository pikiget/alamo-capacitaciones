package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.ChatAdjunto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface IChatAdjuntoRepository extends JpaRepository<ChatAdjunto, Integer> {

    List<ChatAdjunto> findByIdMensaje(Long idMensaje);
}
