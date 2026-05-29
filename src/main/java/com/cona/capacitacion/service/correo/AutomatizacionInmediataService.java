package com.cona.capacitacion.service.correo;

import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Service;

import com.cona.capacitacion.model.Documento;
import com.cona.capacitacion.model.Matricula;
import com.cona.capacitacion.model.NotificacionEnvio.TipoNotificacion;
import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.model.Registro;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.IMatriculaRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.cona.capacitacion.model.Matricula;

@Service
@RequiredArgsConstructor
public class AutomatizacionInmediataService {

    private static final String SENDER_CAPACITACION = "SEGUIMIENTO";

    private final NotificacionEnvioService notificacionEnvioService;
    private final IUsuarioRepository usuarioRepo;
    private final IMatriculaRepository matriculaRepo;
    
    public void notificarConfirmacionRegistro(Usuario usuario) {

        if (!usuarioValidoParaCorreo(usuario)) {
            return;
        }

        Persona persona = usuario.getPersona();

        String nombres = obtenerNombres(persona);
        String correo = usuario.getCorreo();

        String asunto = "Confirmación de registro en la plataforma de capacitación";

        String cuerpo = """
                🎉 ¡Felicitaciones, compañero(a) %s! 😃

                Su cuenta ha sido registrada correctamente en la plataforma de capacitación. ✅

                A partir de ahora podrá ingresar con su DNI y la contraseña que registró.

                📌 Le recomendamos revisar sus datos personales y mantenerse atento(a) a los procesos de inscripción disponibles.

                Si realiza una preinscripción a algún curso, recuerde que deberá completar los documentos solicitados para continuar con la validación correspondiente.

                Atentamente,
                Equipo de Capacitación
                """.formatted(nombres);

        String dedupeKey = "CONFIRMACION_REGISTRO:usuario:" + usuario.getIdUsuario();

        notificacionEnvioService.enviarEmailInmediato(
                TipoNotificacion.CONFIRMACION_REGISTRO,
                SENDER_CAPACITACION,
                correo,
                asunto,
                cuerpo,
                false,
                usuario,
                null,
                null,
                "USUARIO",
                usuario.getIdUsuario(),
                dedupeKey
        );
        
    }

    public void notificarConfirmacionPrimerAcceso(Usuario usuario) {

        if (!usuarioValidoParaCorreo(usuario)) {
            return;
        }

        Persona persona = usuario.getPersona();

        String nombres = obtenerNombres(persona);
        String correo = usuario.getCorreo();

        String asunto = "Activación de cuenta en la plataforma de capacitación";

        String cuerpo = """
                ✅ ¡Hola, compañero(a) %s!

                Su cuenta ha sido activada correctamente en la plataforma de capacitación. 🎉

                Desde ahora podrá ingresar con su usuario y la contraseña que ha confirmado.

                📌 Le recomendamos revisar sus datos personales y completar la información solicitada para continuar correctamente con sus procesos de inscripción.

                🔐 Por seguridad, no comparta sus accesos con otras personas.

                Atentamente,
                Equipo de Capacitación
                """.formatted(nombres);

        String dedupeKey = "CONFIRMACION_PRIMER_ACCESO:usuario:" + usuario.getIdUsuario();

        notificacionEnvioService.enviarEmailInmediato(
                TipoNotificacion.CONFIRMACION_PRIMER_ACCESO,
                SENDER_CAPACITACION,
                correo,
                asunto,
                cuerpo,
                false,
                usuario,
                null,
                null,
                "USUARIO",
                usuario.getIdUsuario(),
                dedupeKey
        );
        
    }
    
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notificarConfirmacionMatriculaPorRegistro(Integer idRegistro) {
        matriculaRepo.findByRegistro_IdRegistroAndEstado(idRegistro, Matricula.Estado.VIGENTE)
                .ifPresent(this::notificarConfirmacionMatricula);
    }
    
