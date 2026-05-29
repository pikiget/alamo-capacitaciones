package com.cona.capacitacion.controller.api.empresa;

import com.cona.capacitacion.dto.empresa.EmpresaActividadDto;
import com.cona.capacitacion.dto.empresa.EmpresaActividadRequest;
import com.cona.capacitacion.dto.empresa.EmpresaContactoDto;
import com.cona.capacitacion.dto.empresa.EmpresaContactoRequest;
import com.cona.capacitacion.dto.empresa.EmpresaDetalleDto;
import com.cona.capacitacion.dto.empresa.EmpresaEditRequest;
import com.cona.capacitacion.dto.empresa.EmpresaListadoDto;
import com.cona.capacitacion.dto.empresa.EmpresaResumenDto;
import com.cona.capacitacion.dto.empresa.EmpresaTrabajadorDto;
import com.cona.capacitacion.model.Empresa;
import com.cona.capacitacion.service.empresa.EmpresaService;
import com.cona.capacitacion.web.util.WebSessionUtil;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/empresas")
@RequiredArgsConstructor
public class EmpresaController {

    private final EmpresaService empresaService;
    private final WebSessionUtil web;

    // GET /api/admin/empresas/resumen
    @GetMapping("/resumen")
    public ResponseEntity<?> resumen(HttpSession session) {
        if (!web.isAdmin(session)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        }
        EmpresaResumenDto resumen = empresaService.obtenerResumen();
        return ResponseEntity.ok(resumen);
    }

