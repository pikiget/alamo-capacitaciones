package com.cona.capacitacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cona.capacitacion.model.NotificacionEnvio;
import com.cona.capacitacion.model.NotificacionEnvio.EstadoNotificacion;
import com.cona.capacitacion.model.NotificacionEnvio.TipoNotificacion;

public interface INotificacionEnvioRepository extends JpaRepository<NotificacionEnvio, Integer> {

    boolean existsByDedupeKey(String dedupeKey);

    Optional<NotificacionEnvio> findByDedupeKey(String dedupeKey);

    List<NotificacionEnvio> findByUsuario_IdUsuarioOrderByDateCreateDesc(Integer idUsuario);

    List<NotificacionEnvio> findByRegistro_IdRegistroOrderByDateCreateDesc(Integer idRegistro);

    List<NotificacionEnvio> findByMatricula_IdMatriculaOrderByDateCreateDesc(Integer idMatricula);

    List<NotificacionEnvio> findByEstadoOrderByDateCreateAsc(EstadoNotificacion estado);

    List<NotificacionEnvio> findByTipoNotificacionOrderByDateCreateDesc(TipoNotificacion tipoNotificacion);

    boolean existsByTipoNotificacionAndUsuario_IdUsuario(
            TipoNotificacion tipoNotificacion,
            Integer idUsuario
    );

    boolean existsByTipoNotificacionAndRegistro_IdRegistro(
            TipoNotificacion tipoNotificacion,
            Integer idRegistro
    );

    boolean existsByTipoNotificacionAndMatricula_IdMatricula(
            TipoNotificacion tipoNotificacion,
            Integer idMatricula
    );
}