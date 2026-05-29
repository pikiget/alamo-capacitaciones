package com.cona.capacitacion.service;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.cona.capacitacion.model.Documento;
import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.model.TipoDocumento;
import com.cona.capacitacion.repository.IDocumentoRepository;
import com.cona.capacitacion.repository.IPersonaRepository;
import com.cona.capacitacion.repository.ITipoDocumentoRepository;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriter;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

@Service
public class DocumentoService {

	private final Path baseDir;
	private final String imageMagickCommand;
	private final IDocumentoRepository documentoRepo;
	private final IPersonaRepository personaRepo;
	private final ITipoDocumentoRepository tipoDocumentoRepo;

	/**
	 * IDs de tipos de documento que son ÚNICOS por persona:
	 *   id=2  → CARNET DE AFILIADO CONA
	 *   id=4  → DNI
	 *   id=6  → DNI FRONTAL
	 *   id=7  → DNI TRASERO
	 */
	private static final Set<Integer> TIPOS_UNICOS = Set.of(2, 4, 6, 7);

	private static final Set<String> EXTENSIONES_PREVIEW_OK = Set.of(
			".pdf", ".jpg", ".jpeg", ".png", ".webp"
	);

	private static final Set<String> EXTENSIONES_CONVERTIBLES_A_JPG = Set.of(
			".heic", ".heif", ".bmp"
	);

	private static final Set<String> EXTENSIONES_RECHAZADAS = Set.of(
			".tif", ".tiff"
	);

	public DocumentoService(
			@Value("${app.files.base-dir}") String baseDir,
			@Value("${app.imagemagick.command:magick}") String imageMagickCommand,
			IDocumentoRepository documentoRepo,
			IPersonaRepository personaRepo,
			ITipoDocumentoRepository tipoDocumentoRepo) {

		this.baseDir = Path.of(baseDir).toAbsolutePath().normalize();
		this.imageMagickCommand = imageMagickCommand;
		this.documentoRepo = documentoRepo;
		this.personaRepo = personaRepo;
		this.tipoDocumentoRepo = tipoDocumentoRepo;
	}

	public record StoredFile(String originalName, String storedName, String relativePath, long size) {}


	// ─────────────────────────────────────────────────────────────────────────────
	// MÉTODO PRINCIPAL: subida con lógica de upsert para tipos únicos
	// ─────────────────────────────────────────────────────────────────────────────

	@Transactional
	public Documento handleUpload(MultipartFile file, Persona persona, TipoDocumento tipoDoc, Integer actorId) throws IOException {

		Integer tipoId = tipoDoc.getIdTipoDocumento();

		if (TIPOS_UNICOS.contains(tipoId)) {
			// Buscar el último registro NO ELIMINADO para esta persona y tipo
			Optional<Documento> existenteOpt = documentoRepo
					.findTopByPersona_IdPersonaAndTipoDocumento_IdTipoDocumentoAndEstadoRevisionNotOrderByDateCreateDesc(
							persona.getIdPersona(), tipoId, "ELIMINADO");

			if (existenteOpt.isPresent()) {
				Documento doc = existenteOpt.get();

				// 1) Eliminar el archivo físico anterior
				deleteFileQuietly(doc.getArchivoPath());

				// 2) Guardar el nuevo archivo en disco
				StoredFile stored = storeDocumento(file, persona, tipoDoc);

				// 3) Actualizar el registro existente (mismo id → auditoría preservada)
				doc.setArchivoPath(stored.relativePath());
				doc.setEstadoRevision("SUBIDO");
				doc.setObservacion(null);
				doc.setFechaVencimiento(null);
				doc.setDateUpdate(LocalDateTime.now());
				doc.setUserUpdate(actorId);

				return documentoRepo.save(doc);
			}
		}

		// Tipos acumulativos, tipo único sin registro activo previo → insertar nuevo
		StoredFile stored = storeDocumento(file, persona, tipoDoc);

		Documento doc = new Documento();
		doc.setPersona(persona);
		doc.setTipoDocumento(tipoDoc);
		doc.setArchivoPath(stored.relativePath());
		doc.setEstadoRevision("SUBIDO");
		doc.setUserCreate(actorId);
		doc.setDateCreate(LocalDateTime.now());

		return documentoRepo.save(doc);
	}

