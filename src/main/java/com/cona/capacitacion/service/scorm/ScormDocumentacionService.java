package com.cona.capacitacion.service.scorm;

import com.cona.capacitacion.model.Documento;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.IDocumentoRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Calcula dinámicamente el estado documental visual de un usuario.
 * NO persiste este valor — se invoca al momento de construir DTOs de consulta.
 *
 * Criterios:
 *   DOCUMENTOS_COMPLETOS  → DNI aprobado  AND (carnet OR boleta aprobado)
 *   DOCUMENTOS_PENDIENTES → al menos uno de los tres aprobado, pero no completo
 *   SIN_DOCUMENTOS        → ninguno aprobado
 */
@Service
@RequiredArgsConstructor
public class ScormDocumentacionService {

    private final IUsuarioRepository usuarioRepo;
    private final IDocumentoRepository documentoRepo;

    @Transactional(readOnly = true)
    public String calcularEstadoDocumentalVisual(Integer idUsuario) {
        if (idUsuario == null) return "SIN_DOCUMENTOS";

        Usuario usuario = usuarioRepo.findById(idUsuario).orElse(null);
        if (usuario == null || usuario.getPersona() == null) return "SIN_DOCUMENTOS";

        Integer idPersona = usuario.getPersona().getIdPersona();
        List<Documento> aprobados = documentoRepo.findApprovedByPersonaId(idPersona);

        boolean dniAprobado = false;
        boolean carnetAprobado = false;
        boolean boletaAprobada = false;

        for (Documento doc : aprobados) {
            if (doc.getTipoDocumento() == null) continue;
            String desc = doc.getTipoDocumento().getDescripcion();
            if (desc == null) continue;
            String descUp = desc.toUpperCase().trim();

            if (descUp.contains("DNI")) {
                dniAprobado = true;
            } else if (descUp.contains("CARNET") || descUp.contains("CARNÉT")) {
                carnetAprobado = true;
            } else if (descUp.contains("BOLETA")) {
                boletaAprobada = true;
            }
        }

        if (dniAprobado && (carnetAprobado || boletaAprobada)) {
            return "DOCUMENTOS_COMPLETOS";
        }
        if (dniAprobado || carnetAprobado || boletaAprobada) {
            return "DOCUMENTOS_PENDIENTES";
        }
        return "SIN_DOCUMENTOS";
    }
}
