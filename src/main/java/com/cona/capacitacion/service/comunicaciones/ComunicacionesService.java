package com.cona.capacitacion.service.comunicaciones;

import com.cona.capacitacion.dto.comunicaciones.*;
import com.cona.capacitacion.dto.comunicaciones.ComunicacionesFiltrosDto.*;
import com.cona.capacitacion.repository.comunicaciones.ComunicacionesRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ComunicacionesService {

    private final ComunicacionesRepository repo;

    public ComunicacionRegistroPageDto listarRegistros(ComunicacionRegistroFiltroRequest filtro) {
        return repo.listarRegistros(filtro);
    }

    public ComunicacionesFiltrosDto obtenerFiltros() {
        Integer campaniaActivaId = repo.campaniaActivaId();
        return new ComunicacionesFiltrosDto(
                campaniaActivaId,
                repo.listarCampanias(),
                repo.listarCursos(),
                repo.listarAnios(),
                List.of("PRE_REGISTRADO", "APROBADO", "RECHAZADO"),
                repo.listarEtapas(),
                repo.listarProcedencias(),
                List.of("SMS", "CORREO", "AUTO", "CHAT"),
                List.of("PENDIENTE", "ENVIANDO", "ENVIADO", "CONFIRMADO", "ERROR", "FALLO"),
                repo.listarResponsables()
        );
    }

    public List<GrupoOptionDto> obtenerGrupos(Integer idCampania, Integer idCurso) {
        return repo.listarGrupos(idCampania, idCurso);
    }

    public List<ComunicacionItemResumenDto> obtenerHistorialCanal(Integer idRegistro, String canal) {
        return switch (canal.toUpperCase()) {
            case "SMS"    -> repo.historialSms(idRegistro);
            case "CORREO" -> repo.historialCorreo(idRegistro);
            case "AUTO"   -> repo.historialAuto(idRegistro);
            case "ERROR"  -> repo.historialError(idRegistro);
            default       -> List.of();
        };
    }

    public ComunicacionDetalleDto obtenerDetalleMensaje(String origen, Long idOrigen) {
        try {
            return switch (origen.toUpperCase()) {
                case "SMS"          -> repo.detalleSms(idOrigen);
                case "CORREO"       -> repo.detalleCorreo(idOrigen);
                case "NOTIFICACION" -> repo.detalleNotificacion(idOrigen);
                default             -> null;
            };
        } catch (EmptyResultDataAccessException e) {
            return null;
        }
    }
}
