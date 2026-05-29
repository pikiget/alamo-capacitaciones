package com.cona.capacitacion.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class SessionAuthFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();

        // ── Rutas que NO requieren sesión ─────────────────────────
        if (isPublica(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        // ── Rutas /api/** → verificar sesión ──────────────────────
        if (path.startsWith("/api/")) {
            HttpSession session = request.getSession(false);
            Object usuarioId = (session != null) ? session.getAttribute("usuarioId") : null;

            if (usuarioId == null) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write("{\"ok\":false,\"message\":\"No autenticado\"}");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isPublica(String path) {
        return path.equals("/login")
            || path.equals("/")
            || path.startsWith("/primer-acceso")
            || path.startsWith("/css/")
            || path.startsWith("/js/")
            || path.startsWith("/img/")
            || path.startsWith("/uploads/")
            || path.equals("/favicon.ico")
            // APIs públicas
            || path.startsWith("/api/login/")
            || path.startsWith("/api/ubigeo/public/")
            || path.startsWith("/api/password-reset/")
            || path.startsWith("/api/sms-n8n/")
            // Webhooks de Álamo RRHH (autenticados por X-Alamo-Token)
            || path.startsWith("/api/alamo/");
    }
}