package com.cona.capacitacion.service.scorm;

import java.io.FileNotFoundException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cona.capacitacion.model.CertificadoScorm;
import com.cona.capacitacion.model.CursoScorm;
import com.cona.capacitacion.model.InscripcionScorm;
import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.model.Usuario;
import com.cona.capacitacion.repository.ICertificadoScormRepository;
import com.cona.capacitacion.repository.ICursoScormRepository;
import com.cona.capacitacion.repository.IInscripcionScormRepository;
import com.cona.capacitacion.repository.IUsuarioRepository;
import com.itextpdf.forms.PdfAcroForm;
import com.itextpdf.forms.fields.PdfFormField;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfWriter;

import lombok.RequiredArgsConstructor;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class ScormCertificadoService {

    private final IInscripcionScormRepository inscripcionScormRepo;
    private final IUsuarioRepository usuarioRepo;
    private final ICursoScormRepository cursoScormRepo;
    private final ICertificadoScormRepository certificadoScormRepo;

    @Value("${app.files.certificados-scorm-dir}")
    private String certificadosScormDir;
    

    @Transactional
    public CertificadoScorm generarYGuardarCertificado(Integer idInscripcionScorm) {
        InscripcionScorm ins = inscripcionScormRepo.findById(idInscripcionScorm).orElseThrow(() -> new IllegalArgumentException("Inscripción no encontrada."));

        if (ins.getEstado() != InscripcionScorm.Estado.COMPLETADA) {
            throw new IllegalStateException("Solo se puede generar certificado para inscripciones completadas.");
        }

        Optional<CertificadoScorm> existente = certificadoScormRepo.findByIdInscripcionScormAndEstado(idInscripcionScorm, CertificadoScorm.Estado.EMITIDO);

        if (existente.isPresent()) {
            return existente.get();
        }

        Usuario usuario = usuarioRepo.findById(ins.getIdUsuario()).orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        CursoScorm curso = cursoScormRepo.findById(ins.getIdCursoScorm()).orElseThrow(() -> new IllegalArgumentException("Curso SCORM no encontrado."));

        Persona p = usuario.getPersona();
        if (p == null) {
            throw new IllegalStateException("El usuario no tiene persona asociada.");
        }

        byte[] pdf = generarPdfCertificado(ins, usuario, curso, p);

        try {
            String codigo = generarCodigoCertificado(ins);
            String dni = p.getDni() != null ? p.getDni() : "sin-dni";
            
            Path dir = Paths.get(
                    certificadosScormDir,
                    "dni-" + dni,
                    "inscripcion-" + ins.getIdInscripcionScorm()
            );
            
            Files.createDirectories(dir);

            String nombreArchivo = "CERTIFICADO SCORM - " + p.getApellidos() + " " + p.getNombres() + ".pdf";
            
            Path destino = dir.resolve(nombreArchivo.toUpperCase());
            Files.write(destino, pdf, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

            CertificadoScorm cert = new CertificadoScorm();
            cert.setIdInscripcionScorm(ins.getIdInscripcionScorm());
            cert.setIdUsuario(ins.getIdUsuario());
            cert.setIdCursoScorm(ins.getIdCursoScorm());
            cert.setCodigoCertificado(codigo);
            cert.setNombreArchivo(nombreArchivo);
            cert.setRutaArchivo(destino.toString());
            cert.setEstado(CertificadoScorm.Estado.EMITIDO);
            cert.setFechaEmision(LocalDateTime.now());

            return certificadoScormRepo.save(cert);

        } catch (IOException e) {
            throw new RuntimeException("No se pudo guardar el certificado SCORM: " + e.getMessage(), e);
        }
    }
    
    
    public byte[] generarPdfCertificado(InscripcionScorm ins, Usuario usuario, CursoScorm curso, Persona p) {
    	
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {

            InputStream plantillaStream = getClass().getResourceAsStream("/pdf/plantillaCertificadoScorm.pdf");
            if (plantillaStream == null) {
                throw new FileNotFoundException("No se encontró la plantilla PDF /pdf/plantillaCertificadoScorm.pdf");
            }

            PdfReader reader = new PdfReader(plantillaStream);
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(reader, writer);

            PdfAcroForm form = PdfAcroForm.getAcroForm(pdfDoc, true);
            Map<String, PdfFormField> fields = form.getFormFields();

            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy");

            String nombreCompleto = (safe(p.getNombres()) + " " + safe(p.getApellidos())).trim();
            String fechaInicio = ins.getDateCreate() != null ? ins.getDateCreate().toLocalDate().format(fmt) : "-";
            String fechaFin = ins.getFechaFinalizacion() != null ? ins.getFechaFinalizacion().toLocalDate().format(fmt) : "-";
            String fechaEmision = LocalDate.now().format(fmt);

            set(fields, "nombreAlumno", nombreCompleto);
            set(fields, "nombreCurso", safe(curso.getNombre()));
            set(fields, "fechaInicio", fechaInicio);
            set(fields, "fechaFin", fechaFin);
            set(fields, "fechaEmision", fechaEmision);

            form.flattenFields();
            pdfDoc.close();

            return baos.toByteArray();

        } catch (Exception e) {
            throw new RuntimeException("No se pudo generar el certificado SCORM: " + e.getMessage(), e);
        }
    }

    
    @Transactional(readOnly = true)
    public CertificadoScorm obtenerCertificadoEmitido(Integer idCertificadoScorm) {
        return certificadoScormRepo.findById(idCertificadoScorm)
                .filter(c -> c.getEstado() == CertificadoScorm.Estado.EMITIDO)
                .orElseThrow(() -> new IllegalArgumentException("Certificado SCORM no encontrado o no vigente."));
    }

    @Transactional(readOnly = true)
    public byte[] leerArchivoCertificado(Integer idCertificadoScorm) {
        CertificadoScorm cert = obtenerCertificadoEmitido(idCertificadoScorm);

        try {
            Path path = Paths.get(cert.getRutaArchivo());

            if (!Files.exists(path)) {
                throw new IllegalStateException("El archivo físico del certificado no existe.");
            }

            return Files.readAllBytes(path);

        } catch (IOException e) {
            throw new RuntimeException("No se pudo leer el certificado SCORM: " + e.getMessage(), e);
        }
    }
    
    
    
    private String generarCodigoCertificado(InscripcionScorm ins) {
        return "SCORM-" + ins.getIdInscripcionScorm() + "-" + LocalDate.now().getYear();
    }

    private void set(Map<String, PdfFormField> fields, String name, String value) {
        if (fields.containsKey(name)) {
            fields.get(name).setValue(value != null ? value : "-");
        }
    }

    private String safe(String v) {
        return v != null && !v.isBlank() ? v : "-";
    }

}