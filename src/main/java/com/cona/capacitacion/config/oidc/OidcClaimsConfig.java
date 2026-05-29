package com.cona.capacitacion.config.oidc;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.IUsuarioRepository;
/*
@Configuration
public class OidcClaimsConfig {

    @Bean
    public OAuth2TokenCustomizer<JwtEncodingContext> tokenCustomizer(IUsuarioRepository usuarioRepo) {
        return context -> {
            if (OidcParameterNames.ID_TOKEN.equals(context.getTokenType().getValue())) {
                String username = context.getPrincipal().getName();

                Usuario usuario = usuarioRepo.findByUsername(username)
                        .orElseThrow(() -> new IllegalStateException("Usuario no encontrado para OIDC"));

                Persona persona = usuario.getPersona();

                context.getClaims().claim("preferred_username", usuario.getUsername());
                context.getClaims().claim("email", usuario.getCorreo());
                context.getClaims().claim("given_name", persona != null ? persona.getNombres() : "");
                context.getClaims().claim("family_name", persona != null ? persona.getApellidos() : "");
            }
        };
    }
}
*/