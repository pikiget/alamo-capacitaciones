package com.cona.capacitacion.controller.admin.usuario;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cona.capacitacion.controller.admin.sse.AdminSseBus;
import com.cona.capacitacion.controller.admin.sse.AdminSseEvent;
import com.cona.capacitacion.model.Cargo;
import com.cona.capacitacion.model.Usuario.Estado;
import com.cona.capacitacion.repository.AdminUsuarioQueryRepository;
import com.cona.capacitacion.repository.ICargoRepository;
import com.cona.capacitacion.repository.IDistritoRepository;
import com.cona.capacitacion.repository.IPersonaRepository;
import com.cona.capacitacion.repository.IProvinciaRepository;
import com.cona.capacitacion.repository.IRegistroRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/usuarios")
@RequiredArgsConstructor
public class AdminUsuarioController {

    private final WebSessionUtil web;
    private final IUsuarioRepository usuarioRepo;
    private final IPersonaRepository personaRepo;
    private final IRegistroRepository registroRepo;
    private final IProvinciaRepository provinciaRepo;
    private final IDistritoRepository distritoRepo;
    private final AdminUsuarioQueryRepository adminQueryRepo;
    private final AdminSseBus sse;
    private final ICargoRepository cargoRepo;
    
    // ── DTOs ─────────────────────────────────────────────────────

    public record UsuarioResumenDTO(
            Integer idUsuario, Integer idPersona, String dni,
            String nombres, String apellidos, String correo, String telefono,
            String estado, Integer docCount, Boolean tieneBoleta,
            String boletaEstado, LocalDateTime ultimaActividad) {}

    public record UsuarioDetalleDTO(
            Integer idUsuario, Integer idPersona, String dni,
            String nombres, String apellidos, String correo, String telefono,
            String sexo, Integer idProvincia, Integer idDistrito,
            LocalDate fechaNacimiento, String estadoCivil, String direccion,
            String nivelEducativo, Integer idCargo, String estado,
            LocalDateTime dateCreate, LocalDateTime dateUpdate,
            String userCreate, String userUpdate) {}

    public record UsuarioUpdateRequest(
            String correo, String nombres, String apellidos, String telefono,
            String sexo, Integer idProvincia, Integer idDistrito,
            LocalDate fechaNacimiento, String estadoCivil,
            String direccion, String nivelEducativo, Integer idCargo) {}

    public record UsuarioUpdateResponse(
            Integer idUsuario, Integer idPersona, String dni,
            String nombres, String apellidos, String correo, String telefono,
            String sexo, Integer idProvincia, Integer idDistrito,
            LocalDate fechaNacimiento, String estadoCivil,
            String direccion, String nivelEducativo, Integer idCargo) {}

    public record ToggleEstadoResponse(String estado) {}

    public record RegistroUsuarioDTO(
            Integer idRegistro, String campania, String curso,
            LocalDateTime fecha, String estado) {}

    public record CargoOptionDTO(Integer idCargo, String descripcion) {}
    
    // ── Endpoints ────────────────────────────────────────────────

    // 1) LISTADO RESUMEN
    @GetMapping("/resumen")
    public ResponseEntity<?> resumen(HttpSession session) {
        if (!web.isAdmin(session))
            return ResponseEntity.status(403).body("No autorizado");

        var list = adminQueryRepo.listarResumen().stream()
            .map(p -> new UsuarioResumenDTO(
                p.getIdUsuario(), p.getIdPersona(), p.getDni(),
                p.getNombres(), p.getApellidos(), p.getCorreo(), p.getTelefono(),
                p.getEstado(), p.getDocCount(),
                p.getTieneBoleta() != null && p.getTieneBoleta() == 1,
                p.getBoletaEstado(),
                p.getUltimaActividad() != null ? p.getUltimaActividad().toLocalDateTime() : null))
            .toList();

        return ResponseEntity.ok(list);
    }

