package com.cona.capacitacion.service.usuarioportal;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.cona.capacitacion.dto.CertificadoVistaDto;
import com.cona.capacitacion.model.Campania;
import com.cona.capacitacion.model.Certificado;
import com.cona.capacitacion.model.CertificadoScorm;
import com.cona.capacitacion.model.CursoCampania;
import com.cona.capacitacion.model.CursoScorm;
import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.ICampaniaRepository;
import com.cona.capacitacion.repository.ICertificadoRepository;
import com.cona.capacitacion.repository.ICertificadoScormRepository;
import com.cona.capacitacion.repository.ICursoCampaniaRepository;
import com.cona.capacitacion.repository.ICursoScormRepository;

import lombok.RequiredArgsConstructor;

import java.net.MalformedURLException;
import java.nio.file.Files;

import java.util.Comparator;

@Service
@RequiredArgsConstructor
public class MisCertificadosService {

	private final ICertificadoRepository certificadoRepo;
	private final ICertificadoScormRepository certificadoScormRepo;
	private final ICampaniaRepository campaniaRepo;
	private final ICursoCampaniaRepository cursoCampaniaRepo;
	private final ICursoScormRepository cursoScormRepo;

	@Value("${app.files.certificados-dir}")
	private String certificadosCapecoDir;

	@Value("${app.files.certificados-scorm-dir}")
	private String certificadosScormDir;

	public List<CertificadoVistaDto> listarCertificadosCapeco(String dni) {
		List<Certificado> activos = certificadoRepo.listarActivosPorDni(dni, Certificado.EstadoCertificado.ACTIVO);

		Path baseDir = Paths.get(certificadosCapecoDir).toAbsolutePath().normalize();

		List<CertificadoVistaDto> resultado = new ArrayList<>();

		for (Certificado c : activos) {
			if (!archivoExiste(baseDir, c.getRutaRelativa())) continue;

			CertificadoVistaDto dto = new CertificadoVistaDto();
			dto.setId(c.getIdCertificado());
			dto.setOrigen("CAPECO");
			dto.setArchivo(c.getArchivo());
			dto.setRutaRelativa(c.getRutaRelativa());
			dto.setFechaCarga(c.getFechaCarga());
			dto.setEstadoVisual("Disponible");

			Campania campania = c.getIdCampania() != null ? campaniaRepo.findByIdCampania(c.getIdCampania()).orElse(null) : null;

			dto.setCampaniaTexto(construirCampaniaTexto(campania));
			dto.setNombreCurso(construirNombreCursoDesdeCursoCampania(c.getIdCursoCampania(), null));

			resultado.add(dto);
		}

		resultado.sort(Comparator.comparing(CertificadoVistaDto::getFechaCarga, Comparator.nullsLast(Comparator.reverseOrder())));

		return resultado;
	}

	public ResponseEntity<Resource> serveCertificado(String origen, Integer id, String disposition, Usuario usuario) throws MalformedURLException {

		if (usuario == null || usuario.getPersona() == null) {
			return ResponseEntity.status(403).build();
		}

		Persona persona = usuario.getPersona();

		if ("CAPECO".equalsIgnoreCase(origen) || "CERTIFICADO".equalsIgnoreCase(origen)) {
			Certificado cert = certificadoRepo.findById(id).orElse(null);
			if (cert == null) return ResponseEntity.notFound().build();
			if (cert.getEstado() != Certificado.EstadoCertificado.ACTIVO) return ResponseEntity.notFound().build();
			if (!persona.getDni().equals(cert.getDni())) return ResponseEntity.status(403).build();

			Path baseDir = Paths.get(certificadosCapecoDir).toAbsolutePath().normalize();
			Path filePath = baseDir.resolve(cert.getRutaRelativa()).normalize();

			if (!filePath.startsWith(baseDir)) return ResponseEntity.status(403).build();

			return serveFile(filePath, cert.getArchivo(), disposition);
		}

		if ("SCORM".equalsIgnoreCase(origen)) {
			CertificadoScorm cert = certificadoScormRepo.findById(id).orElse(null);
			if (cert == null) return ResponseEntity.notFound().build();
			if (cert.getEstado() != CertificadoScorm.Estado.EMITIDO) return ResponseEntity.notFound().build();
			if (!cert.getIdUsuario().equals(usuario.getIdUsuario())) return ResponseEntity.status(403).build();

			Path baseDir = Paths.get(certificadosScormDir).toAbsolutePath().normalize();
			Path filePath = Paths.get(cert.getRutaArchivo()).toAbsolutePath().normalize();

			if (!filePath.startsWith(baseDir)) return ResponseEntity.status(403).build();

			return serveFile(filePath, cert.getNombreArchivo(), disposition);
		}

		return ResponseEntity.notFound().build();
	}

