package com.cona.capacitacion.service;

import com.cona.capacitacion.model.Certificado;
import com.cona.capacitacion.model.TbCargaCertificacion;

import com.cona.capacitacion.model.TbCargaCertificacion.EstadoCarga;
import com.cona.capacitacion.repository.CertificadoMatriculaProjection;
import com.cona.capacitacion.repository.ICampaniaRepository;
import com.cona.capacitacion.repository.ICargaCertificacionRepository;
import com.cona.capacitacion.repository.ICertificadoRepository;
import com.cona.capacitacion.repository.IMatriculaRepository;
import com.cona.capacitacion.repository.IPersonaRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.springframework.transaction.annotation.Transactional;
import java.util.stream.Stream;

@Service
public class CertificacionService {

	private final Path certificadosBaseDir;
	private final ICargaCertificacionRepository auditRepo;
	private final IPersonaRepository personaRepo;

	private final IMatriculaRepository matriculaRepo;
	private final ICampaniaRepository campaniaRepo;
	private final ICertificadoRepository certificadoRepo;
	
	private static final String UNRAR_WINDOWS = "C:\\Program Files\\WinRAR\\UnRAR.exe";
	private static final String UNRAR_LINUX = "unrar";

	private static final Pattern DNI_PATTERN = Pattern.compile("(?<!\\d)(\\d{8})(?!\\d)");

	public CertificacionService(@Value("${app.files.certificados-dir}") String certificadosBaseDir,
			ICargaCertificacionRepository auditRepo, IPersonaRepository personaRepo, IMatriculaRepository matriculaRepo,
			ICampaniaRepository campaniaRepo, ICertificadoRepository certificadoRepo) {
		this.certificadosBaseDir = Path.of(certificadosBaseDir).toAbsolutePath().normalize();
		this.auditRepo = auditRepo;
		this.personaRepo = personaRepo;
		this.matriculaRepo = matriculaRepo;
		this.campaniaRepo = campaniaRepo;
		this.certificadoRepo = certificadoRepo;
	}

	public record ResultadoCarga(String idLote, int totalArchivos, int guardados, int errores,
			List<TbCargaCertificacion> detalleErrores) {
	}

	public record ResultadoIndividual(String idLote, String dni, String archivo, String rutaRelativa, String estado) {
	}

	private record ResultadoGuardadoCertificado(String rutaRelativaFinal, String archivoFinal) {
	}
	
	public ResultadoCarga procesarArchivo(MultipartFile archivo, Integer idCampania, String usuarioCarga) throws IOException {
		if (idCampania == null) {
			throw new IllegalArgumentException("Debe seleccionar una campaña.");
		}

		if (!campaniaRepo.existsByIdCampania(idCampania)) {
			throw new IllegalArgumentException("La campaña seleccionada no existe.");
		}

		String nombre = archivo.getOriginalFilename() != null ? archivo.getOriginalFilename().toLowerCase() : "";

		if (nombre.endsWith(".zip")) {
			return procesarZip(archivo, idCampania, usuarioCarga);
		} else if (nombre.endsWith(".rar")) {
			return procesarRar(archivo, idCampania, usuarioCarga);
		} else {
			throw new IOException("Formato no soportado. Solo se permiten ZIP o RAR.");
		}
	}