	// ─────────────────────────────────────────────────────────────────────────────
	// Cambio 1: Cambiar el tipo de un documento existente
	// ─────────────────────────────────────────────────────────────────────────────

	@Transactional
	public Documento cambiarTipoDocumento(Integer idDocumento, Integer nuevoTipoId, Integer adminId) {
		Documento doc = documentoRepo.findById(idDocumento).orElseThrow(() -> new IllegalArgumentException("Documento no encontrado: " + idDocumento));

		if ("ELIMINADO".equalsIgnoreCase(doc.getEstadoRevision())) {
			throw new IllegalStateException("No se puede cambiar el tipo de un documento eliminado.");
		}

		TipoDocumento nuevoTipo = tipoDocumentoRepo.findById(nuevoTipoId)
				.orElseThrow(() -> new IllegalArgumentException("Tipo de documento no encontrado: " + nuevoTipoId));

		Integer tipoActualId = doc.getTipoDocumento() != null ? doc.getTipoDocumento().getIdTipoDocumento() : null;
		if (nuevoTipoId.equals(tipoActualId)) {
			return doc;
		}

		doc.setTipoDocumento(nuevoTipo);
		doc.setDateUpdate(LocalDateTime.now());
		doc.setUserUpdate(adminId);

		// Mover y renombrar archivo físico a la carpeta/nombre del nuevo tipo
		String archivoActual = doc.getArchivoPath();
		if (archivoActual != null && !archivoActual.isBlank()) {
			try {
				Path origen = resolveFromRelative(archivoActual);
				if (Files.exists(origen)) {
					String dni = doc.getPersona().getDni();
					String nuevoSlug = slug(nuevoTipo.getDescripcion());
					Path nuevoDir = baseDir.resolve("dni-" + dni).resolve(nuevoSlug).normalize();
					if (!nuevoDir.startsWith(baseDir))
						throw new IllegalArgumentException("Ruta inválida al mover archivo (path traversal).");
					Files.createDirectories(nuevoDir);

					// Renombrar: extraer prefijo de fecha del nombre original y usar el nuevo slug
					String oldName = origen.getFileName().toString();
					String ext = getExtension(oldName);
					String prefixFecha;
					int dniSep = oldName.indexOf("-" + dni + "-");
					if (dniSep > 0) {
						prefixFecha = oldName.substring(0, dniSep); // "YYYY-MM-DD"
					} else {
						prefixFecha = java.time.LocalDate.now().toString();
					}
					String nuevoBaseName = prefixFecha + "-" + dni + "-" + nuevoSlug.toUpperCase();
					String nuevoNombre = nuevoBaseName + ext;
					Path destino = nuevoDir.resolve(nuevoNombre).normalize();
					// Sufijo incremental si ya existe
					int n = 2;
					while (Files.exists(destino) && n <= 99) {
						destino = nuevoDir.resolve(nuevoBaseName + "-" + String.format("%02d", n) + ext).normalize();
						n++;
					}
					if (!destino.startsWith(baseDir))
						throw new IllegalArgumentException("Ruta destino inválida (path traversal).");
					Files.move(origen, destino, StandardCopyOption.REPLACE_EXISTING);
					doc.setArchivoPath(baseDir.relativize(destino).toString().replace("\\", "/"));
				} else {
					System.err.println("[DocumentoService] Archivo no encontrado al mover: " + archivoActual);
				}
			} catch (IOException ex) {
				System.err.println("[DocumentoService] No se pudo mover/renombrar archivo al cambiar tipo: " + ex.getMessage());
				// El tipo se cambia en BD aunque el archivo no se mueva
			}
		}

		Documento saved = documentoRepo.save(doc);

		// Recomputar aportante por si el cambio afecta boletas
		recomputeEsAportante(doc.getPersona().getIdPersona());

		return saved;
	}

	// ─────────────────────────────────────────────────────────────────────────────
	// Cambio 2: Eliminación física + lógica del documento
	// ─────────────────────────────────────────────────────────────────────────────