	private ResponseEntity<Resource> serveFile(Path filePath, String fileNameLogico, String disposition) throws MalformedURLException {

		if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
			return ResponseEntity.notFound().build();
		}

		Resource resource = new UrlResource(filePath.toUri());
		if (!resource.isReadable()) {
			return ResponseEntity.notFound().build();
		}

		MediaType mediaType = MediaType.APPLICATION_PDF;

		String fileName = fileNameLogico != null && !fileNameLogico.isBlank() ? fileNameLogico : filePath.getFileName().toString();

		return ResponseEntity.ok().contentType(mediaType).header(HttpHeaders.CONTENT_DISPOSITION, disposition + "; filename=\"" + fileName + "\"").body(resource);
	}

	public List<CertificadoVistaDto> listarCertificadosScorm(Integer idUsuario) {
		List<CertificadoScorm> emitidos = certificadoScormRepo.findByIdUsuarioAndEstadoOrderByFechaEmisionDesc(idUsuario, CertificadoScorm.Estado.EMITIDO);

		List<CertificadoVistaDto> resultado = new ArrayList<>();

		for (CertificadoScorm c : emitidos) {
			CursoScorm curso = cursoScormRepo.findById(c.getIdCursoScorm()).orElse(null);

			CertificadoVistaDto dto = new CertificadoVistaDto();
			dto.setId(c.getIdCertificadoScorm());
			dto.setOrigen("SCORM");
			dto.setArchivo(c.getNombreArchivo());
			dto.setFechaCarga(c.getFechaEmision());
			dto.setEstadoVisual("Disponible");
			dto.setCampaniaTexto("Curso SCORM");
			dto.setNombreCurso(curso != null ? curso.getNombre() : "Curso SCORM");

			resultado.add(dto);
		}

		return resultado;
	}

	private boolean archivoExiste(Path baseDir, String rutaRelativa) {
		if (rutaRelativa == null || rutaRelativa.isBlank()) return false;

		try {
			Path filePath = baseDir.resolve(rutaRelativa).normalize();
			return filePath.startsWith(baseDir) && Files.exists(filePath) && Files.isRegularFile(filePath);
		} catch (Exception ex) {
			return false;
		}
	}

	private String construirCampaniaTexto(Campania campania) {
		if (campania == null) return null;

		String codigo = campania.getCodigoCampania();
		int anio = campania.getAnio();

		if (codigo == null || codigo.isBlank()) {
			return String.valueOf(anio);
		}

		return codigo + " " + anio;
	}

	private String construirNombreCursoDesdeCursoCampania(Integer idCursoCampania, String fallback) {
		if (idCursoCampania != null) {
			Optional<CursoCampania> cursoCampaniaOpt = cursoCampaniaRepo.findDetalleByIdCursoCampania(idCursoCampania);

			if (cursoCampaniaOpt.isPresent()) {
				CursoCampania cc = cursoCampaniaOpt.get();
				if (cc.getCurso() != null && cc.getCurso().getNombreCurso() != null && !cc.getCurso().getNombreCurso().isBlank()) {
					return cc.getCurso().getNombreCurso();
				}
			}
		}

		return fallback != null && !fallback.isBlank() ? fallback : null;
	}
}