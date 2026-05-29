package com.cona.capacitacion.service.correo.chat;

import com.cona.capacitacion.model.*;
import com.cona.capacitacion.repository.*;
import com.cona.capacitacion.web.util.MailInboxProperties;
import jakarta.mail.*;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeUtility;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import java.util.Properties;

import java.util.ArrayList;
import java.util.List;

/**
 * Sincroniza el buzón IMAP y vincula los correos entrantes
 * a los chats existentes o los guarda como no vinculados.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ImapSyncService {

    private final MailInboxProperties inboxProps;
    private final IChatMensajeRepository    mensajeRepo;
    private final IChatCorreoRepository     chatRepo;
    private final IChatAdjuntoRepository    adjuntoRepo;
    private final IChatNoVinculadoRepository noVinculadoRepo;

    @Value("${app.files.chat-adjuntos-dir:C:/cona/repositorio-chat-adjuntos}")
    private String adjuntosBaseDir;

    /** Resultado de una sincronización. */
    public record SyncResult(int procesados, int vinculados, int noVinculados, int duplicados) {}

    @Transactional
    public SyncResult sincronizar() {
        int procesados = 0, vinculados = 0, noVinculados = 0, duplicados = 0;

        Store store = null;
        Folder folder = null;

        try {
            store = conectar();
            folder = store.getFolder(inboxProps.getFolder());
            folder.open(Folder.READ_WRITE);   // READ_WRITE para marcar como leído

            // Obtenemos UIDs con UIDFolder para dedup seguro
            UIDFolder uidFolder = (UIDFolder) folder;
            int total = folder.getMessageCount();
            if (total == 0) return new SyncResult(0, 0, 0, 0);

            // Procesar desde el más viejo al más nuevo (no invertir)
            int inicio = Math.max(1, total - inboxProps.getFetchSize() + 1);
            Message[] messages = folder.getMessages(inicio, total);

            for (Message msg : messages) {
                procesados++;
                try {
                    long uid = uidFolder.getUID(msg);

                    // Dedup: ¿ya procesamos este UID?
                    if (mensajeRepo.existsByImapUid(uid) || noVinculadoRepo.existsByImapUid(uid)) {
                        duplicados++;
                        continue;
                    }

                    String messageId   = limpiarHeader(msg.getHeader("Message-ID"));
                    String inReplyTo   = limpiarHeader(msg.getHeader("In-Reply-To"));
                    String references  = limpiarHeaderMulti(msg.getHeader("References"));
                    String fromStr     = extractFrom(msg.getFrom());
                    String fromEmail   = extractEmail(msg.getFrom());
                    LocalDateTime sent = toLocalDateTime(msg.getSentDate());

                    // Extraer cuerpo antes de intentar vincular (necesario para el
                    // token de referencia [ref:chat-NNN] incrustado en el cuerpo)
                    String cuerpoTexto = extractTexto(msg);
                    String cuerpoHtml  = extractHtml(msg);

                    // ── Intentar vincular a chat ──────────────────────────
                    Optional<Integer> idChatOpt = resolverChat(inReplyTo, references, cuerpoTexto, cuerpoHtml);

                    if (idChatOpt.isPresent()) {
                        Integer idChat = idChatOpt.get();

                        ChatMensaje nuevo = ChatMensaje.builder()
                            .idChat(idChat)
                            .direccion(ChatMensaje.DireccionMensaje.ENTRANTE)
                            .remitente(fromStr)
                            .cuerpoTexto(cuerpoTexto)
                            .cuerpoHtml(cuerpoHtml)
                            .fechaMensaje(sent != null ? sent : LocalDateTime.now())
                            .leidoAdmin(false)
                            .messageId(messageId)
                            .inReplyTo(inReplyTo)
                            .referencesHeader(references)
                            .imapUid(uid)
                            .build();

                        nuevo = mensajeRepo.save(nuevo);

                        // Adjuntos
                        List<ChatAdjunto> adjs = guardarAdjuntos(msg, nuevo.getIdMensaje(), idChat);
                        if (!adjs.isEmpty()) {
                            chatRepo.incrementarAdjuntos(idChat, adjs.size());
                        }

                        // Actualiza chat: estado → PENDIENTE_ADMIN, no leídos, preview
                        ChatCorreo chat = chatRepo.findById(idChat).orElse(null);
                        if (chat != null && chat.getEstado() != EstadoChat.CERRADO) {
                            chat.setEstado(EstadoChat.PENDIENTE_ADMIN);
                        } else if (chat != null) {
                            // Chat cerrado: revivir
                            chat.setEstado(EstadoChat.PENDIENTE_ADMIN);
                        }
                        if (chat != null) {
                            chat.setFechaUltimoMensaje(nuevo.getFechaMensaje());
                            chat.setUltimoMensajePreview(preview(cuerpoTexto));
                            chat.setNoLeidosAdmin(chat.getNoLeidosAdmin() + 1);
                            chat.setDateUpdate(LocalDateTime.now());
                            chatRepo.save(chat);
                        }

                        marcarLeidoImap(msg);
                        vinculados++;

                    } else {
                        // ── No vinculable: bandeja general ─────────────────
                        Integer idUsuario = buscarUsuarioPorCorreo(fromEmail);
                        Integer idRegistro = idUsuario != null ? buscarRegistroActivoPorUsuario(idUsuario) : null;

                        ChatNoVinculado nv = ChatNoVinculado.builder()
                            .correoOrigen(fromEmail != null ? fromEmail : fromStr)
                            .idUsuario(idUsuario)
                            .idRegistro(idRegistro)
                            .asunto(msg.getSubject())
                            .cuerpoTexto(cuerpoTexto)   // reutiliza la extracción anterior
                            .cuerpoHtml(cuerpoHtml)
                            .messageId(messageId)
                            .inReplyTo(inReplyTo)
                            .fechaMensaje(sent != null ? sent : LocalDateTime.now())
                            .imapUid(uid)
                            .leido(false)
                            .build();

                        noVinculadoRepo.save(nv);
                        marcarLeidoImap(msg);
                        noVinculados++;
                    }

                } catch (Exception e) {
                    log.warn("ImapSync: error procesando mensaje uid={}: {}", e.getMessage());
                }
            }

        } catch (Exception e) {
            log.error("ImapSync: error general de conexión IMAP", e);
            throw new RuntimeException("Error sincronizando IMAP: " + e.getMessage(), e);
        } finally {
            cerrarFolder(folder);
            cerrarStore(store);
        }

        log.info("ImapSync: procesados={} vinculados={} noVinculados={} duplicados={}",
                 procesados, vinculados, noVinculados, duplicados);
        return new SyncResult(procesados, vinculados, noVinculados, duplicados);
    }

    // ── Resolución de chat ────────────────────────────────────────────────────

    private static final Pattern REF_TOKEN_PATTERN = Pattern.compile("\\[ref:chat-(\\d+)\\]");

    /**
     * Intenta encontrar a qué chat pertenece un correo entrante.
     * Estrategias en orden de prioridad:
     * 0) Token [ref:chat-NNN] en el cuerpo del mensaje (más fiable: sobrevive
     *    al texto citado incluso si el cliente no preserva headers RFC).
     * 1) Header In-Reply-To comparado contra message_id en tb_chat_mensaje.
     * 2) Header References (todos los IDs separados por espacios).
     */
    private Optional<Integer> resolverChat(String inReplyTo, String references,
                                            String cuerpoTexto, String cuerpoHtml) {
        // 0) Token en cuerpo — estrategia más robusta
        Optional<Integer> porToken = resolverPorToken(cuerpoTexto, cuerpoHtml);
        if (porToken.isPresent()) return porToken;

        // 1) Buscar por In-Reply-To
        if (inReplyTo != null && !inReplyTo.isBlank()) {
            Optional<Integer> found = mensajeRepo.findIdChatByMessageId(inReplyTo.trim());
            if (found.isPresent()) return found;
        }
        // 2) Buscar por cada ID en References
        if (references != null && !references.isBlank()) {
            for (String ref : references.split("\\s+")) {
                ref = ref.trim();
                if (!ref.isEmpty()) {
                    Optional<Integer> found = mensajeRepo.findIdChatByMessageId(ref);
                    if (found.isPresent()) return found;
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Busca el patrón [ref:chat-NNN] en el texto o HTML del correo.
     * El token es insertado por ChatCorreoService en cada correo saliente y
     * permanece en el texto citado cuando el usuario responde.
     */
    private Optional<Integer> resolverPorToken(String texto, String html) {
        String contenido = texto != null && !texto.isBlank() ? texto
                         : (html  != null && !html.isBlank()  ? html : "");
        if (contenido.isBlank()) return Optional.empty();

        Matcher m = REF_TOKEN_PATTERN.matcher(contenido);
        if (m.find()) {
            try {
                int idChat = Integer.parseInt(m.group(1));
                if (chatRepo.existsById(idChat)) return Optional.of(idChat);
            } catch (NumberFormatException ignored) {}
        }
        return Optional.empty();
    }

    // ── JDBC helpers para buscar usuario/registro ─────────────────────────────

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    private Integer buscarUsuarioPorCorreo(String email) {
        if (email == null || email.isBlank()) return null;
        try {
            return jdbc.queryForObject(
                "SELECT id_usuario FROM tb_usuario WHERE correo = ? LIMIT 1",
                Integer.class, email.trim().toLowerCase());
        } catch (Exception e) {
            return null;
        }
    }

    private Integer buscarRegistroActivoPorUsuario(Integer idUsuario) {
        if (idUsuario == null) return null;
        try {
            return jdbc.queryForObject("""
                SELECT r.id_registro FROM tb_registro r
                JOIN tb_campania c ON c.id_campania = r.id_campania
                WHERE r.id_usuario = ? AND c.estado = 'ACTIVA'
                ORDER BY r.date_create DESC LIMIT 1
                """, Integer.class, idUsuario);
        } catch (Exception e) {
            return null;
        }
    }

    // ── Adjuntos ──────────────────────────────────────────────────────────────

    private List<ChatAdjunto> guardarAdjuntos(Part part, Long idMensaje, Integer idChat) {
        List<ChatAdjunto> saved = new ArrayList<>();
        try {
            recopilarAdjuntos(part, idMensaje, idChat, saved);
        } catch (Exception e) {
            log.warn("ImapSync: error extrayendo adjuntos mensaje={}: {}", idMensaje, e.getMessage());
        }
        return saved;
    }

    private void recopilarAdjuntos(Part part, Long idMensaje, Integer idChat, List<ChatAdjunto> out)
            throws MessagingException, IOException {

        if (part.isMimeType("multipart/*")) {
            Multipart mp = (Multipart) part.getContent();
            for (int i = 0; i < mp.getCount(); i++) {
                recopilarAdjuntos(mp.getBodyPart(i), idMensaje, idChat, out);
            }
            return;
        }

        String disposition = part.getDisposition();
        if (Part.ATTACHMENT.equalsIgnoreCase(disposition)) {
            String filename = decodificarFilename(part.getFileName());
            if (filename == null) filename = "adjunto_" + System.currentTimeMillis();

            if (!esExtensionPermitida(filename)) return;

            byte[] bytes = part.getInputStream().readAllBytes();
            String path  = persistirAdjunto(idChat, filename, bytes);
            String ct    = part.getContentType();

            ChatAdjunto adj = ChatAdjunto.builder()
                .idMensaje(idMensaje)
                .filename(filename)
                .contentType(ct != null && ct.contains(";") ? ct.split(";")[0].trim() : ct)
                .tamanio((long) bytes.length)
                .archivoPath(path)
                .build();

            out.add(adjuntoRepo.save(adj));
        }
    }

    private String persistirAdjunto(Integer idChat, String filename, byte[] bytes) throws IOException {
        Path dir = Paths.get(adjuntosBaseDir, String.valueOf(idChat));
        Files.createDirectories(dir);
        String safeName = UUID.randomUUID() + "_" + sanitize(filename);
        Path dest = dir.resolve(safeName);
        Files.write(dest, bytes);
        return dest.toString();
    }

    private boolean esExtensionPermitida(String filename) {
        String lower = filename.toLowerCase();
        return lower.endsWith(".pdf") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
            || lower.endsWith(".png") || lower.endsWith(".docx");
    }

    private String sanitize(String name) {
        return name.replaceAll("[^a-zA-Z0-9._\\-]", "_");
    }

    private String decodificarFilename(String raw) {
        if (raw == null) return null;
        try {
            return MimeUtility.decodeText(raw);
        } catch (Exception e) {
            return raw;
        }
    }

    // ── Extracción de texto ───────────────────────────────────────────────────

    private String extractTexto(Part part) {
        try {
            return doExtractText(part, "text/plain");
        } catch (Exception e) {
            return "";
        }
    }

    private String extractHtml(Part part) {
        try {
            return doExtractText(part, "text/html");
        } catch (Exception e) {
            return null;
        }
    }

    private String doExtractText(Part part, String mimeType) throws MessagingException, IOException {
        if (part.isMimeType(mimeType)) {
            return part.getContent() != null ? part.getContent().toString() : "";
        }
        if (part.isMimeType("multipart/*")) {
            Multipart mp = (Multipart) part.getContent();
            for (int i = 0; i < mp.getCount(); i++) {
                String result = doExtractText(mp.getBodyPart(i), mimeType);
                if (result != null && !result.isBlank()) return result;
            }
        }
        return null;
    }

    // ── Helpers de headers ────────────────────────────────────────────────────

    private String limpiarHeader(String[] values) {
        if (values == null || values.length == 0) return null;
        return values[0].trim();
    }

    private String limpiarHeaderMulti(String[] values) {
        if (values == null || values.length == 0) return null;
        return String.join(" ", values).trim();
    }

    private String extractFrom(Address[] addresses) {
        if (addresses == null || addresses.length == 0) return null;
        if (addresses[0] instanceof InternetAddress ia) {
            String p = ia.getPersonal();
            return (p != null && !p.isBlank()) ? p + " <" + ia.getAddress() + ">" : ia.getAddress();
        }
        return addresses[0].toString();
    }

    private String extractEmail(Address[] addresses) {
        if (addresses == null || addresses.length == 0) return null;
        if (addresses[0] instanceof InternetAddress ia) return ia.getAddress();
        String raw = addresses[0].toString();
        // extrae <email> si existe
        int start = raw.indexOf('<');
        int end   = raw.indexOf('>');
        if (start >= 0 && end > start) return raw.substring(start + 1, end).trim();
        return raw.trim();
    }

    private LocalDateTime toLocalDateTime(java.util.Date date) {
        if (date == null) return null;
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }

    private String preview(String texto) {
        if (texto == null) return "";
        String clean = texto.replaceAll("\\s+", " ").trim();
        return clean.length() > 200 ? clean.substring(0, 200) + "…" : clean;
    }

    // ── IMAP flag ────────────────────────────────────────────────────────────

    private void marcarLeidoImap(Message msg) {
        try {
            msg.setFlag(Flags.Flag.SEEN, true);
        } catch (Exception ignored) {}
    }

    // ── Conexión ─────────────────────────────────────────────────────────────

    private Store conectar() throws MessagingException {
        Properties props = new Properties();
        props.put("mail.store.protocol",      inboxProps.getProtocol());
        props.put("mail.imaps.host",          inboxProps.getHost());
        props.put("mail.imaps.port",          String.valueOf(inboxProps.getPort()));
        props.put("mail.imaps.ssl.enable",    String.valueOf(inboxProps.isSslEnabled()));
        props.put("mail.imaps.connectiontimeout", "15000");
        props.put("mail.imaps.timeout",           "15000");

        Session session = Session.getInstance(props);
        Store store = session.getStore(inboxProps.getProtocol());
        store.connect(inboxProps.getHost(), inboxProps.getPort(),
                      inboxProps.getUsername(), inboxProps.getPassword());
        return store;
    }

    private void cerrarFolder(Folder f) {
        try { if (f != null && f.isOpen()) f.close(true); } catch (Exception ignored) {}
    }

    private void cerrarStore(Store s) {
        try { if (s != null && s.isConnected()) s.close(); } catch (Exception ignored) {}
    }
}