	@Transactional
	public Documento eliminarDocumento(Integer idDocumento, String observacion, Integer adminId) {
		Documento doc = documentoRepo.findById(idDocumento)
				.orElseThrow(() -> new IllegalArgumentException("Documento no encontrado: " + idDocumento));

		if ("ELIMINADO".equalsIgnoreCase(doc.getEstadoRevision())) {
			throw new IllegalStateException("El documento ya está eliminado.");
		}

		// Determinamos la observación final
		String obsFinal = (observacion != null && !observacion.isBlank())
				? observacion.trim()
				: doc.getObservacion(); // preservar la observación existente (ej. de un rechazo)

		if (obsFinal == null || obsFinal.isBlank()) {
			throw new IllegalArgumentException("Se requiere una observación para eliminar el documento.");
		}

		// 1) Eliminar archivo físico
		deleteFileQuietly(doc.getArchivoPath());

		// 2) Marca lógica en BD
		doc.setEstadoRevision("ELIMINADO");
		doc.setObservacion(obsFinal);
		doc.setFechaVencimiento(null);
		doc.setDateUpdate(LocalDateTime.now());
		doc.setUserUpdate(adminId);

		Documento saved = documentoRepo.save(doc);

		// Recomputar aportante (el doc eliminado ya no cuenta)
		recomputeEsAportante(doc.getPersona().getIdPersona());

		return saved;
	}

	// ─────────────────────────────────────────────────────────────────────────────
	// Métodos auxiliares de soporte (aportante, rutas, etc.)
	// ─────────────────────────────────────────────────────────────────────────────

	@Transactional
	public boolean recomputeEsAportante(Integer idPersona) {
		long n = documentoRepo.countBoletasValidas(idPersona);
		boolean es = (n > 0);
		personaRepo.updateEsAportante(idPersona, es);
		return es;
	}

	public Path resolveFromRelative(String relativePath) {
		Path p = baseDir.resolve(relativePath).normalize();
		if (!p.startsWith(baseDir)) {
			throw new IllegalArgumentException("Ruta inválida (path traversal).");
		}
		return p;
	}

	// ─────────────────────────────────────────────────────────────────────────────
	// Almacenamiento físico del archivo (sin lógica de BD)
	// ─────────────────────────────────────────────────────────────────────────────

	/**
	 * Guarda el archivo en disco y devuelve los metadatos.
	 * - PDF/JPG/JPEG/PNG/WebP: se guardan tal cual.
	 * - HEIC/HEIF/BMP: se convierten a JPG.
	 * - TIF/TIFF: se rechazan.
	 */
	public StoredFile storeDocumento(MultipartFile file, Persona persona, TipoDocumento tipoDoc) throws IOException {

		if (file == null || file.isEmpty()) {
			throw new IOException("El archivo está vacío.");
		}

		String original = file.getOriginalFilename();
		String safeOriginal = sanitizeFileName(original == null ? "documento" : original);
		String ext = getExtension(safeOriginal);

		if (ext.isBlank()) {
			throw new IOException("No se pudo determinar la extensión del archivo.");
		}

		if (EXTENSIONES_RECHAZADAS.contains(ext)) {
			throw new IOException("Formato no admitido: " + ext + ". Los archivos TIFF/TIF no están permitidos.");
		}

		String dni = persona.getDni();
		if (dni == null || !dni.matches("\\d{8}")) {
			throw new IOException("DNI inválido para organizar el repositorio.");
		}

		String tipoSlug = slug(tipoDoc.getDescripcion());
		Path userDir = baseDir.resolve("dni-" + dni).resolve(tipoSlug).normalize();
		if (!userDir.startsWith(baseDir)) {
			throw new IOException("Ruta inválida (path traversal).");
		}

		Files.createDirectories(userDir);

		String fecha = LocalDate.now().toString();
		String baseName = fecha + "-" + dni + "-" + tipoSlug.toUpperCase();

		// 1) Formatos ya previsualizables: guardar tal cual
		if (EXTENSIONES_PREVIEW_OK.contains(ext)) {
			return saveRawFile(file, safeOriginal, userDir, baseName, ext);
		}

		// 2) Formatos que deben normalizarse a JPG
		if (EXTENSIONES_CONVERTIBLES_A_JPG.contains(ext)) {
			return normalizeImageToJpg(file, safeOriginal, userDir, baseName, ext);
		}

		// 3) Todo lo demás: no permitido
		throw new IOException("Formato no permitido: " + ext);
	}
	
	
	private StoredFile saveRawFile(MultipartFile file, String safeOriginal, Path userDir,
			String baseName, String ext) throws IOException {

		Path target = buildUniqueTarget(userDir, baseName, ext);

		try (InputStream in = file.getInputStream()) {
			Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
		}

		String relativePath = baseDir.relativize(target).toString().replace("\\", "/");
		return new StoredFile(safeOriginal, target.getFileName().toString(), relativePath, Files.size(target));
	}