	@Transactional
	public ResultadoIndividual procesarCargaIndividual(String dni, Integer idCampania, MultipartFile archivo, String usuarioCarga) throws IOException {

		if (dni == null || !dni.matches("\\d{8}")) {
			throw new IllegalArgumentException("El DNI debe tener 8 dígitos.");
		}

		if (idCampania == null) {
			throw new IllegalArgumentException("Debe seleccionar una campaña.");
		}

		if (!campaniaRepo.existsByIdCampania(idCampania)) {
			throw new IllegalArgumentException("La campaña seleccionada no existe.");
		}

		if (archivo == null || archivo.isEmpty()) {
			throw new IllegalArgumentException("No se recibió ningún archivo.");
		}

		String originalName = archivo.getOriginalFilename() != null ? archivo.getOriginalFilename() : "certificado.pdf";

		if (!originalName.toLowerCase().endsWith(".pdf")) {
			throw new IllegalArgumentException("Solo se permite un archivo PDF.");
		}

		String idLote = UUID.randomUUID().toString();

		TbCargaCertificacion reg = buildReg(idLote, originalName, "INDIVIDUAL", dni, originalName, usuarioCarga);
		reg.setIdCampania(idCampania);

		if (!personaRepo.existsByDni(dni)) {
			reg.setEstado(EstadoCarga.DNI_NO_EXISTE);
			reg.setMotivo("DNI no encontrado en tb_persona");
			auditRepo.save(reg);
			throw new IllegalArgumentException("El DNI ingresado no existe en la base de datos.");
		}

		CertificadoMatriculaProjection matricula;
		try {
			matricula = resolverMatricula(dni, idCampania);
		} catch (IllegalStateException ex) {
			reg.setEstado(EstadoCarga.MATRICULA_DUPLICADA);
			reg.setMotivo(ex.getMessage());
			auditRepo.save(reg);
			throw new IllegalArgumentException("Se encontró más de una matrícula aprobada para el DNI y campaña.");
		}

		if (matricula == null) {
			reg.setEstado(EstadoCarga.MATRICULA_NO_ENCONTRADA);
			reg.setMotivo("No se encontró matrícula aprobada para el DNI en la campaña seleccionada.");
			auditRepo.save(reg);
			throw new IllegalArgumentException(
					"No se encontró matrícula aprobada para el DNI en la campaña seleccionada.");
		}

		completarDatosMatricula(reg, matricula);

		try {
			ResultadoGuardadoCertificado guardado = guardarCertificadoReal(matricula, dni, originalName, archivo.getInputStream(), usuarioCarga);

			reg.setArchivo(guardado.archivoFinal());
			reg.setRutaRelativa(guardado.rutaRelativaFinal());
			reg.setEstado(EstadoCarga.OK);
			auditRepo.save(reg);

			return new ResultadoIndividual(idLote, dni, guardado.archivoFinal(), guardado.rutaRelativaFinal(), reg.getEstado().name());
		} catch (Exception ex) {
			reg.setEstado(EstadoCarga.ERROR);
			reg.setMotivo("Error al guardar: " + ex.getMessage());
			auditRepo.save(reg);
			throw new IOException("No se pudo guardar el certificado individual: " + ex.getMessage(), ex);
		}
	}

