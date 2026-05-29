package com.cona.capacitacion.controller.usuario;

import com.cona.capacitacion.dto.CertificadoVistaDto;

import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.service.usuarioportal.MisCertificadosService;
import com.cona.capacitacion.web.util.WebSessionUtil;
import java.net.MalformedURLException;

import java.util.List;
import org.springframework.core.io.Resource;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class MisCertificadosController {

	private final IUsuarioRepository usuarioRepo;
	private final WebSessionUtil web;
    private final MisCertificadosService misCertificadosService;

    @GetMapping("/mis-certificados")
    public String misCertificados(HttpSession session, Model model) {
        Integer uid = web.getUserId(session);

        if (uid == null) {
            web.invalidate(session);
            return web.redirectToLogin("/mis-certificados");
        }

        Usuario usuario = usuarioRepo.findById(uid).orElse(null);
        if (usuario == null) {
            web.invalidate(session);
            return web.redirectToLogin("/mis-certificados");
        }

        Persona persona = usuario.getPersona();

        List<CertificadoVistaDto> certificadosCapeco = List.of();
        List<CertificadoVistaDto> certificadosScorm = List.of();

        if (persona != null && persona.getDni() != null && !persona.getDni().isBlank()) {
            certificadosCapeco = misCertificadosService.listarCertificadosCapeco(persona.getDni());
        }

        certificadosScorm = misCertificadosService.listarCertificadosScorm(uid);

        model.addAttribute("certificadosCapeco", certificadosCapeco);
        model.addAttribute("certificadosScorm", certificadosScorm);
        model.addAttribute("mostrarTabScorm", !certificadosScorm.isEmpty());

        return "usuario/misCertificados";
    }
	

    @GetMapping("/mis-certificados/descargar/{origen}/{id}")
    public ResponseEntity<Resource> descargar(
            @PathVariable String origen,
            @PathVariable Integer id,
            HttpSession session
    ) throws MalformedURLException {

        Usuario usuario = obtenerUsuarioSesion(session);
        if (usuario == null) return ResponseEntity.status(401).build();

        return misCertificadosService.serveCertificado(origen, id, "attachment", usuario);
    }

    @GetMapping("/mis-certificados/ver/{origen}/{id}")
    public ResponseEntity<Resource> ver(
            @PathVariable String origen,
            @PathVariable Integer id,
            HttpSession session
    ) throws MalformedURLException {

        Usuario usuario = obtenerUsuarioSesion(session);
        if (usuario == null) return ResponseEntity.status(401).build();

        return misCertificadosService.serveCertificado(origen, id, "inline", usuario);
    }

    private Usuario obtenerUsuarioSesion(HttpSession session) {
        Integer uid = web.getUserId(session);
        if (uid == null) return null;
        return usuarioRepo.findById(uid).orElse(null);
    }
    
}