    // GET /api/admin/empresas/listado
    @GetMapping("/listado")
    public ResponseEntity<?> listado(
            HttpSession session,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "") String ruc,
            @RequestParam(defaultValue = "") String departamento,
            @RequestParam(defaultValue = "") String provincia,
            @RequestParam(defaultValue = "") String distrito,
            @RequestParam(defaultValue = "") String estado,
            @RequestParam(defaultValue = "") String condicion,
            @RequestParam(required = false) Boolean conCorreo,
            @RequestParam(required = false) Boolean conTelefono,
            @RequestParam(required = false) Boolean conRepresentante) {

        if (!web.isAdmin(session)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        }
        Map<String, Object> result = empresaService.obtenerListado(
                page, size, q, ruc, departamento, provincia, distrito,
                estado, condicion, conCorreo, conTelefono, conRepresentante);
        return ResponseEntity.ok(result);
    }

    // GET /api/admin/empresas/{id}/detalle
    @GetMapping("/{id}/detalle")
    public ResponseEntity<?> detalle(@PathVariable Integer id, HttpSession session) {
        if (!web.isAdmin(session)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        }
        EmpresaDetalleDto dto = empresaService.obtenerDetalle(id);
        if (dto == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(dto);
    }

    // GET /api/admin/empresas/{id}/trabajadores
    @GetMapping("/{id}/trabajadores")
    public ResponseEntity<?> trabajadores(@PathVariable Integer id, HttpSession session) {
        if (!web.isAdmin(session)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        }
        try {
            List<EmpresaTrabajadorDto> list = empresaService.obtenerTrabajadores(id);
            return ResponseEntity.ok(list);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        }
    }

    // PUT /api/admin/empresas/{id}/editar
    @PutMapping("/{id}/editar")
    public ResponseEntity<?> editar(
            @PathVariable Integer id,
            @RequestBody EmpresaEditRequest req,
            HttpSession session) {

        if (!web.isAdmin(session)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        }
        if (req == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Datos de edición requeridos");
        }
        try {
            Integer adminId = web.getUserId(session);
            EmpresaDetalleDto dto = empresaService.editarEmpresa(id, req, adminId);
            return ResponseEntity.ok(dto);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        }
    }

    // GET /api/admin/empresas/boleta/{idDocumento}/check
    @GetMapping("/boleta/{idDocumento}/check")
    public ResponseEntity<?> checkBoleta(@PathVariable Integer idDocumento, HttpSession session) {
        if (!web.isAdmin(session)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        }
        try {
            Map<String, Object> result = empresaService.checkDesdeBoletaDato(idDocumento);
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        }
    }

    // POST /api/admin/empresas/boleta/{idDocumento}/crear
    @PostMapping("/boleta/{idDocumento}/crear")
    public ResponseEntity<?> crearDesdeBoleta(@PathVariable Integer idDocumento, HttpSession session) {
        if (!web.isAdmin(session)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        }
        try {
            Integer adminId = web.getUserId(session);
            Empresa empresa = empresaService.crearDesdeBoletaDato(idDocumento, adminId);
            return ResponseEntity.status(HttpStatus.CREATED).body(empresa);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        }
    }

    // POST /api/admin/empresas/boleta/{idDocumento}/actualizar
    @PostMapping("/boleta/{idDocumento}/actualizar")
    public ResponseEntity<?> actualizarDesdeBoleta(@PathVariable Integer idDocumento, HttpSession session) {
        if (!web.isAdmin(session)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        }
        try {
            Integer adminId = web.getUserId(session);
            Empresa empresa = empresaService.actualizarDesdeBoletaDato(idDocumento, adminId);
            return ResponseEntity.ok(empresa);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        }
    }

    // ── Contactos ──────────────────────────────────────────────────────────

    @GetMapping("/{id}/contactos")
    public ResponseEntity<?> listarContactos(@PathVariable Integer id, HttpSession session) {
        if (!web.isAdmin(session)) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        return ResponseEntity.ok(empresaService.listarContactos(id));
    }

    @PostMapping("/{id}/contactos")
    public ResponseEntity<?> agregarContacto(@PathVariable Integer id,
                                              @RequestBody EmpresaContactoRequest req,
                                              HttpSession session) {
        if (!web.isAdmin(session)) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(
                    empresaService.agregarContacto(id, req, web.getUserId(session)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        }
    }

    @PutMapping("/contactos/{idContacto}")
    public ResponseEntity<?> editarContacto(@PathVariable Integer idContacto,
                                             @RequestBody EmpresaContactoRequest req,
                                             HttpSession session) {
        if (!web.isAdmin(session)) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        try {
            return ResponseEntity.ok(empresaService.editarContacto(idContacto, req, web.getUserId(session)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @DeleteMapping("/contactos/{idContacto}")
    public ResponseEntity<?> eliminarContacto(@PathVariable Integer idContacto, HttpSession session) {
        if (!web.isAdmin(session)) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        try {
            empresaService.eliminarContacto(idContacto);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // ── Actividades económicas ─────────────────────────────────────────────

    @GetMapping("/{id}/actividades")
    public ResponseEntity<?> listarActividades(@PathVariable Integer id, HttpSession session) {
        if (!web.isAdmin(session)) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        return ResponseEntity.ok(empresaService.listarActividades(id));
    }

    @PostMapping("/{id}/actividades")
    public ResponseEntity<?> agregarActividad(@PathVariable Integer id,
                                               @RequestBody EmpresaActividadRequest req,
                                               HttpSession session) {
        if (!web.isAdmin(session)) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(
                    empresaService.agregarActividad(id, req, web.getUserId(session)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        }
    }

    @PutMapping("/actividades/{idActividad}")
    public ResponseEntity<?> editarActividad(@PathVariable Integer idActividad,
                                              @RequestBody EmpresaActividadRequest req,
                                              HttpSession session) {
        if (!web.isAdmin(session)) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        try {
            return ResponseEntity.ok(empresaService.editarActividad(idActividad, req, web.getUserId(session)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @DeleteMapping("/actividades/{idActividad}")
    public ResponseEntity<?> eliminarActividad(@PathVariable Integer idActividad, HttpSession session) {
        if (!web.isAdmin(session)) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        try {
            empresaService.eliminarActividad(idActividad);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // ── Eliminar empresa ───────────────────────────────────────────────────

    @DeleteMapping("/{id}")
    public ResponseEntity<?> eliminarEmpresa(@PathVariable Integer id, HttpSession session) {
        if (!web.isAdmin(session)) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        try {
            empresaService.eliminarEmpresa(id, web.getUserId(session));
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // ── Consultar RUC para empresa ─────────────────────────────────────────

    @GetMapping("/{id}/consultar-ruc")
    public ResponseEntity<?> consultarRuc(@PathVariable Integer id, HttpSession session) {
        if (!web.isAdmin(session)) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No autorizado");
        try {
            return ResponseEntity.ok(empresaService.consultarRucParaEmpresa(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body("Error al consultar RUC: " + e.getMessage());
        }
    }
}
