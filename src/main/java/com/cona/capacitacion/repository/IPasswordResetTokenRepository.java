package com.cona.capacitacion.repository;

import com.cona.capacitacion.model.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface IPasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByToken(String token);

    /** Invalida todos los tokens anteriores del usuario antes de crear uno nuevo */
    @Modifying
    @Query("UPDATE PasswordResetToken t SET t.usado = true WHERE t.usuario.idUsuario = :idUsuario AND t.usado = false")
    void invalidarTodosDelUsuario(@Param("idUsuario") Integer idUsuario);
}