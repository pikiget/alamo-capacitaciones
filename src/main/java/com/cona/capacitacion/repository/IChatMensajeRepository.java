package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.ChatMensaje;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface IChatMensajeRepository extends JpaRepository<ChatMensaje, Long> {

    /** Mensajes de un chat ordenados cronológicamente. */
    List<ChatMensaje> findByIdChatOrderByFechaMensajeAsc(Integer idChat);

    /** Busca un mensaje por su Message-ID (para vincular respuestas entrantes). */
    Optional<ChatMensaje> findByMessageId(String messageId);

    /**
     * Busca el chat a partir del Message-ID de cualquier mensaje enviado.
     * Útil para asociar respuestas vía In-Reply-To / References.
     */
    @Query("SELECT m.idChat FROM ChatMensaje m WHERE m.messageId = :msgId")
    Optional<Integer> findIdChatByMessageId(@Param("msgId") String msgId);

    /** Verifica duplicados por UID IMAP. */
    boolean existsByImapUid(Long imapUid);

    /** Marcar todos los entrantes de un chat como leídos. */
    @Modifying
    @Transactional
    @Query("""
        UPDATE ChatMensaje m SET m.leidoAdmin = true
        WHERE m.idChat = :idChat AND m.direccion = com.cona.capacitacion.model.ChatMensaje.DireccionMensaje.ENTRANTE
          AND m.leidoAdmin = false
    """)
    void marcarEntrantesLeidos(@Param("idChat") Integer idChat);

    /** Último mensaje del chat para preview. */
    Optional<ChatMensaje> findTopByIdChatOrderByFechaMensajeDesc(Integer idChat);
}