	private ResultadoCarga procesarZip(MultipartFile zipFile, Integer idCampania, String usuarioCarga) throws IOException {
		String idLote = UUID.randomUUID().toString();
		String nombreArchivo = zipFile.getOriginalFilename() != null ? zipFile.getOriginalFilename() : "upload.zip";

		List<TbCargaCertificacion> registros = new ArrayList<>();
		Path tempZip = Files.createTempFile("cert_upload_", ".zip");

		try {
			zipFile.transferTo(tempZip.toFile());

			try (ZipFile zf = abrirZip(tempZip.toFile())) {
				Enumeration<ZipArchiveEntry> entries = zf.getEntries();

				while (entries.hasMoreElements()) {
					ZipArchiveEntry entry = entries.nextElement();

					if (entry.isDirectory()) {
						continue;
					}

					String entryName;
					try {
						entryName = entry.getName().replace("\\", "/");
					} catch (Exception ex) {
						TbCargaCertificacion reg = buildReg(idLote, nombreArchivo, "GENERAL", null, "NOMBRE_NO_LEIBLE",
								usuarioCarga);
						reg.setIdCampania(idCampania);
						reg.setEstado(EstadoCarga.ERROR);
						reg.setMotivo("No se pudo leer el nombre del archivo dentro del ZIP: " + ex.getMessage());
						registros.add(reg);
						continue;
					}

					String[] parts = entryName.split("/");
					String fileName = parts[parts.length - 1];

					if (fileName.startsWith(".") || entryName.contains("__MACOSX")) {
						continue;
					}

					if (!fileName.toLowerCase().endsWith(".pdf")) {
						continue;
					}

					String bloque = parts.length > 1 ? parts[0] : "GENERAL";
					String dni = extraerDniDesdeNombre(fileName);

					TbCargaCertificacion reg = buildReg(idLote, nombreArchivo, bloque, dni, fileName, usuarioCarga);
					reg.setIdCampania(idCampania);

					if (dni == null) {
						reg.setEstado(EstadoCarga.ERROR);
						reg.setMotivo("No se pudo identificar un DNI válido de 8 dígitos en el nombre del archivo.");
						registros.add(reg);
						continue;
					}

					if (!personaRepo.existsByDni(dni)) {
						reg.setEstado(EstadoCarga.DNI_NO_EXISTE);
						reg.setMotivo("DNI no encontrado en tb_persona");
						registros.add(reg);
						continue;
					}

					CertificadoMatriculaProjection matricula;
					try {
						matricula = resolverMatricula(dni, idCampania);
					} catch (IllegalStateException ex) {
						reg.setEstado(EstadoCarga.MATRICULA_DUPLICADA);
						reg.setMotivo(ex.getMessage());
						registros.add(reg);
						continue;
					}

					if (matricula == null) {
						reg.setEstado(EstadoCarga.MATRICULA_NO_ENCONTRADA);
						reg.setMotivo("No se encontró matrícula aprobada para el DNI en la campaña seleccionada.");
						registros.add(reg);
						continue;
					}

					completarDatosMatricula(reg, matricula);

					try {
						ResultadoGuardadoCertificado guardado = guardarCertificadoReal(matricula, dni, fileName, zf.getInputStream(entry), usuarioCarga);

						reg.setArchivo(guardado.archivoFinal());
						reg.setRutaRelativa(guardado.rutaRelativaFinal());
						reg.setEstado(EstadoCarga.OK);
						
					} catch (Exception ex) {
						reg.setEstado(EstadoCarga.ERROR);
						reg.setMotivo("Error al guardar: " + ex.getMessage());
					}

					registros.add(reg);
				}
			}

			return guardarYRetornar(idLote, registros);

		} finally {
			Files.deleteIfExists(tempZip);
		}
	}