	private StoredFile normalizeImageToJpg(MultipartFile file, String safeOriginal, Path userDir,
			String baseName, String sourceExt) throws IOException {

		// Primer intento: Java + ImageIO/TwelveMonkeys
		try {
			BufferedImage image = readWithImageIO(file);
			if (image != null) {
				BufferedImage rgb = flattenToRgb(image);
				Path target = buildUniqueTarget(userDir, baseName, ".jpg");
				writeJpeg(rgb, target, 0.90f);

				String relativePath = baseDir.relativize(target).toString().replace("\\", "/");
				return new StoredFile(safeOriginal, target.getFileName().toString(), relativePath, Files.size(target));
			}
		} catch (Exception ex) {
			System.err.println("[DocumentoService] Falló lectura Java/ImageIO, se intentará con ImageMagick: " + ex.getMessage());
		}

		// Segundo intento: ImageMagick (ideal para HEIC/HEIF)
		return normalizeWithImageMagick(file, safeOriginal, userDir, baseName, sourceExt);
	}

	private BufferedImage readWithImageIO(MultipartFile file) throws IOException {
		try (InputStream in = file.getInputStream();
			 ImageInputStream iis = ImageIO.createImageInputStream(in)) {

			if (iis == null) {
				return null;
			}

			Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
			if (!readers.hasNext()) {
				return null;
			}

			ImageReader reader = readers.next();
			try {
				reader.setInput(iis, true, true);
				return reader.read(0);
			} finally {
				reader.dispose();
			}
		}
	}

