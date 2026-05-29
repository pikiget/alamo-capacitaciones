package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.ChatCorreo;
import com.cona.capacitacion.model.EstadoChat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface IChatCorreoRepository extends JpaRepository<ChatCorreo, Integer> {

    /** Todos los chats de un registro, ordenados por último mensaje desc. */
    List<ChatCorreo> findByIdRegistroOrderByFechaUltimoMensajeDesc(Integer idRegistro);

    /** Actualiza metadatos del chat tras un nuevo mensaje. */
    @Modifying
    @Transactional
    @Query("""
        UPDATE ChatCorreo c SET
          c.fechaUltimoMensaje   = :fecha,
          c.ultimoMensajePreview = :preview,
          c.dateUpdate           = :fecha,
          c.userUpdate           = :adminId
        WHERE c.idChat = :idChat
    """)
    void actualizarUltimoMensaje(
        @Param("idChat")   Integer idChat,
        @Param("fecha")    LocalDateTime fecha,
        @Param("preview")  String preview,
        @Param("adminId")  Integer adminId
    );

    @Modifying
    @Transactional
    @Query("UPDATE ChatCorreo c SET c.estado = :estado, c.dateUpdate = NOW() WHERE c.idChat = :idChat")
    void cambiarEstado(@Param("idChat") Integer idChat, @Param("estado") EstadoChat estado);

    @Modifying
    @Transactional
    @Query("UPDATE ChatCorreo c SET c.noLeidosAdmin = c.noLeidosAdmin + 1 WHERE c.idChat = :idChat")
    void incrementarNoLeidos(@Param("idChat") Integer idChat);

    @Modifying
    @Transactional
    @Query("UPDATE ChatCorreo c SET c.noLeidosAdmin = 0 WHERE c.idChat = :idChat")
    void resetNoLeidos(@Param("idChat") Integer idChat);

    @Modifying
    @Transactional
    @Query("UPDATE ChatCorreo c SET c.totalAdjuntos = c.totalAdjuntos + :n WHERE c.idChat = :idChat")
    void incrementarAdjuntos(@Param("idChat") Integer idChat, @Param("n") int n);
}
