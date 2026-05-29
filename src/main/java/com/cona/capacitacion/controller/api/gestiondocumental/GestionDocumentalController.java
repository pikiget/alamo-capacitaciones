package com.cona.capacitacion.controller.api.gestiondocumental;

import com.cona.capacitacion.dto.gestiondocumental.GestionDocumentalCertificadoDetalleDto;
import com.cona.capacitacion.dto.gestiondocumental.GestionDocumentalCertificadoResumenDto;
import com.cona.capacitacion.dto.gestiondocumental.GestionDocumentalDocumentoDetalleDto;
import com.cona.capacitacion.dto.gestiondocumental.GestionDocumentalDocumentoResumenDto;
import com.cona.capacitacion.model.Documento;
import com.cona.capacitacion.repository.IDocumentoRepository;
import com.cona.capacitacion.service.DocumentoService;
import com.cona.capacitacion.service.gestiondocumental.GestionDocumentalCertificadoService;
import com.cona.capacitacion.service.gestiondocumental.GestionDocumentalDocumentoService;
import com.cona.capacitacion.web.util.WebSessionUtil;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/admin/gestion-documental")
@RequiredArgsConstructor
public class GestionDocumentalController {

    private final GestionDocumentalDocumentoService docService;
    private final GestionDocumentalCertificadoService certService;
	private final DocumentoService documentoService;
    private final WebSessionUtil web;
	private final IDocumentoRepository documentoRepo;

    // =========================================================================
    // DOCUMENTOS
    // =========================================================================

    @GetMapping("/documentos/resumen")
    public ResponseEntity<?> documentosResumen(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idGrupo,
            @RequestParam(required = false) String estadoRegistro,
            @RequestParam(required = false) String estadoDocumental,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) String telefono,
            @RequestParam(required = false) String fechaDesde,
            @RequestParam(required = false) String fechaHasta,
            @RequestParam(required = false) String tipoFaltante,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

        GestionDocumentalDocumentoResumenDto resumen = docService.obtenerResumen(
                idCampania, idCurso, idGrupo,
                estadoRegistro, estadoDocumental,
                busqueda, telefono,
                fechaDesde, fechaHasta, tipoFaltante);