    // 2) DETALLE
    @GetMapping("/{idUsuario}")
    public ResponseEntity<?> detalle(@PathVariable Integer idUsuario, HttpSession session) {
        if (!web.isAdmin(session))
            return ResponseEntity.status(403).body("No autorizado");

        var uOpt = usuarioRepo.findById(idUsuario);
        if (uOpt.isEmpty()) return ResponseEntity.notFound().build();
        var u = uOpt.get();
        var p = u.getPersona();

        var dto = new UsuarioDetalleDTO(
            u.getIdUsuario(),
            p != null ? p.getIdPersona() : null,
            p != null ? p.getDni() : null,
            p != null ? p.getNombres() : null,
            p != null ? p.getApellidos() : null,
            u.getCorreo(),
            p != null ? p.getTelefono() : null,
            p != null ? p.getSexo() : null,
            p != null && p.getProvincia() != null ? p.getProvincia().getIdProvincia() : null,
            p != null && p.getDistrito() != null ? p.getDistrito().getIdDistrito() : null,
            p != null ? p.getFechaNacimiento() : null,
            p != null ? p.getEstadoCivil() : null,
            p != null ? p.getDireccion() : null,
            p != null ? p.getNivelEducativo() : null,
            p != null && p.getCargo() != null ? p.getCargo().getIdCargo() : null,		
            u.getEstado() != null ? u.getEstado().name() : "ACTIVO",
            u.getDateCreate(), u.getDateUpdate(),
            u.getUserCreate(), u.getUserUpdate());

        return ResponseEntity.ok(dto);
    }

