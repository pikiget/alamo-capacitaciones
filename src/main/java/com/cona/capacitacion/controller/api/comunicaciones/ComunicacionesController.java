package com.cona.capacitacion.controller.api.comunicaciones;

import com.cona.capacitacion.dto.comunicaciones.ComunicacionRegistroFiltroRequest;
import com.cona.capacitacion.service.comunicaciones.ComunicacionesService;
import com.cona.capacitacion.web.util.WebSessionUtil;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/comunicaciones")
@RequiredArgsConstructor
public class ComunicacionesController {

    private final ComunicacionesService service;
    private final WebSessionUtil web;

    private ResponseEntity<?> forbidden() {
        return ResponseEntity.status(403).body(Map.of("error", "Acceso denegado"));
    }

    @PostMapping("/registros")
    public ResponseEntity<?> listarRegistros(
            @RequestBody ComunicacionRegistroFiltroRequest filtro,
            HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        return ResponseEntity.ok(service.listarRegistros(filtro));
    }

    @GetMapping("/filtros")
    public ResponseEntity<?> obtenerFiltros(HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        return ResponseEntity.ok(service.obtenerFiltros());
    }

    @GetMapping("/filtros/grupos")
    public ResponseEntity<?> obtenerGrupos(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer idCurso,
            HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        return ResponseEntity.ok(service.obtenerGrupos(idCampania, idCurso));
    }

    @GetMapping("/registros/{idRegistro}/canal/{canal}")
    public ResponseEntity<?> obtenerHistorialCanal(
            @PathVariable Integer idRegistro,
            @PathVariable String canal,
            HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        return ResponseEntity.ok(service.obtenerHistorialCanal(idRegistro, canal));
    }

    @GetMapping("/mensajes/{origen}/{idOrigen}")
    public ResponseEntity<?> obtenerDetalleMensaje(
            @PathVariable String origen,
            @PathVariable Long idOrigen,
            HttpSession session) {
        if (!web.isAdmin(session)) return forbidden();
        Object detalle = service.obtenerDetalleMensaje(origen, idOrigen);
        if (detalle == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(detalle);
    }
}
