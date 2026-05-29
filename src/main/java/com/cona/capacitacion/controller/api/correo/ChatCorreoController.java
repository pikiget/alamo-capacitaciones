package com.cona.capacitacion.controller.api.correo;

import com.cona.capacitacion.dto.correo.*;
import com.cona.capacitacion.service.correo.chat.ChatCorreoService;
import com.cona.capacitacion.service.correo.chat.ImapSyncService;
import com.cona.capacitacion.web.util.WebSessionUtil;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * API REST para la bandeja de correo integrada en el modal de seguimiento.
 * Base: /api/admin/chat-correo
 *
 * Todos los endpoints requieren sesión (manejado por SessionAuthFilter).
 */
@RestController
@RequestMapping("/api/admin/chat-correo")
@RequiredArgsConstructor
public class ChatCorreoController {

    private final ChatCorreoService chatService;
    private final ImapSyncService   imapSync;
    private final WebSessionUtil    sessionUtil;

    // ── Listar chats de un registro ───────────────────────────────────────────
    @GetMapping("/registro/{idRegistro}")
    public ResponseEntity<List<ChatCorreoDto>> listar(
            @PathVariable Integer idRegistro) {
        return ResponseEntity.ok(chatService.listarChatsPorRegistro(idRegistro));
    }

    // ── Detalle de un chat (marca como leído) ─────────────────────────────────
    @GetMapping("/{idChat}")
    public ResponseEntity<ChatCorreoDto> detalle(
            @PathVariable Integer idChat,
            HttpSession session) {
        Integer idAdmin = sessionUtil.getUserId(session);
        return ResponseEntity.ok(chatService.obtenerDetalle(idChat, idAdmin));
    }

    // ── Enviar correo inicial → crea chat ─────────────────────────────────────
    @PostMapping(value = "/enviar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> enviar(
            @RequestParam("idRegistro")  Integer idRegistro,
            @RequestParam("tipoProceso") String  tipoProceso,
            @RequestParam("asunto")      String  asunto,
            @RequestParam("cuerpo")      String  cuerpo,
            @RequestPart(value = "files", required = false) List<MultipartFile> files,
            HttpSession session) throws IOException {

        Integer idAdmin = sessionUtil.getUserId(session);
        ChatCorreoService.EnvioResult result = chatService.enviarYCrearChat(
            idRegistro, idAdmin, tipoProceso, asunto, cuerpo, files);

        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("status",      "OK");
        body.put("idChat",      result.chat().idChat());
        body.put("estadoEnvio", result.estadoEnvio());
        if (result.errorEnvio() != null) body.put("errorEnvio", result.errorEnvio());
        return ResponseEntity.ok(body);
    }

    // ── Responder dentro de un chat ───────────────────────────────────────────
    @PostMapping(value = "/{idChat}/responder", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ChatMensajeDto> responder(
            @PathVariable Integer idChat,
            @RequestParam("cuerpo") String cuerpo,
            @RequestPart(value = "files", required = false) List<MultipartFile> files,
            HttpSession session) throws IOException {

        Integer idAdmin = sessionUtil.getUserId(session);
        ChatMensajeDto msg = chatService.responder(idChat, idAdmin, cuerpo, files);
        return ResponseEntity.ok(msg);
    }

    // ── Cerrar chat ───────────────────────────────────────────────────────────
    @PostMapping("/{idChat}/cerrar")
    public ResponseEntity<?> cerrar(
            @PathVariable Integer idChat,
            HttpSession session) {
        Integer idAdmin = sessionUtil.getUserId(session);
        chatService.cerrarChat(idChat, idAdmin);
        return ResponseEntity.ok(Map.of("status", "OK"));
    }

    // ── Reabrir chat ──────────────────────────────────────────────────────────
    @PostMapping("/{idChat}/reabrir")
    public ResponseEntity<?> reabrir(
            @PathVariable Integer idChat,
            HttpSession session) {
        Integer idAdmin = sessionUtil.getUserId(session);
        chatService.reabrirChat(idChat, idAdmin);
        return ResponseEntity.ok(Map.of("status", "OK"));
    }

    // ── Sincronización IMAP manual ────────────────────────────────────────────
    @PostMapping("/sincronizar")
    public ResponseEntity<Map<String, Object>> sincronizar() {
        ImapSyncService.SyncResult r = imapSync.sincronizar();
        return ResponseEntity.ok(Map.of(
            "status",       "OK",
            "procesados",   r.procesados(),
            "vinculados",   r.vinculados(),
            "noVinculados", r.noVinculados(),
            "duplicados",   r.duplicados()
        ));
    }

    // ── Descarga de adjunto ───────────────────────────────────────────────────
    @GetMapping("/adjunto/{idAdjunto}")
    public ResponseEntity<byte[]> descargarAdjunto(@PathVariable Integer idAdjunto) throws IOException {
        ChatCorreoService.AdjuntoDescarga adj = chatService.obtenerAdjunto(idAdjunto);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                    "attachment; filename=\"" + adj.filename() + "\"")
            .contentType(MediaType.parseMediaType(adj.contentType()))
            .body(adj.bytes());
    }

    // ── Correos no vinculados del registro ────────────────────────────────────
    @GetMapping("/no-vinculados/{idRegistro}")
    public ResponseEntity<List<ChatNoVinculadoDto>> noVinculados(
            @PathVariable Integer idRegistro) {
        return ResponseEntity.ok(chatService.listarNoVinculados(idRegistro));
    }
}
