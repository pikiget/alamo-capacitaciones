package com.cona.capacitacion.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FotoPerfilService {

	private final Path baseDir;

	private static final Set<String> ALLOWED_EXTS  = Set.of(".jpg", ".jpeg", ".png", ".webp");
	private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
	private static final long        MAX_BYTES      = 5L * 1024 * 1024; // 5 MB

	// Todas las extensiones posibles de foto previa que deben ser borradas
	private static final String[] ALL_FOTO_EXTS = {".jpg", ".jpeg", ".png", ".webp"};

	public FotoPerfilService(@Value("${app.files.fotos-perfil-dir}") String dir) {
		this.baseDir = Path.of(dir).toAbsolutePath().normalize();
	}

	/**
	 * Guarda (o reemplaza) la foto de perfil del usuario.
	 * Elimina CUALQUIER foto anterior del directorio del usuario,
	 * independientemente de la extensión, antes de guardar la nueva.
	 *
	 * @return ruta relativa al baseDir, ej. "dni-12345678/foto.jpg"
	 */
	public String storeFoto(MultipartFile file, String dni) throws IOException {
		if (file == null || file.isEmpty()) throw new IOException("El archivo está vacío.");
		if (file.getSize() > MAX_BYTES) throw new IOException("La foto no puede superar 5 MB.");

		// Validar MIME type
		String contentType = file.getContentType();
		if (contentType == null || !ALLOWED_TYPES.contains(contentType.toLowerCase())) {
			throw new IOException("Solo se permiten imágenes JPG, PNG o WebP.");
		}

		// Validar extensión del nombre
		String original = file.getOriginalFilename();
		String ext = getExt(original == null ? "" : original);
		if (ext.isBlank() || !ALLOWED_EXTS.contains(ext)) {
			// Inferir extensión desde MIME si el nombre no tiene extensión válida
			ext = switch (contentType.toLowerCase()) {
				case "image/png"  -> ".png";
				case "image/webp" -> ".webp";
				default           -> ".jpg";
			};
		}

		// Validar DNI
		if (dni == null || !dni.matches("\\d{8}")) throw new IOException("DNI inválido.");

		// Construir ruta del directorio del usuario
		Path userDir = baseDir.resolve("dni-" + dni).normalize();
		if (!userDir.startsWith(baseDir)) throw new IOException("Ruta inválida (path traversal).");
		Files.createDirectories(userDir);

		// Eliminar cualquier foto anterior (independientemente de la extensión)
		deleteFotosAnteriores(userDir);

		// Guardar nueva foto
		String filename = "foto" + ext;
		Path target = userDir.resolve(filename).normalize();
		if (!target.startsWith(baseDir)) throw new IOException("Ruta inválida (path traversal).");

		try (var in = file.getInputStream()) {
			Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
		}

		return baseDir.relativize(target).toString().replace("\\", "/");
	}

	/**
	 * Elimina todos los archivos foto.* del directorio del usuario.
	 * Se llama antes de guardar la nueva foto para evitar acumulación.
	 */
	private void deleteFotosAnteriores(Path userDir) {
		for (String ext : ALL_FOTO_EXTS) {
			Path old = userDir.resolve("foto" + ext);
			try {
				Files.deleteIfExists(old);
			} catch (Exception ex) {
				System.err.println("[FotoPerfilService] No se pudo eliminar foto anterior: "
						+ old + " — " + ex.getMessage());
			}
		}
	}

	/**
	 * Devuelve el Path absoluto para una ruta relativa guardada en BD.
	 */
	public Path resolve(String relativePath) {
		Path p = baseDir.resolve(relativePath).normalize();
		if (!p.startsWith(baseDir)) throw new IllegalArgumentException("Ruta inválida (path traversal).");
		return p;
	}

	private String getExt(String name) {
		int dot = name.lastIndexOf('.');
		if (dot < 0) return "";
		return name.substring(dot).toLowerCase();
	}
}