    public void notificarConfirmacionMatricula(Matricula matricula) {

        if (matricula == null || matricula.getIdMatricula() == null) {
            return;
        }

        Usuario usuario = matricula.getUsuario();

        if (!usuarioValidoParaCorreo(usuario)) {
            return;
        }

        Persona persona = usuario.getPersona();
        Registro registro = matricula.getRegistro();

        String nombres = obtenerNombres(persona);
        String correo = usuario.getCorreo();

        // String codigoMatricula = valorSeguro(matricula.getCodigoMatricula(), "No especificado");
        String inicioClase = formatearFecha(matricula.getInicioClase());
        String terminoClase = formatearFecha(matricula.getTerminoClase());
        String nombreCurso = obtenerNombreCurso(matricula);

        String asunto = "Confirmación de matrícula";

        if (!nombreCurso.isBlank()) {
            asunto = "Confirmación de matrícula - " + nombreCurso;
        }

        String cuerpo = """
                ¡Estimado compañero(a) %s! 😃

                Queremos felicitarlo(a) 🎉 porque actualmente se encuentra matriculado(a) en el curso:

                🎓 Curso: %s
                📅 Inicio de clases: %s
                📅 Término de clases: %s

                📌 Próximamente recibirá las indicaciones correspondientes para el desarrollo de sus clases, enlaces de acceso o información adicional, según corresponda.

                🚀 ¡Le deseamos muchos éxitos en esta nueva capacitación!

                Atentamente,
                Equipo de Capacitación
                """.formatted(
                nombres,
                valorSeguro(nombreCurso, "Curso registrado"),
                inicioClase,
                terminoClase
        );

        String dedupeKey = "CONFIRMACION_MATRICULA:matricula:" + matricula.getIdMatricula();

        notificacionEnvioService.enviarEmailInmediato(
                TipoNotificacion.CONFIRMACION_MATRICULA,
                SENDER_CAPACITACION,
                correo,
                asunto,
                cuerpo,
                false,
                usuario,
                registro,
                matricula,
                "MATRICULA",
                matricula.getIdMatricula(),
                dedupeKey
        );
        
    }
    
    public void notificarDocumentoObservado(Documento documento) {

        if (!documentoValidoParaNotificacion(documento)) {
            return;
        }

        Usuario usuario = obtenerUsuarioPorDocumento(documento);
        if (!usuarioValidoParaCorreo(usuario)) {
            return;
        }

        String observacion = valorSeguro(
                documento.getObservacion(),
                "No se registró una observación específica."
        );

        String estadoRevision = valorSeguro(
                documento.getEstadoRevision(),
                "OBSERVADO"
        );

        String tipoDocumento = obtenerTipoDocumento(documento);
        String nombres = obtenerNombres(usuario.getPersona());
        String correo = usuario.getCorreo();

        String asunto = "Observación sobre documento enviado";

        String accion = obtenerAccionSegunEstadoDocumento(estadoRevision);

        String cuerpo = """
                ⚠️ ¡ALERTA, compañero(a) %s!

                Le informamos que su documentación 📄 presenta observaciones que impiden continuar con el proceso de validación.

                📄 Documento observado: %s

                ❌ Posibles observaciones:
                📸 Imagen borrosa o poco visible
                📄 Documento incompleto
                🪪 Falta enviar algún documento solicitado
                ❌ Información no legible o incorrecta

                💬 Le pedimos, por favor, volver a subir la documentación corregida a la plataforma para poder continuar con su proceso de inscripción 📝.

                🚀 ¡Quedamos atentos a su respuesta para ayudarle!

                Atentamente,
                Equipo de Capacitación
                """.formatted(
                nombres,
                tipoDocumento
        );

        String dedupeKey = "DOCUMENTO_OBSERVADO:documento:" + documento.getIdDocumento();

        notificacionEnvioService.enviarEmailInmediato(
                TipoNotificacion.DOCUMENTO_OBSERVADO,
                SENDER_CAPACITACION,
                correo,
                asunto,
                cuerpo,
                false,
                usuario,
                null,
                null,
                "DOCUMENTO",
                documento.getIdDocumento(),
                dedupeKey
        );
        
    }
    
    public void notificarConfirmacionInscripcion(Registro registro) {

        if (registro == null || registro.getIdRegistro() == null) {
            return;
        }

        Usuario usuario = registro.getUsuario();

        if (!usuarioValidoParaCorreo(usuario)) {
            return;
        }

        Persona persona = usuario.getPersona();

        String nombres = obtenerNombres(persona);
        String correo = usuario.getCorreo();

        String nombreCurso = obtenerNombreCurso(registro);
        // String campania = obtenerCampania(registro);

        String asunto = "Inscripción registrada";

        if (!nombreCurso.isBlank()) {
            asunto = "Inscripción registrada - " + nombreCurso;
        }

        String cuerpo = """
                🎉 ¡Felicitaciones, compañero(a) %s! 😃

                Su preinscripción se ha registrado correctamente. ✅

                📝 Curso: %s

                📞 El siguiente paso es esperar la llamada de uno de nuestros asesores dentro de los próximos 2 días hábiles.

                La comunicación se realizará desde nuestros números de atención:

                📱 966 450 444
                📱 906 556 407

                💬 En caso de no recibir la llamada dentro de ese plazo, puede escribirnos a cualquiera de los números indicados anteriormente para ayudarle a verificar el estado de su preinscripción.

                Atentamente,
                Equipo de Capacitación
                """.formatted(
                nombres,
                valorSeguro(nombreCurso, "Curso registrado")
        );

        String dedupeKey = "SOLICITUD_DOCUMENTOS:registro:" + registro.getIdRegistro();

        notificacionEnvioService.enviarEmailInmediato(
                TipoNotificacion.SOLICITUD_DOCUMENTOS,
                SENDER_CAPACITACION,
                correo,
                asunto,
                cuerpo,
                false,
                usuario,
                registro,
                null,
                "REGISTRO",
                registro.getIdRegistro(),
                dedupeKey
        );
        
    }
    
