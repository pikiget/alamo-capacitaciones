package com.cona.capacitacion.controller.api.reportes;

import org.springframework.http.ContentDisposition;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import org.springframework.web.multipart.MultipartFile;

import com.cona.capacitacion.service.reportes.ImportSmsXlsxService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/reportes/import/sms")
@RequiredArgsConstructor
public class ReportesImportSmsController {

	private final ImportSmsXlsxService importService;

	@PostMapping(value = "/xlsx", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public Map<String, Object> importXlsx(@RequestPart("file") MultipartFile file,
			@RequestParam(defaultValue = "false") boolean dryRun) {
		return importService.importar(file, dryRun);
	}

	@GetMapping("/plantilla")
	public ResponseEntity<byte[]> plantilla() {
		byte[] bytes = importService.generarPlantilla();
		HttpHeaders h = new HttpHeaders();
		h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
		h.setContentDisposition(ContentDisposition.attachment().filename("plantilla_sms_import.xlsx").build());
		return new ResponseEntity<>(bytes, h, HttpStatus.OK);
	}
}