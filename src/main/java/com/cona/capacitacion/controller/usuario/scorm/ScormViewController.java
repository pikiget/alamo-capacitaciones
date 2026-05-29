package com.cona.capacitacion.controller.usuario.scorm;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;


@Controller
@RequiredArgsConstructor
public class ScormViewController {

    private final WebSessionUtil web;

    @GetMapping("/cursos-scorm")
    public String cursosScormView(HttpSession session) {
        Integer uid = web.getUserId(session);
        if (uid == null) {
            web.invalidate(session);
            return web.redirectToLogin("/cursos-scorm");
        }
        return "usuario/cursosScorm";
    }
}