    private boolean usuarioValidoParaCorreo(Usuario usuario) {
        return usuario != null
                && usuario.getIdUsuario() != null
                && usuario.getCorreo() != null
                && !usuario.getCorreo().isBlank();
    }

    private String obtenerNombres(Persona persona) {
        if (persona == null || persona.getNombres() == null || persona.getNombres().isBlank()) {
            return "estimado participante";
        }

        return persona.getNombres().trim();
    }
    
    private String valorSeguro(String valor, String fallback) {
        if (valor == null || valor.isBlank()) {
            return fallback;
        }

        return valor.trim();
    }

    private String formatearFecha(java.time.LocalDate fecha) {
        if (fecha == null) {
            return "Por confirmar";
        }

        return fecha.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }
    
    private String obtenerNombreCurso(Matricula matricula) {

        try {
            if (matricula.getRegistro() != null
                    && matricula.getRegistro().getCursoCampania() != null
                    && matricula.getRegistro().getCursoCampania().getCurso() != null
                    && matricula.getRegistro().getCursoCampania().getCurso().getNombreCurso() != null) {

                return matricula.getRegistro()
                        .getCursoCampania()
                        .getCurso()
                        .getNombreCurso()
                        .trim();
            }
        } catch (Exception e) {
            return "";
        }

        return "";
    }
    
    
    private Usuario obtenerUsuarioPorDocumento(Documento documento) {

        if (documento == null || documento.getPersona() == null || documento.getPersona().getIdPersona() == null) {
            return null;
        }

        return usuarioRepo.findByPersona_IdPersona(documento.getPersona().getIdPersona()).orElse(null);
    }

    private boolean documentoValidoParaNotificacion(Documento documento) {
        return documento != null
                && documento.getIdDocumento() != null
                && documento.getPersona() != null
                && documento.getPersona().getIdPersona() != null;
    }

    private String obtenerTipoDocumento(Documento documento) {

        if (documento == null
                || documento.getTipoDocumento() == null
                || documento.getTipoDocumento().getDescripcion() == null
                || documento.getTipoDocumento().getDescripcion().isBlank()) {
            return "Documento";
        }

        return documento.getTipoDocumento().getDescripcion().trim();
    }
    
    private String obtenerAccionSegunEstadoDocumento(String estadoRevision) {

        if (estadoRevision == null) {
            return "Por favor, ingresa a la plataforma y vuelve a cargar el documento corregido para continuar con tu proceso.";
        }

        String estado = estadoRevision.trim().toUpperCase();

        if ("ELIMINADO".equals(estado)) {
            return "Por favor, ingresa a la plataforma y carga nuevamente el documento correspondiente para continuar con tu proceso.";
        }

        if ("RECHAZADO".equals(estado)) {
            return "Por favor, ingresa a la plataforma y vuelve a cargar el documento corregido para continuar con tu proceso.";
        }

        return "Por favor, revisa la observación indicada e ingresa a la plataforma para regularizar tu documento.";
    }
    
    private String obtenerNombreCurso(Registro registro) {

        try {
            if (registro != null
                    && registro.getCursoCampania() != null
                    && registro.getCursoCampania().getCurso() != null
                    && registro.getCursoCampania().getCurso().getNombreCurso() != null) {

                return registro.getCursoCampania()
                        .getCurso()
                        .getNombreCurso()
                        .trim();
            }
        } catch (Exception e) {
            return "";
        }

        return "";
    }
    
    private String obtenerCampania(Registro registro) {

        try {
            if (registro != null
                    && registro.getCampania() != null) {

                String codigo = registro.getCampania().getCodigoCampania();
                Integer anio = registro.getCampania().getAnio();

                if (codigo != null && !codigo.isBlank() && anio != null) {
                    return codigo.trim() + " - " + anio;
                }

                if (codigo != null && !codigo.isBlank()) {
                    return codigo.trim();
                }

                if (anio != null) {
                    return String.valueOf(anio);
                }
            }
        } catch (Exception e) {
            return "";
        }

        return "";
    }
    
}