	private ResultadoCarga procesarRar(MultipartFile rarFile, Integer idCampania, String usuarioCarga) throws IOException {
		String idLote = UUID.randomUUID().toString();
		String nombreArchivo = rarFile.getOriginalFilename() != null ? rarFile.getOriginalFilename() : "upload.rar";

		boolean esWindows = System.getProperty("os.name").toLowerCase().contains("win");
		String unrarCmd = esWindows ? UNRAR_WINDOWS : UNRAR_LINUX;

		File unrarFile = new File(unrarCmd);
		if (esWindows && !unrarFile.exists()) {
			throw new IOException("No se encontró UnRAR.exe en: " + UNRAR_WINDOWS + ". Por favor instala WinRAR o descarga UnRAR.exe desde rarlab.com");
		}

		File tempRar = File.createTempFile("cert_upload_", ".rar");
		Path tempDir = Files.createTempDirectory("cert_extract_");

		try {
			rarFile.transferTo(tempRar);

			ProcessBuilder pb = new ProcessBuilder(unrarCmd, "x", "-y", "-inul", tempRar.getAbsolutePath(), tempDir.toAbsolutePath().toString() + File.separator);
			pb.redirectErrorStream(true);
			Process proc = pb.start();
			String output = new String(proc.getInputStream().readAllBytes());

			int exitCode;
			try {
				exitCode = proc.waitFor();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IOException("Proceso unrar interrumpido");
			}

			if (exitCode > 1) {
				throw new IOException("Error al extraer RAR (código " + exitCode + "): " + output.trim());
			}

			List<TbCargaCertificacion> registros = new ArrayList<>();

			try (Stream<Path> paths = Files.walk(tempDir)) {
				paths.filter(p -> !Files.isDirectory(p)).forEach(p -> {
					Path rel = tempDir.relativize(p);
					String fileName = rel.getFileName().toString();

					if (fileName.startsWith(".") || rel.toString().contains("__MACOSX")) return;
					if (!fileName.toLowerCase().endsWith(".pdf")) return;

					String bloque = rel.getNameCount() > 1 ? rel.getName(0).toString() : "GENERAL";
					String dni = extraerDniDesdeNombre(fileName);

					TbCargaCertificacion reg = buildReg(idLote, nombreArchivo, bloque, dni, fileName, usuarioCarga);
					reg.setIdCampania(idCampania);

					if (dni == null) {
						reg.setEstado(EstadoCarga.ERROR);
						reg.setMotivo("No se pudo identificar un DNI válido de 8 dígitos en el nombre del archivo.");
						registros.add(reg);
						return;
					}

					if (!personaRepo.existsByDni(dni)) {
						reg.setEstado(EstadoCarga.DNI_NO_EXISTE);
						reg.setMotivo("DNI no encontrado en tb_persona");
						registros.add(reg);
						return;
					}

					CertificadoMatriculaProjection matricula;
					try {
						matricula = resolverMatricula(dni, idCampania);
					} catch (IllegalStateException ex) {
						reg.setEstado(EstadoCarga.MATRICULA_DUPLICADA);
						reg.setMotivo(ex.getMessage());
						registros.add(reg);
						return;
					}

					if (matricula == null) {
						reg.setEstado(EstadoCarga.MATRICULA_NO_ENCONTRADA);
						reg.setMotivo("No se encontró matrícula aprobada para el DNI en la campaña seleccionada.");
						registros.add(reg);
						return;
					}

					completarDatosMatricula(reg, matricula);

					try (InputStream is = Files.newInputStream(p)) {
						ResultadoGuardadoCertificado guardado = guardarCertificadoReal(matricula, dni, fileName, is, usuarioCarga);

						reg.setArchivo(guardado.archivoFinal());
						reg.setRutaRelativa(guardado.rutaRelativaFinal());
						reg.setEstado(EstadoCarga.OK);

					} catch (Exception ex) {
						reg.setEstado(EstadoCarga.ERROR);
						reg.setMotivo("Error al guardar: " + ex.getMessage());
					}

					registros.add(reg);
				});
			}

			return guardarYRetornar(idLote, registros);

		} finally {
			tempRar.delete();
			deleteDir(tempDir);
		}
	}

	
	private CertificadoMatriculaProjection resolverMatricula(String dni, Integer idCampania) {
		List<CertificadoMatriculaProjection> lista = matriculaRepo.buscarMatriculasAprobadasPorDniYCampania(dni, idCampania);

		if (lista.isEmpty()) {
			return null;
		}

		if (lista.size() > 1) {
			throw new IllegalStateException("Se encontraron múltiples matrículas aprobadas para el DNI y campaña.");
		}

		return lista.get(0);
	}
	
	private void completarDatosMatricula(TbCargaCertificacion reg, CertificadoMatriculaProjection matricula) {
	    reg.setIdCampania(matricula.getIdCampania());
	    reg.setIdCursoCampania(matricula.getIdCursoCampania());
	    reg.setIdRegistro(matricula.getIdRegistro());
	    reg.setIdMatricula(matricula.getIdMatricula());
	    reg.setNombreCampania(matricula.getCodigoCampania());
	    reg.setNombreCurso(matricula.getNombreCurso());
	}
	