        return ResponseEntity.ok(resumen);
    }

    @GetMapping("/documentos/listado")
    public ResponseEntity<?> documentosListado(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idGrupo,
            @RequestParam(required = false) String estadoRegistro,
            @RequestParam(required = false) String estadoDocumental,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) String telefono,
            @RequestParam(required = false) String fechaDesde,
            @RequestParam(required = false) String fechaHasta,
            @RequestParam(required = false) String tipoFaltante,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        Map<String, Object> result = docService.obtenerListadoPaginado(
                idCampania, idCurso, idGrupo,
                estadoRegistro, estadoDocumental,
                busqueda, telefono,
                fechaDesde, fechaHasta, tipoFaltante,
                safePage, safeSize);

        return ResponseEntity.ok(result);
    }

    @GetMapping("/documentos/{idPersona}/detalle")
    public ResponseEntity<?> documentosDetalle(
            @PathVariable Integer idPersona,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

        GestionDocumentalDocumentoDetalleDto detalle = docService.obtenerDetalle(idPersona);
        if (detalle == null) return ResponseEntity.notFound().build();

        return ResponseEntity.ok(detalle);
    }

    
	@GetMapping("/documentos/exportar")
	public ResponseEntity<Resource> exportarDocumentos(@RequestParam(required = false) Integer idCampania,
			@RequestParam(required = false) Integer idCurso, @RequestParam(required = false) Integer idGrupo,
			@RequestParam(required = false) String estadoRegistro,
			@RequestParam(required = false) String estadoDocumental, @RequestParam(required = false) String busqueda,
			@RequestParam(required = false) String telefono, @RequestParam(required = false) String fechaDesde,
			@RequestParam(required = false) String fechaHasta, @RequestParam(required = false) String tipoFaltante,
			HttpSession session) {

		if (!web.isAdmin(session))
			return ResponseEntity.status(403).build();

		byte[] excel = docService.exportarExcelDocumentos(idCampania, idCurso, idGrupo, estadoRegistro,
				estadoDocumental, busqueda, telefono, fechaDesde, fechaHasta, tipoFaltante);

		ByteArrayResource resource = new ByteArrayResource(excel);

		return ResponseEntity.ok()
				.contentType(
						MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"gestion-documental-documentos.xlsx\"")
				.contentLength(excel.length).body(resource);
	}
    
    
    // =========================================================================
    // CERTIFICADOS
    // =========================================================================

    @GetMapping("/certificados/resumen")
    public ResponseEntity<?> certificadosResumen(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idGrupo,
            @RequestParam(required = false) String tieneCertificado,
            @RequestParam(required = false) String estadoAcademico,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) String fechaDesde,
            @RequestParam(required = false) String fechaHasta,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

        GestionDocumentalCertificadoResumenDto resumen = certService.obtenerResumen(
                idCampania, idCurso, idGrupo,
                tieneCertificado, estadoAcademico, busqueda, fechaDesde, fechaHasta);

        return ResponseEntity.ok(resumen);
    }

    @GetMapping("/certificados/listado")
    public ResponseEntity<?> certificadosListado(
            @RequestParam(required = false) Integer idCampania,
            @RequestParam(required = false) Integer idCurso,
            @RequestParam(required = false) Integer idGrupo,
            @RequestParam(required = false) String tieneCertificado,
            @RequestParam(required = false) String estadoAcademico,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) String fechaDesde,
            @RequestParam(required = false) String fechaHasta,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        Map<String, Object> result = certService.obtenerListadoPaginado(
                idCampania, idCurso, idGrupo,
                tieneCertificado, estadoAcademico, busqueda, fechaDesde, fechaHasta,
                safePage, safeSize);

        return ResponseEntity.ok(result);
    }

    @GetMapping("/certificados/{idMatricula}/detalle")
    public ResponseEntity<?> certificadosDetalle(
            @PathVariable Integer idMatricula,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).body("No autorizado");

        GestionDocumentalCertificadoDetalleDto detalle = certService.obtenerDetalle(idMatricula);
        if (detalle == null) return ResponseEntity.notFound().build();

        return ResponseEntity.ok(detalle);
    }

    
	@GetMapping("/certificados/exportar")
	public ResponseEntity<Resource> exportarCertificados(@RequestParam(required = false) Integer idCampania,
			@RequestParam(required = false) Integer idCurso, @RequestParam(required = false) Integer idGrupo,
			@RequestParam(required = false) String tieneCertificado, @RequestParam(required = false) String estadoAcademico,
			@RequestParam(required = false) String busqueda, @RequestParam(required = false) String fechaDesde, 
			@RequestParam(required = false) String fechaHasta,
			HttpSession session) {

		if (!web.isAdmin(session))
			return ResponseEntity.status(403).build();

		byte[] excel = certService.exportarExcelCertificados(idCampania, idCurso, idGrupo, tieneCertificado, estadoAcademico, busqueda,
				fechaDesde, fechaHasta);

		ByteArrayResource resource = new ByteArrayResource(excel);

		return ResponseEntity.ok()
				.contentType(
						MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
				.header(HttpHeaders.CONTENT_DISPOSITION,
						"attachment; filename=\"gestion-documental-certificados.xlsx\"")
				.contentLength(excel.length).body(resource);
	}
    
    // =========================================================================
    // DESCARGA / VISTA PREVIA — Certificados (solo ADMIN)
    // =========================================================================

    
    @GetMapping("/documentos/{id}/ver")
    public ResponseEntity<Resource> verDocumento(
            @PathVariable Integer id,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).build();
        return serveDocumentoFile(id, "inline");
    }

    @GetMapping("/documentos/{id}/download")
    public ResponseEntity<Resource> descargarDocumento(
            @PathVariable Integer id,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).build();
        return serveDocumentoFile(id, "attachment");
    }

	private ResponseEntity<Resource> serveDocumentoFile(Integer id, String disposition) {

		Optional<Documento> docOpt = documentoRepo.findById(id);

		if (docOpt.isEmpty()) {
			return ResponseEntity.notFound().build();
		}

		Documento doc = docOpt.get();

		String relativePath = doc.getArchivoPath(); // o doc.getRutaRelativa(), según tu entidad
		if (relativePath == null || relativePath.isBlank()) {
			return ResponseEntity.notFound().build();
		}

		Path filePath;
		try {
			filePath = documentoService.resolveFromRelative(relativePath);
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().build();
		}

		Resource resource = new FileSystemResource(filePath.toFile());
		if (!resource.exists() || !resource.isReadable()) {
			return ResponseEntity.notFound().build();
		}

		MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
		try {
			String detected = Files.probeContentType(filePath);
			if (detected != null) {
				mediaType = MediaType.parseMediaType(detected);
			}
		} catch (Exception ignored) {
		}

		return ResponseEntity.ok().contentType(mediaType).header(HttpHeaders.CONTENT_DISPOSITION,
				disposition + "; filename=\"" + filePath.getFileName().toString() + "\"").body(resource);
	}
    
    
    
    @GetMapping("/certificados/ver/{origen}/{id}")
    public ResponseEntity<Resource> verCertificado(
            @PathVariable String origen,
            @PathVariable Integer id,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).build();
        return serveCertificadoFile(origen, id, "inline");
    }

    @GetMapping("/certificados/descargar/{origen}/{id}")
    public ResponseEntity<Resource> descargarCertificado(
            @PathVariable String origen,
            @PathVariable Integer id,
            HttpSession session) {

        if (!web.isAdmin(session)) return ResponseEntity.status(403).build();
        return serveCertificadoFile(origen, id, "attachment");
    }

    private ResponseEntity<Resource> serveCertificadoFile(String origen, Integer id, String disposition) {
        Path filePath = certService.resolverArchivoCertificado(origen, id);
        if (filePath == null) return ResponseEntity.notFound().build();

        Resource resource = new FileSystemResource(filePath.toFile());
        if (!resource.isReadable()) return ResponseEntity.notFound().build();

        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        try {
            String detected = Files.probeContentType(filePath);
            if (detected != null) mediaType = MediaType.parseMediaType(detected);
        } catch (Exception ignored) {}

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        disposition + "; filename=\"" + filePath.getFileName() + "\"")
                .body(resource);
    }
}