	private StoredFile normalizeWithImageMagick(MultipartFile file, String safeOriginal, Path userDir,
			String baseName, String sourceExt) throws IOException {

		Path tempInput = Files.createTempFile("upload-", sourceExt);
		Path tempOutput = Files.createTempFile("upload-converted-", ".jpg");

		try {
			try (InputStream in = file.getInputStream()) {
				Files.copy(in, tempInput, StandardCopyOption.REPLACE_EXISTING);
			}

			List<String> command = List.of(
					imageMagickCommand,
					tempInput.toString(),
					"-auto-orient",
					"-strip",
					"-quality", "90",
					tempOutput.toString()
			);

			ProcessBuilder pb = new ProcessBuilder(command);
			pb.redirectErrorStream(true);

			Process process = pb.start();

			String output;
			try (InputStream procIn = process.getInputStream()) {
				output = new String(procIn.readAllBytes(), StandardCharsets.UTF_8);
			}

			boolean finished;
			try {
				finished = process.waitFor(30, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IOException("Conversión interrumpida.");
			}

			if (!finished) {
				process.destroyForcibly();
				throw new IOException("La conversión tardó demasiado.");
			}

			if (process.exitValue() != 0 || !Files.exists(tempOutput) || Files.size(tempOutput) == 0) {
				throw new IOException("ImageMagick no pudo convertir el archivo. Detalle: " + output);
			}

			Path target = buildUniqueTarget(userDir, baseName, ".jpg");
			Files.move(tempOutput, target, StandardCopyOption.REPLACE_EXISTING);

			String relativePath = baseDir.relativize(target).toString().replace("\\", "/");
			return new StoredFile(safeOriginal, target.getFileName().toString(), relativePath, Files.size(target));

		} finally {
			try { Files.deleteIfExists(tempInput); } catch (Exception ignored) {}
			try { Files.deleteIfExists(tempOutput); } catch (Exception ignored) {}
		}
	}

	private BufferedImage flattenToRgb(BufferedImage source) {
		if (source.getType() == BufferedImage.TYPE_INT_RGB && !source.getColorModel().hasAlpha()) {
			return source;
		}

		BufferedImage rgb = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = rgb.createGraphics();
		try {
			g.setColor(Color.WHITE);
			g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
			g.drawImage(source, 0, 0, null);
		} finally {
			g.dispose();
		}
		return rgb;
	}

	private void writeJpeg(BufferedImage image, Path target, float quality) throws IOException {
		Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
		if (!writers.hasNext()) {
			throw new IOException("No hay ImageWriter JPEG disponible.");
		}

		ImageWriter writer = writers.next();
		try (OutputStream os = Files.newOutputStream(target);
			 ImageOutputStream ios = ImageIO.createImageOutputStream(os)) {

			writer.setOutput(ios);

			ImageWriteParam param = writer.getDefaultWriteParam();
			if (param.canWriteCompressed()) {
				param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
				param.setCompressionQuality(quality);
			}

			writer.write(null, new IIOImage(image, null, null), param);
		} finally {
			writer.dispose();
		}
	}

	private Path buildUniqueTarget(Path userDir, String baseName, String ext) throws IOException {
		String storedName = baseName + ext;
		Path target = userDir.resolve(storedName).normalize();

		int n = 2;
		while (Files.exists(target)) {
			storedName = baseName + "-" + String.format("%02d", n) + ext;
			target = userDir.resolve(storedName).normalize();
			n++;
			if (n > 99) {
				throw new IOException("Demasiados archivos con el mismo nombre en el día.");
			}
		}

		if (!target.startsWith(baseDir)) {
			throw new IOException("Ruta inválida (path traversal).");
		}

		return target;
	}
	

	// ─────────────────────────────────────────────────────────────────────────────
	// Utilidades privadas
	// ─────────────────────────────────────────────────────────────────────────────

	/**
	 * Elimina un archivo físico de forma silenciosa (registra errores en consola
	 * pero no lanza excepción para no interrumpir el flujo principal).
	 */
	private void deleteFileQuietly(String relativePath) {
		if (relativePath == null || relativePath.isBlank()) return;
		try {
			Path candidate = Path.of(relativePath);
			Path filePath = candidate.isAbsolute()
					? candidate.normalize()
					: baseDir.resolve(relativePath).normalize();

			// Seguridad: si es ruta relativa debe quedar dentro de baseDir
			if (!candidate.isAbsolute() && !filePath.startsWith(baseDir)) {
				System.err.println("[DocumentoService] Ruta fuera de baseDir, omitida: " + relativePath);
				return;
			}

			boolean deleted = Files.deleteIfExists(filePath);
			if (!deleted) {
				System.err.println("[DocumentoService] Archivo no encontrado al intentar borrar: " + filePath);
			}
		} catch (Exception ex) {
			System.err.println("[DocumentoService] No se pudo eliminar archivo anterior: "
					+ relativePath + " — " + ex.getMessage());
		}
	}

	private String sanitizeFileName(String name) {
		String onlyName = name.replace("\\", "/");
		if (onlyName.contains("/")) {
			onlyName = onlyName.substring(onlyName.lastIndexOf('/') + 1);
		}
		return onlyName.replaceAll("[^a-zA-Z0-9._-]", "_");
	}

	private String getExtension(String filename) {
		int dot = filename.lastIndexOf('.');
		if (dot < 0) return "";
		return filename.substring(dot).toLowerCase();
	}

	private String slug(String input) {
		if (input == null || input.isBlank()) return "sin_tipo";
		String s = java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFD);
		s = s.replaceAll("\\p{M}", "");
		s = s.toLowerCase();
		s = s.replaceAll("[^a-z0-9]+", "_");
		s = s.replaceAll("^_+|_+$", "");
		return s.isBlank() ? "sin_tipo" : s;
	}
}
