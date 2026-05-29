package com.cona.capacitacion.controller.auth;

import com.cona.capacitacion.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/password-reset")
@RequiredArgsConstructor
public class PasswordResetController {

    private final PasswordResetService passwordResetService;

    @PostMapping("/solicitar")
    public ResponseEntity<?> solicitar(
            @RequestParam("correo") String correo,
            HttpServletRequest request) {

        if (correo == null || correo.isBlank()) {
            return ResponseEntity.badRequest()
                .body(Map.of("ok", false, "message", "Ingresa tu correo electrónico"));
        }

        try {
            passwordResetService.solicitarReset(correo.trim(), request);
            return ResponseEntity.ok(Map.of(
                "ok", true,
                "message", "Código enviado. Revisa tu correo y carpeta de spam"
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(Map.of("ok", false, "message", e.getMessage()));
        }
    }

    @PostMapping("/validar")
    public ResponseEntity<?> validar(
            @RequestParam("codigo") String codigo,
            HttpServletRequest request) {

        try {
            var usuario = passwordResetService.validarToken(codigo, request);
            return ResponseEntity.ok(Map.of(
                "ok", true,
                "message", "Código válido",
                "correo", usuario.getCorreo()
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(Map.of("ok", false, "message", e.getMessage()));
        }
    }

    @PostMapping("/cambiar")
    public ResponseEntity<?> cambiar(
            @RequestParam("codigo")    String codigo,
            @RequestParam("password")  String password,
            @RequestParam("confirmar") String confirmar,
            HttpServletRequest request) {

        if (!password.equals(confirmar)) {
            return ResponseEntity.badRequest()
                .body(Map.of("ok", false, "message", "Las contraseñas no coinciden"));
        }
        if (password.length() < 8) {
            return ResponseEntity.badRequest()
                .body(Map.of("ok", false, "message", "La contraseña debe tener mínimo 8 caracteres"));
        }

        try {
            passwordResetService.cambiarPassword(codigo, password, request);
            return ResponseEntity.ok(Map.of(
                "ok", true,
                "message", "Contraseña actualizada correctamente. Ya puedes iniciar sesión"
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(Map.of("ok", false, "message", e.getMessage()));
        }
    }
}
