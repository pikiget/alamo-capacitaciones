package com.cona.capacitacion.service;

import com.cona.capacitacion.model.AuditoriaPassword;
import com.cona.capacitacion.model.PasswordResetToken;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.IAuditoriaPasswordRepository;
import com.cona.capacitacion.repository.IPasswordResetTokenRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.correo.SendGridEmailService;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private static final int TOKEN_EXPIRA_MINUTOS = 30;

    private final IUsuarioRepository              usuarioRepo;
    private final IPasswordResetTokenRepository   tokenRepo;
    private final IAuditoriaPasswordRepository    auditoriaRepo;
    private final SendGridEmailService            sendGrid;
    private final MoodleClient                    moodleClient;

    // ── 1. SOLICITAR RESET ────────────────────────────────────────
    @Transactional
    public void solicitarReset(String correo, HttpServletRequest request) {

        String ip = obtenerIp(request);

        var usuarioOpt = usuarioRepo.findByCorreo(correo.trim().toLowerCase());
        
        // ✅ Ahora sí informa si no existe
        if (usuarioOpt.isEmpty()) {
            throw new IllegalArgumentException("No encontramos una cuenta con ese correo");
        }
        

        Usuario usuario = usuarioOpt.get();
        if (usuario.getEstado() == Usuario.Estado.INACTIVO) {
            throw new IllegalArgumentException("Esta cuenta está inactiva. Contacta al administrador");
        }

        // Invalidar tokens anteriores
        tokenRepo.invalidarTodosDelUsuario(usuario.getIdUsuario());

        // Código de 8 chars que el usuario escribe (ej: "A3F7B2E1")
        byte[] bytes = new byte[4];
        new SecureRandom().nextBytes(bytes);
        String codigo = HexFormat.of().formatHex(bytes).toUpperCase(); // 8 chars

        PasswordResetToken prt = PasswordResetToken.builder()
            .usuario(usuario)
            .token(codigo)
            .expiraEn(LocalDateTime.now().plusMinutes(TOKEN_EXPIRA_MINUTOS))
            .usado(false)
            .ipSolicitante(ip)
            .build();
        tokenRepo.save(prt);

        registrarAuditoria(usuario, "RESET_SOLICITADO", correo, ip,
            obtenerUserAgent(request), "Código generado, expira en " + TOKEN_EXPIRA_MINUTOS + " min");

        String asunto = "Código de recuperación – CONAFOVICER";
        String cuerpo = construirEmailReset(usuario, codigo);
        try {
            sendGrid.enviarEmailConResultado("SEGUIMIENTO", correo.trim(), asunto, cuerpo);
        } catch (Exception e) {
            System.err.println("[PasswordReset] Error enviando email: " + e.getMessage());
        }
    }

    // ── 2. VALIDAR CÓDIGO ─────────────────────────────────────────
    @Transactional
    public Usuario validarToken(String codigo, HttpServletRequest request) {

        String ip = obtenerIp(request);
        var prtOpt = tokenRepo.findByToken(codigo.toUpperCase().trim());

        if (prtOpt.isEmpty()) {
            throw new IllegalArgumentException("Código inválido. Verifica que lo copiaste correctamente");
        }

        PasswordResetToken prt = prtOpt.get();

        if (prt.isUsado()) {
            registrarAuditoria(prt.getUsuario(), "TOKEN_INVALIDO", null, ip,
                obtenerUserAgent(request), "Código ya utilizado");
            throw new IllegalArgumentException("Este código ya fue utilizado");
        }

        if (LocalDateTime.now().isAfter(prt.getExpiraEn())) {
            registrarAuditoria(prt.getUsuario(), "TOKEN_EXPIRADO", null, ip,
                obtenerUserAgent(request), "Código expirado");
            throw new IllegalArgumentException("El código ha expirado. Solicita uno nuevo");
        }

        return prt.getUsuario();
    }

    // ── 3. CAMBIAR CONTRASEÑA ─────────────────────────────────────
    @Transactional
    public void cambiarPassword(String codigo, String nuevaPassword, HttpServletRequest request) {

        String ip = obtenerIp(request);
        PasswordResetToken prt = tokenRepo.findByToken(codigo.toUpperCase().trim())
            .orElseThrow(() -> new IllegalArgumentException("Código inválido"));

        if (!prt.estaVigente()) {
            registrarAuditoria(prt.getUsuario(), "TOKEN_EXPIRADO", null, ip,
                obtenerUserAgent(request), "Intento con código expirado/usado");
            throw new IllegalArgumentException("Código expirado o ya utilizado");
        }

        if (nuevaPassword == null || nuevaPassword.trim().length() < 8) {
            throw new IllegalArgumentException("La contraseña debe tener mínimo 8 caracteres");
        }

	    // 1. Sincronizar con Moodle primero
	    moodleClient.syncPasswordFromPlataforma(prt.getUsuario(), nuevaPassword);
        
        Usuario usuario = prt.getUsuario();
        usuario.setContra(nuevaPassword.trim());
        usuario.setPasswordConfirmada(true);
        usuario.setPasswordTemporal(false);
        usuario.setDateUpdate(LocalDateTime.now());
        usuarioRepo.save(usuario);

        prt.setUsado(true);
        tokenRepo.save(prt);

        registrarAuditoria(usuario, "RESET_COMPLETADO", usuario.getCorreo(), ip,
            obtenerUserAgent(request), "Contraseña restablecida correctamente");
    }

    // ── HELPERS ───────────────────────────────────────────────────
    private void registrarAuditoria(Usuario usuario, String accion,
                                    String correo, String ip,
                                    String userAgent, String detalle) {
        auditoriaRepo.save(AuditoriaPassword.builder()
            .usuario(usuario)
            .correo(correo != null ? correo : usuario.getCorreo())
            .accion(accion)
            .ip(ip)
            .userAgent(userAgent)
            .detalle(detalle)
            .build());
    }

    private String obtenerIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isBlank()) {
            return ip.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private String obtenerUserAgent(HttpServletRequest request) {
        String ua = request.getHeader("User-Agent");
        return ua != null ? ua.substring(0, Math.min(ua.length(), 500)) : null;
    }

    private String construirEmailReset(Usuario usuario, String codigo) {
        String nombre = "";
        if (usuario.getPersona() != null && usuario.getPersona().getNombres() != null) {
            nombre = usuario.getPersona().getNombres().split(" ")[0];
        }
        return """
            Hola %s,
            
            Recibimos una solicitud para restablecer la contraseña de tu cuenta en la
            Plataforma de Capacitaciones de CONAFOVICER.
            
            Tu código de verificación es:
            
                %s
            
            Ingresa este código en la página de inicio de sesión para continuar.
            Es válido por %d minutos.
            
            Si no solicitaste este cambio, ignora este correo. Tu contraseña no cambiará.
            
            ─────────────────────────────────────
            Oficina de Capacitaciones – CONAFOVICER
            Este es un mensaje automático, no respondas a este correo.
            """.formatted(nombre.isBlank() ? "usuario" : nombre, codigo, TOKEN_EXPIRA_MINUTOS);
    }
    
	@Transactional
	public void cambiarPasswordLogueado(Integer idUsuario, String passwordActual, String passwordNueva, HttpServletRequest request) {
		
		Usuario usuario = usuarioRepo.findById(idUsuario) .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado"));

		// Validar contraseña actual (texto plano por ahora)
		if (!passwordActual.equals(usuario.getContra())) {
			registrarAuditoria(usuario, "TOKEN_INVALIDO", usuario.getCorreo(), obtenerIp(request), obtenerUserAgent(request), "Contraseña actual incorrecta");
			throw new IllegalArgumentException("La contraseña actual es incorrecta");
		}

		if (passwordNueva.equals(passwordActual)) {
			throw new IllegalArgumentException("La nueva contraseña debe ser diferente a la actual");
		}

	    // 1. Sincronizar con Moodle primero
	    moodleClient.syncPasswordFromPlataforma(usuario, passwordNueva);
		
	    // 2. Si Moodle respondió OK, recién guardar localmente
		usuario.setContra(passwordNueva);
		usuario.setPasswordConfirmada(true);
		usuario.setPasswordTemporal(false);
		usuario.setDateUpdate(LocalDateTime.now());
		usuarioRepo.save(usuario);

		registrarAuditoria(usuario, "CAMBIO_MANUAL", usuario.getCorreo(), obtenerIp(request), obtenerUserAgent(request), "Cambio de contraseña desde el panel");
	}
}