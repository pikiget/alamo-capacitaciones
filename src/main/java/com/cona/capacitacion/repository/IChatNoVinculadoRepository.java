package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.ChatNoVinculado;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface IChatNoVinculadoRepository extends JpaRepository<ChatNoVinculado, Long> {

    boolean existsByImapUid(Long imapUid);

    /** Bandeja general por usuario (correos no vinculados identificados). */
    List<ChatNoVinculado> findByIdUsuarioOrderByFechaMensajeDesc(Integer idUsuario);

    /** Bandeja general por registro. */
    List<ChatNoVinculado> findByIdRegistroOrderByFechaMensajeDesc(Integer idRegistro);
}