	private ResultadoGuardadoCertificado guardarCertificadoReal(CertificadoMatriculaProjection matricula, String dni,
			String nombreArchivoOriginal, InputStream contenidoArchivo, String usuarioCarga) throws IOException {

		Optional<Certificado> anteriorOpt = certificadoRepo.findFirstByIdMatriculaAndEstadoOrderByIdCertificadoDesc(
				matricula.getIdMatricula(), Certificado.EstadoCertificado.ACTIVO);

		Path destinoFinal = resolverDestinoReemplazoSeguro(dni, matricula.getIdMatricula(), nombreArchivoOriginal, anteriorOpt.orElse(null));

		Path archivoTemporal = crearTemporalSeguro(dni, matricula.getIdMatricula(), nombreArchivoOriginal);

		try (InputStream is = contenidoArchivo) {
			Files.copy(is, archivoTemporal, StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception ex) {
			Files.deleteIfExists(archivoTemporal);
			throw new IOException("No se pudo copiar el archivo temporal del certificado: " + ex.getMessage(), ex);
		}

		try {
			Files.createDirectories(destinoFinal.getParent());
			Files.move(archivoTemporal, destinoFinal, StandardCopyOption.REPLACE_EXISTING);

			String rutaRelativaFinal = certificadosBaseDir.relativize(destinoFinal).toString().replace("\\", "/");
			String archivoFinal = destinoFinal.getFileName().toString();

			Certificado nuevo = buildCertificado(matricula, dni, archivoFinal, rutaRelativaFinal, usuarioCarga);
			certificadoRepo.save(nuevo);

			if (anteriorOpt.isPresent()) {
				Certificado anterior = anteriorOpt.get();
				anterior.setEstado(Certificado.EstadoCertificado.REEMPLAZADO);
				certificadoRepo.save(anterior);

				eliminarArchivoFisicoSiExiste(anterior.getRutaRelativa());
			}

			return new ResultadoGuardadoCertificado(rutaRelativaFinal, archivoFinal);

		} catch (Exception ex) {
			Files.deleteIfExists(archivoTemporal);

			// Si el move ocurrió pero luego falló save(nuevo), intentamos limpiar el nuevo
			// archivo
			try {
				Files.deleteIfExists(destinoFinal);
			} catch (Exception ignored) {
			}

			throw new IOException("No se pudo guardar el certificado definitivo: " + ex.getMessage(), ex);
		}
	}
	
	private void eliminarArchivoFisicoSiExiste(String rutaRelativa) {
		if (rutaRelativa == null || rutaRelativa.isBlank()) {
			return;
		}

		try {
			Path archivoAnterior = certificadosBaseDir.resolve(rutaRelativa).normalize();

			if (!archivoAnterior.startsWith(certificadosBaseDir)) {
				return;
			}

			Files.deleteIfExists(archivoAnterior);
		} catch (Exception ignored) {
		}
	}
	
	private Path resolverDestinoReemplazoSeguro(String dni, Integer idMatricula, String fileName, Certificado anteriorActivo) throws IOException {

		Path destDir = certificadosBaseDir.resolve("dni-" + dni).resolve("matricula-" + idMatricula).normalize();

		if (!destDir.startsWith(certificadosBaseDir)) {
			throw new IOException("Path traversal detectado.");
		}

		Files.createDirectories(destDir);

		String safeFile = sanitize(fileName);

		// Si ya existe un certificado activo anterior y su ruta está en la misma
		// carpeta, reutilizamos ese nombre.
		if (anteriorActivo != null && anteriorActivo.getRutaRelativa() != null
				&& !anteriorActivo.getRutaRelativa().isBlank()) {
			Path anteriorPath = certificadosBaseDir.resolve(anteriorActivo.getRutaRelativa()).normalize();
			if (anteriorPath.startsWith(destDir)) {
				return anteriorPath;
			}
		}

		// Si no hay anterior, usar nombre normal y versionar si ya existe algo viejo
		// suelto
		String baseName = stripExt(safeFile);
		String ext = getExt(safeFile);

		Path dest = destDir.resolve(safeFile).normalize();
		int n = 2;
		while (Files.exists(dest)) {
			dest = destDir.resolve(baseName + "-" + String.format("%02d", n) + ext).normalize();
			n++;
		}

		if (!dest.startsWith(certificadosBaseDir)) {
			throw new IOException("Path traversal detectado.");
		}

		return dest;
	}

	private Path crearTemporalSeguro(String dni, Integer idMatricula, String fileName) throws IOException {
		Path tempDir = certificadosBaseDir.resolve("dni-" + dni).resolve("matricula-" + idMatricula).resolve("_tmp").normalize();

		if (!tempDir.startsWith(certificadosBaseDir)) {
			throw new IOException("Path traversal detectado.");
		}

		Files.createDirectories(tempDir);

		String safeFile = sanitize(fileName);
		String prefix = stripExt(safeFile);
		if (prefix.length() < 3) {
			prefix = "tmp_cert";
		}
		String ext = getExt(safeFile);

		Path temp = Files.createTempFile(tempDir, prefix + "_", ext);
		if (!temp.startsWith(certificadosBaseDir)) {
			throw new IOException("Path traversal detectado.");
		}

		return temp;
	}
	
	
	private Certificado buildCertificado(
	        CertificadoMatriculaProjection matricula,
	        String dni,
	        String archivo,
	        String rutaRelativa,
	        String usuarioCarga) {

		Certificado nuevo = new Certificado();
	    nuevo.setIdMatricula(matricula.getIdMatricula());
	    nuevo.setIdRegistro(matricula.getIdRegistro());
	    nuevo.setIdUsuario(matricula.getIdUsuario());
	    nuevo.setIdPersona(matricula.getIdPersona());
	    nuevo.setDni(dni);
	    nuevo.setIdCampania(matricula.getIdCampania());
	    nuevo.setIdCursoCampania(matricula.getIdCursoCampania());
	    nuevo.setArchivo(archivo);
	    nuevo.setRutaRelativa(rutaRelativa);
	    nuevo.setFechaCarga(LocalDateTime.now());
	    nuevo.setUsuarioCarga(usuarioCarga);
	    nuevo.setEstado(Certificado.EstadoCertificado.ACTIVO);
	    return nuevo;
	}
	
	
	public List<Map<String, Object>> listarCampaniasParaSelect() {
		return campaniaRepo.listarParaSelect().stream().map(c -> {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("id", c.getIdCampania());
			item.put("nombre", c.getCodigoCampania() + " - " + c.getAnio());
			return item;
		}).toList();
	}
	
	private ZipFile abrirZip(File file) throws IOException {
		try {
			return ZipFile.builder().setFile(file).setCharset(java.nio.charset.StandardCharsets.UTF_8).get();
		} catch (Exception ex) {
			return ZipFile.builder().setFile(file).setCharset(java.nio.charset.Charset.forName("Cp437")).get();
		}
	}
	
	private String extraerDniDesdeNombre(String fileName) {
		if (fileName == null || fileName.isBlank())
			return null;

		String base = stripExt(fileName).trim();
		Matcher matcher = DNI_PATTERN.matcher(base);
		if (matcher.find()) {
			return matcher.group(1);
		}

		return null;
	}

	private void deleteDir(Path dir) {
		try {
			Files.walk(dir).sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
		} catch (IOException ignored) {
		}
	}

	private TbCargaCertificacion buildReg(String idLote, String nombreArchivo, String bloque, String dni,
			String fileName, String usuarioCarga) {
		TbCargaCertificacion reg = new TbCargaCertificacion();
		reg.setIdLote(idLote);
		reg.setNombreZip(nombreArchivo);
		reg.setBloque(bloque);
		reg.setDni(dni);
		reg.setArchivo(fileName);
		reg.setFechaCarga(LocalDateTime.now());
		reg.setUsuarioCarga(usuarioCarga);
		return reg;
	}

	private ResultadoCarga guardarYRetornar(String idLote, List<TbCargaCertificacion> registros) {
		auditRepo.saveAll(registros);

		long ok = registros.stream().filter(r -> r.getEstado() == EstadoCarga.OK).count();
		long errors = registros.size() - ok;

		List<TbCargaCertificacion> errList = registros.stream().filter(r -> r.getEstado() != EstadoCarga.OK).toList();

		return new ResultadoCarga(idLote, registros.size(), (int) ok, (int) errors, errList);
	}

	private String sanitize(String name) {
		String n = name.contains("/") ? name.substring(name.lastIndexOf('/') + 1) : name;
		return n.replaceAll("[^a-zA-Z0-9._\\- ]", "_");
	}

	private String getExt(String name) {
		int i = name.lastIndexOf('.');
		return i < 0 ? "" : name.substring(i).toLowerCase();
	}

	private String stripExt(String name) {
		int i = name.lastIndexOf('.');
		return i < 0 ? name : name.substring(0, i);
	}
}