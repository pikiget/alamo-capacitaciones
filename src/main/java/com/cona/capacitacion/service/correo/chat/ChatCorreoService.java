package com.cona.capacitacion.service.correo.chat;

import com.cona.capacitacion.dto.correo.*;
import com.cona.capacitacion.model.*;
import com.cona.capacitacion.repository.*;
import com.cona.capacitacion.service.correo.SendGridEmailService;
import com.cona.capacitacion.dto.correo.EmailAttachment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import java.util.ArrayList;
import java.util.List;


/**
 * Servicio principal del módulo de bandeja de correo.
 * Gestiona: creación de chats, respuestas, consultas y trazabilidad.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ChatCorreoService {

    private final IChatCorreoRepository  chatRepo;
    private final IChatMensajeRepository mensajeRepo;
    private final IChatAdjuntoRepository adjuntoRepo;
    private final IChatNoVinculadoRepository noVinculadoRepo;
    private final SendGridEmailService   sendGrid;
    private final JdbcTemplate          jdbc;

    // ── Constantes ────────────────────────────────────────────────────────────
    private static final String SENDER_KEY = "SEGUIMIENTO";
    private static final DateTimeFormatter FMT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // =========================================================================
    //  RESULTADO DEL ENVÍO (expone estado real de SendGrid al caller)
    // =========================================================================

    public record EnvioResult(ChatCorreoDto chat, String estadoEnvio, String errorEnvio) {
        public boolean enviado() { return "ENVIADO".equals(estadoEnvio); }
    }

    // =========================================================================
    //  ENVIAR CORREO INICIAL → crea chat + mensaje saliente + bitácora
    // =========================================================================

    /**
     * Envía el primer correo de un chat nuevo y crea todas las entidades.
     * También registra en tb_seg_correo_envio (bitácora existente).
     *
     * @return EnvioResult con el chat creado, estadoEnvio (ENVIADO/ERROR) y mensaje de error si aplica
     */
    @Transactional
    public EnvioResult enviarYCrearChat(
            Integer       idRegistro,
            Integer       idAdmin,
            String        tipoProcesoCodigo,
            String        asunto,
            String        cuerpo,
            List<MultipartFile> files) throws IOException {

        if (idRegistro == null) throw new IllegalArgumentException("Falta idRegistro");
        if (cuerpo == null || cuerpo.isBlank()) throw new IllegalArgumentException("El cuerpo no puede estar vacío");

        TipoProceso tipoProceso = TipoProceso.fromCodigo(tipoProcesoCodigo);

        // ── Obtener datos del usuario/registro ────────────────────────────────
        Map<String, Object> datosRegistro = obtenerDatosRegistro(idRegistro);
        String correoUsuario = (String) datosRegistro.get("correo");

        if (correoUsuario == null || correoUsuario.isBlank())
            throw new IllegalArgumentException("El usuario no tiene correo registrado");

        // ── Crear ChatCorreo PRIMERO para obtener el idChat real ──────────────
        // (es necesario incluirlo en el Message-ID antes de enviar el correo)
        String fechaHoy = LocalDateTime.now().format(FMT_DATE);
        String nombreChat = nombreChatFormato(tipoProceso, fechaHoy);

        ChatCorreo chat = ChatCorreo.builder()
            .idRegistro(idRegistro)
            .tipoProceso(tipoProceso)
            .estado(EstadoChat.PENDIENTE_USUARIO)
            .asuntoHilo(asunto != null && !asunto.isBlank() ? asunto : nombreChat)
            .correoUsuario(correoUsuario)
            .fechaUltimoMensaje(LocalDateTime.now())
            .ultimoMensajePreview(preview(cuerpo))
            .userCreate(idAdmin)
            .build();

        chat = chatRepo.save(chat);
        final Integer idChat = chat.getIdChat();

        // ── Generar Message-ID único con el idChat real ───────────────────────
        // IMPORTANTE: este mismo ID se envía en el correo Y se almacena en BD.
        // De esta forma, cuando el usuario responda con In-Reply-To apuntando
        // a este Message-ID, el IMAP sync lo encontrará en tb_chat_mensaje.
        String messageId = generarMessageId(idChat);

        // ── Token de referencia en el cuerpo (respaldo por si el cliente no
        //    conserva el In-Reply-To correctamente) ───────────────────────────
        String cuerpoConToken = cuerpo + "\n\n──────────────────\n[ref:chat-" + idChat + "]";

        // ── Construir headers RFC ─────────────────────────────────────────────
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Message-ID", messageId);

        // ── Preparar adjuntos ─────────────────────────────────────────────────
        List<EmailAttachment> attachments = buildAttachments(files);

        // ── Enviar via SendGrid ───────────────────────────────────────────────
        SendGridEmailService.SendResult sendResult;
        String estadoEnvio;
        String errorEnvio = null;
        try {
            sendResult = sendGrid.enviarEmailConResultado(
                SENDER_KEY, correoUsuario, asunto, cuerpoConToken, false, attachments, headers);
            estadoEnvio = "ENVIADO";
        } catch (Exception e) {
            log.warn("ChatCorreoService: error SendGrid al crear chat: {}", e.getMessage());
            sendResult  = new SendGridEmailService.SendResult(0, null);
            estadoEnvio = "ERROR";
            errorEnvio  = e.getMessage();
        }

        // ── Guardar en bitácora existente (cuerpo original, sin token) ────────
        Long idCorreoEnvio = guardarEnBitacora(idRegistro, idAdmin, correoUsuario, asunto, cuerpo, sendResult, estadoEnvio, errorEnvio);

        // ── Crear ChatMensaje (SALIENTE) ──────────────────────────────────────
        ChatMensaje mensaje = ChatMensaje.builder()
            .idChat(idChat)
            .direccion(ChatMensaje.DireccionMensaje.SALIENTE)
            .remitente("Admin")
            .cuerpoTexto(cuerpo)   // guardamos el cuerpo original, sin el token
            .fechaMensaje(LocalDateTime.now())
            .leidoAdmin(true)
            .messageId(messageId)  // MISMO ID que se envió en el correo
            .idCorreoEnvio(idCorreoEnvio)
            .estadoEnvio("ENVIADO".equals(estadoEnvio)
                ? ChatMensaje.EstadoEnvioMensaje.ENVIADO
                : ChatMensaje.EstadoEnvioMensaje.ERROR)
            .providerId(sendResult.providerId())
            .errorEnvio(errorEnvio)
            .build();

        mensajeRepo.save(mensaje);

        // ── Evento de trazabilidad ────────────────────────────────────────────
        registrarEventoEnvio(idRegistro, idAdmin, tipoProceso, idChat, estadoEnvio);

        // Actualiza último contacto en tb_seguimiento
        actualizarSeguimiento(idRegistro, idAdmin);

        return new EnvioResult(ChatCorreoDto.fromResumen(chat), estadoEnvio, errorEnvio);
    }

    // =========================================================================
    //  RESPONDER DESDE EL CHAT
    // =========================================================================

    @Transactional
    public ChatMensajeDto responder(
            Integer       idChat,
            Integer       idAdmin,
            String        cuerpo,
            List<MultipartFile> files) throws IOException {

        if (cuerpo == null || cuerpo.isBlank()) throw new IllegalArgumentException("El cuerpo no puede estar vacío");

        ChatCorreo chat = chatRepo.findById(idChat)
            .orElseThrow(() -> new IllegalArgumentException("Chat no encontrado: " + idChat));

        if (chat.getEstado() == EstadoChat.CERRADO)
            throw new IllegalStateException("El chat está cerrado. Reabre primero.");

        // ── Obtener el último mensaje del hilo para headers ───────────────────
        Optional<ChatMensaje> ultimoMsg = mensajeRepo.findTopByIdChatOrderByFechaMensajeDesc(idChat);

        String inReplyTo  = ultimoMsg.map(ChatMensaje::getMessageId).orElse(null);
        String references = construirReferences(idChat, inReplyTo);
        String messageId  = generarMessageId(idChat);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Message-ID",  messageId);
        if (inReplyTo != null)  headers.put("In-Reply-To", inReplyTo);
        if (references != null) headers.put("References",  references);

        // ── Token de referencia en el cuerpo (respaldo de trazabilidad) ─────
        String cuerpoConToken = cuerpo + "\n\n──────────────────\n[ref:chat-" + idChat + "]";

        // ── Preparar adjuntos ─────────────────────────────────────────────────
        List<EmailAttachment> attachments = buildAttachments(files);

        // ── Enviar via SendGrid ───────────────────────────────────────────────
        SendGridEmailService.SendResult sendResult;
        String estadoEnvio;
        String errorEnvio = null;
        try {
            sendResult = sendGrid.enviarEmailConResultado(
                SENDER_KEY, chat.getCorreoUsuario(), chat.getAsuntoHilo(),
                cuerpoConToken, false, attachments, headers);
            estadoEnvio = "ENVIADO";
        } catch (Exception e) {
            log.warn("ChatCorreoService: error SendGrid al responder chat={}: {}", idChat, e.getMessage());
            sendResult  = new SendGridEmailService.SendResult(0, null);
            estadoEnvio = "ERROR";
            errorEnvio  = e.getMessage();
        }

        // ── Guardar en bitácora existente (cuerpo original, sin token) ────────
        Long idCorreoEnvio = guardarEnBitacora(
            chat.getIdRegistro(), idAdmin, chat.getCorreoUsuario(),
            chat.getAsuntoHilo(), cuerpo, sendResult, estadoEnvio, errorEnvio);

        // ── Crear ChatMensaje ─────────────────────────────────────────────────
        ChatMensaje msg = ChatMensaje.builder()
            .idChat(idChat)
            .direccion(ChatMensaje.DireccionMensaje.SALIENTE)
            .remitente("Admin")
            .cuerpoTexto(cuerpo)
            .fechaMensaje(LocalDateTime.now())
            .leidoAdmin(true)
            .messageId(messageId)
            .inReplyTo(inReplyTo)
            .referencesHeader(references)
            .idCorreoEnvio(idCorreoEnvio)
            .estadoEnvio("ENVIADO".equals(estadoEnvio)
                ? ChatMensaje.EstadoEnvioMensaje.ENVIADO
                : ChatMensaje.EstadoEnvioMensaje.ERROR)
            .providerId(sendResult.providerId())
            .errorEnvio(errorEnvio)
            .build();

        msg = mensajeRepo.save(msg);

        // ── Actualizar chat ───────────────────────────────────────────────────
        chat.setEstado(EstadoChat.PENDIENTE_USUARIO);
        chat.setFechaUltimoMensaje(msg.getFechaMensaje());
        chat.setUltimoMensajePreview(preview(cuerpo));
        chat.setDateUpdate(LocalDateTime.now());
        chat.setUserUpdate(idAdmin);
        chatRepo.save(chat);

        // ── Trazabilidad ──────────────────────────────────────────────────────
        jdbc.update("""
            INSERT INTO tb_evento_seguimiento
              (id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, fecha_evento, user_create)
            VALUES (?,?,?,?,?,?,?,?,NOW(),?)
            """,
            chat.getIdRegistro(), idAdmin,
            "CORREO_CHAT_RESPUESTA", "CONTACTO", "CORREO", "SALIENTE",
            "ENVIADO".equals(estadoEnvio) ? "ENVIADO" : "FALLO",
            "Respuesta chat#" + idChat + " | " + estadoEnvio,
            idAdmin);

        actualizarSeguimiento(chat.getIdRegistro(), idAdmin);

        List<ChatAdjuntoDto> adjDtos = adjuntoRepo.findByIdMensaje(msg.getIdMensaje())
            .stream().map(ChatAdjuntoDto::from).collect(Collectors.toList());

        return ChatMensajeDto.from(msg, adjDtos);
    }

    // =========================================================================
    //  CONSULTAS
    // =========================================================================

    @Transactional(readOnly = true)
    public List<ChatCorreoDto> listarChatsPorRegistro(Integer idRegistro) {
        return chatRepo.findByIdRegistroOrderByFechaUltimoMensajeDesc(idRegistro)
            .stream().map(ChatCorreoDto::fromResumen).collect(Collectors.toList());
    }

    @Transactional
    public ChatCorreoDto obtenerDetalle(Integer idChat, Integer idAdmin) {
        ChatCorreo chat = chatRepo.findById(idChat)
            .orElseThrow(() -> new IllegalArgumentException("Chat no encontrado: " + idChat));

        // Marcar mensajes entrantes como leídos
        mensajeRepo.marcarEntrantesLeidos(idChat);
        chatRepo.resetNoLeidos(idChat);

        List<ChatMensajeDto> mensajes = mensajeRepo.findByIdChatOrderByFechaMensajeAsc(idChat)
            .stream().map(m -> {
                List<ChatAdjuntoDto> adjs = adjuntoRepo.findByIdMensaje(m.getIdMensaje())
                    .stream().map(ChatAdjuntoDto::from).collect(Collectors.toList());
                return ChatMensajeDto.from(m, adjs);
            }).collect(Collectors.toList());

        return ChatCorreoDto.fromDetalle(chat, mensajes);
    }

    @Transactional(readOnly = true)
    public List<ChatNoVinculadoDto> listarNoVinculados(Integer idRegistro) {
        return noVinculadoRepo.findByIdRegistroOrderByFechaMensajeDesc(idRegistro)
            .stream().map(ChatNoVinculadoDto::from).collect(Collectors.toList());
    }

    // =========================================================================
    //  ESTADO DEL CHAT
    // =========================================================================

    @Transactional
    public void cerrarChat(Integer idChat, Integer idAdmin) {
        chatRepo.cambiarEstado(idChat, EstadoChat.CERRADO);
        ChatCorreo chat = chatRepo.findById(idChat).orElseThrow();
        jdbc.update("""
            INSERT INTO tb_evento_seguimiento
              (id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, fecha_evento, user_create)
            VALUES (?,?,?,?,?,?,?,?,NOW(),?)
            """,
            chat.getIdRegistro(), idAdmin,
            "CORREO_CHAT_CERRADO", "PROCESO", "CORREO", "N_A", "N_A",
            "Chat#" + idChat + " cerrado manualmente", idAdmin);
    }

    @Transactional
    public void reabrirChat(Integer idChat, Integer idAdmin) {
        chatRepo.cambiarEstado(idChat, EstadoChat.ABIERTO);
        ChatCorreo chat = chatRepo.findById(idChat).orElseThrow();
        jdbc.update("""
            INSERT INTO tb_evento_seguimiento
              (id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, fecha_evento, user_create)
            VALUES (?,?,?,?,?,?,?,?,NOW(),?)
            """,
            chat.getIdRegistro(), idAdmin,
            "CORREO_CHAT_REABIERTO", "PROCESO", "CORREO", "N_A", "N_A",
            "Chat#" + idChat + " reabierto manualmente", idAdmin);
    }

    // =========================================================================
    //  ADJUNTO: obtener bytes para descarga
    // =========================================================================

    public record AdjuntoDescarga(String filename, String contentType, byte[] bytes) {}

    public AdjuntoDescarga obtenerAdjunto(Integer idAdjunto) throws IOException {
        ChatAdjunto adj = adjuntoRepo.findById(idAdjunto)
            .orElseThrow(() -> new IllegalArgumentException("Adjunto no encontrado: " + idAdjunto));

        java.nio.file.Path path = java.nio.file.Paths.get(adj.getArchivoPath());
        byte[] bytes = java.nio.file.Files.readAllBytes(path);
        String ct = adj.getContentType() != null ? adj.getContentType() : "application/octet-stream";
        return new AdjuntoDescarga(adj.getFilename(), ct, bytes);
    }

    // =========================================================================
    //  PRIVADOS
    // =========================================================================

    private Map<String, Object> obtenerDatosRegistro(Integer idRegistro) {
        return jdbc.queryForMap("""
            SELECT u.correo,
                   CONCAT(COALESCE(p.nombres,''), ' ', COALESCE(p.apellidos,'')) AS nombre
            FROM tb_registro r
            JOIN tb_usuario u  ON u.id_usuario  = r.id_usuario
            LEFT JOIN tb_persona p ON p.id_persona = u.id_persona
            WHERE r.id_registro = ?
            """, idRegistro);
    }

    private Long guardarEnBitacora(
            Integer idRegistro, Integer idAdmin,
            String correo, String asunto, String cuerpo,
            SendGridEmailService.SendResult sr, String estado, String error) {

        String estadoDB;
        try {
            com.cona.capacitacion.model.SegCorreoEnvio.SegCorreoEstado.valueOf(estado);
            estadoDB = estado;
        } catch (Exception e) {
            estadoDB = "ERROR";
        }

        jdbc.update("""
            INSERT INTO tb_seg_correo_envio
              (id_registro, id_admin, sender_key, correo, asunto, cuerpo, estado, intentos,
               http_status, provider_id, error, date_create, date_envio)
            VALUES (?,?,?,?,?,?,?,1,?,?,?,NOW(),
              CASE WHEN ? = 'ENVIADO' THEN NOW() ELSE NULL END)
            """,
            idRegistro, idAdmin, SENDER_KEY, correo,
            asunto, cuerpo, estadoDB,
            sr.httpStatus(), sr.providerId(), error, estadoDB);

        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void registrarEventoEnvio(Integer idRegistro, Integer idAdmin,
                                       TipoProceso tipoProceso, Integer idChat, String estadoEnvio) {
        String detalle = "Chat#" + idChat + " | " + tipoProceso.name() + " | " + estadoEnvio;
        jdbc.update("""
            INSERT INTO tb_evento_seguimiento
              (id_registro, id_admin, tipo_evento, categoria, canal, direccion, resultado, detalle, fecha_evento, user_create)
            VALUES (?,?,?,?,?,?,?,?,NOW(),?)
            """,
            idRegistro, idAdmin,
            "CORREO_CHAT_ENVIADO", "CONTACTO", "CORREO", "SALIENTE",
            "ENVIADO".equals(estadoEnvio) ? "ENVIADO" : "FALLO",
            detalle, idAdmin);
    }

    private void actualizarSeguimiento(Integer idRegistro, Integer idAdmin) {
        jdbc.update("""
            UPDATE tb_seguimiento
            SET ultimo_contacto_dt = NOW(),
                ultimo_evento_tipo = 'CORREO_CHAT',
                date_update        = NOW(),
                user_update        = ?
            WHERE id_registro = ?
            """, idAdmin, idRegistro);
    }

    private String generarMessageId(Integer idChat) {
        String chatPart = idChat != null ? "chat" + idChat + "." : "chat.";
        return "<" + chatPart + UUID.randomUUID() + "@capa.local>";
    }

    private String construirReferences(Integer idChat, String inReplyTo) {
        List<String> ids = mensajeRepo.findByIdChatOrderByFechaMensajeAsc(idChat)
            .stream()
            .map(ChatMensaje::getMessageId)
            .filter(Objects::nonNull)
            .collect(Collectors.toList());
        if (ids.isEmpty()) return inReplyTo;
        return String.join(" ", ids);
    }

    private String nombreChatFormato(TipoProceso tipo, String fecha) {
        String label = switch (tipo) {
            case SOLICITUD_DOCUMENTOS        -> "SOLICITUD_DOCUMENTOS";
            case ENVIO_ENLACE_ZOOM           -> "ENVIO_ENLACE_ZOOM";
            case RECORDATORIO_NO_CONTESTO    -> "RECORDATORIO_NO_CONTESTO";
            case CONFIRMACION_PREINSCRIPCION -> "CONFIRMACION_PREINSCRIPCION";
            case SEGUIMIENTO_GENERAL         -> "SEGUIMIENTO_GENERAL";
            default                          -> "OTRO";
        };
        return label + " - " + fecha;
    }

    private String preview(String texto) {
        if (texto == null) return "";
        String clean = texto.replaceAll("\\s+", " ").trim();
        return clean.length() > 200 ? clean.substring(0, 200) + "…" : clean;
    }

    private List<EmailAttachment> buildAttachments(List<MultipartFile> files) throws IOException {
        if (files == null || files.isEmpty()) return List.of();
        List<EmailAttachment> result = new ArrayList<>();
        for (MultipartFile f : files) {
            if (f == null || f.isEmpty()) continue;
            String name = f.getOriginalFilename() != null ? f.getOriginalFilename() : "adjunto";
            String ct   = f.getContentType() != null ? f.getContentType() : "application/octet-stream";
            result.add(new EmailAttachment(name, ct, f.getBytes(), "attachment", null));
        }
        return result;
    }
}