    // 3) UPDATE
    @PutMapping("/{idUsuario}")
    public ResponseEntity<?> actualizar(
            @PathVariable Integer idUsuario,
            @RequestBody UsuarioUpdateRequest req,
            HttpSession session) {
        if (!web.isAdmin(session))
            return ResponseEntity.status(403).body("No autorizado");

        var uOpt = usuarioRepo.findById(idUsuario);
        if (uOpt.isEmpty()) return ResponseEntity.notFound().build();
        var u = uOpt.get();

        if (req.correo() != null && !req.correo().isBlank()) {
            if (!req.correo().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
                return ResponseEntity.badRequest().body("Correo inválido");
            u.setCorreo(req.correo().trim());
        }

        var p = u.getPersona();
        
        if (p != null) {
            if (req.nombres() != null)   p.setNombres(req.nombres().trim());
            if (req.apellidos() != null) p.setApellidos(req.apellidos().trim());

            if (req.telefono() != null) {
                String tel = req.telefono().trim();
                if (!tel.isBlank() && !tel.matches("^\\d{6,15}$"))
                    return ResponseEntity.badRequest().body("Teléfono inválido");
                p.setTelefono(tel);
            }

            if (req.sexo() != null) p.setSexo(req.sexo().trim());

            if (req.idProvincia() != null) {
                var prov = provinciaRepo.findById(req.idProvincia()).orElse(null);
                p.setProvincia(prov);
                if (req.idDistrito() == null) p.setDistrito(null);
            }

            if (req.idDistrito() != null) {
                var dist = distritoRepo.findById(req.idDistrito()).orElse(null);
                p.setDistrito(dist);
            }

            if (req.fechaNacimiento() != null) p.setFechaNacimiento(req.fechaNacimiento());
            if (req.estadoCivil() != null)     p.setEstadoCivil(req.estadoCivil().trim());
            if (req.direccion() != null)       p.setDireccion(req.direccion().trim());
            if (req.nivelEducativo() != null)  p.setNivelEducativo(req.nivelEducativo().trim());

			if (req.idCargo() != null) {
				var cargo = cargoRepo.findById(req.idCargo()).orElse(null);
				p.setCargo(cargo);
			} else {
				p.setCargo(null);
			}

			personaRepo.save(p);
        }

        u.setDateUpdate(LocalDateTime.now());
        Object adminUser = session.getAttribute("usuarioId");
        u.setUserUpdate(adminUser != null ? adminUser.toString() : "ADMIN");
        usuarioRepo.save(u);

        var p2 = u.getPersona();
        var resp = new UsuarioUpdateResponse(
        	    u.getIdUsuario(),
        	    p2 != null ? p2.getIdPersona() : null,
        	    p2 != null ? p2.getDni() : null,
        	    p2 != null ? p2.getNombres() : null,
        	    p2 != null ? p2.getApellidos() : null,
        	    u.getCorreo(),
        	    p2 != null ? p2.getTelefono() : null,
        	    p2 != null ? p2.getSexo() : null,
        	    p2 != null && p2.getProvincia() != null ? p2.getProvincia().getIdProvincia() : null,
        	    p2 != null && p2.getDistrito() != null ? p2.getDistrito().getIdDistrito() : null,
        	    p2 != null ? p2.getFechaNacimiento() : null,
        	    p2 != null ? p2.getEstadoCivil() : null,
        	    p2 != null ? p2.getDireccion() : null,
        	    p2 != null ? p2.getNivelEducativo() : null,
        	    p2 != null && p2.getCargo() != null ? p2.getCargo().getIdCargo() : null
        );

        sse.publish(new AdminSseEvent(
            "usuario.changed", "USUARIO", "UPDATED",
            OffsetDateTime.now(), web.getUserId(session),
            Map.of("idUsuario", idUsuario)));

        return ResponseEntity.ok(resp);
    }

	@GetMapping("/cargos")
	public ResponseEntity<?> listarCargos(HttpSession session) {
		if (!web.isAdmin(session))
			return ResponseEntity.status(403).body("No autorizado");

		var list = cargoRepo.findAll().stream()
				.sorted(Comparator.comparing(Cargo::getDescripcion, String.CASE_INSENSITIVE_ORDER))
				.map(c -> new CargoOptionDTO(c.getIdCargo(), c.getDescripcion())).toList();

		return ResponseEntity.ok(list);
	}

    // 4) TOGGLE ESTADO
    @PostMapping("/{idUsuario}/toggle-estado")
    public ResponseEntity<?> toggleEstado(@PathVariable Integer idUsuario, HttpSession session) {
        if (!web.isAdmin(session))
            return ResponseEntity.status(403).body("No autorizado");

        var uOpt = usuarioRepo.findById(idUsuario);
        if (uOpt.isEmpty()) return ResponseEntity.notFound().build();
        var u = uOpt.get();

        var nuevo = (u.getEstado() == Estado.ACTIVO) ? Estado.INACTIVO : Estado.ACTIVO;
        u.setEstado(nuevo);
        u.setDateUpdate(LocalDateTime.now());

        Object adminUser = session.getAttribute("usuarioId");
        u.setUserUpdate(adminUser != null ? adminUser.toString() : "ADMIN");
        usuarioRepo.save(u);

        sse.publish(new AdminSseEvent(
            "usuario.changed", "USUARIO", "TOGGLED",
            OffsetDateTime.now(), web.getUserId(session),
            Map.of("idUsuario", idUsuario, "estado", nuevo.name())));

        return ResponseEntity.ok(new ToggleEstadoResponse(nuevo.name()));
    }

    // 5) REGISTROS POR USUARIO
    @GetMapping("/{idUsuario}/registros")
    public ResponseEntity<?> registros(@PathVariable Integer idUsuario, HttpSession session) {
        if (!web.isAdmin(session))
            return ResponseEntity.status(403).body("No autorizado");

        var uOpt = usuarioRepo.findById(idUsuario);
        if (uOpt.isEmpty()) return ResponseEntity.notFound().build();

        var regs = registroRepo.findByUsuario_IdUsuarioOrderByDateCreateDesc(idUsuario);

        var dto = regs.stream()
            .map(r -> new RegistroUsuarioDTO(
                r.getIdRegistro(),
                r.getCampania() != null ? String.valueOf(r.getCampania().getCodigoCampania()) : "—",
                r.getCursoCampania() != null && r.getCursoCampania().getCurso() != null
                    ? String.valueOf(r.getCursoCampania().getCurso().getNombreCurso()) : "—",
                r.getDateCreate(),
                r.getEstado() != null ? r.getEstado().name() : "—"))
            .toList();

        return ResponseEntity.ok(dto);
    }
}