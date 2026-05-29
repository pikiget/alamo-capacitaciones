package com.cona.capacitacion.service.empresa;

import com.cona.capacitacion.controller.admin.sse.AdminSseBus;
import com.cona.capacitacion.controller.admin.sse.AdminSseEvent;
import com.cona.capacitacion.dto.empresa.EmpresaActividadDto;
import com.cona.capacitacion.dto.empresa.EmpresaActividadRequest;
import com.cona.capacitacion.dto.empresa.EmpresaContactoDto;
import com.cona.capacitacion.dto.empresa.EmpresaContactoRequest;
import com.cona.capacitacion.dto.empresa.EmpresaDetalleDto;
import com.cona.capacitacion.dto.empresa.EmpresaEditRequest;
import com.cona.capacitacion.dto.empresa.EmpresaListadoDto;
import com.cona.capacitacion.dto.empresa.EmpresaResumenDto;
import com.cona.capacitacion.dto.empresa.EmpresaTrabajadorDto;
import com.cona.capacitacion.model.BoletaDato;
import com.cona.capacitacion.model.Empresa;
import com.cona.capacitacion.model.EmpresaActividad;
import com.cona.capacitacion.model.EmpresaContacto;
import com.cona.capacitacion.repository.IBoletaDatoRepository;
import com.cona.capacitacion.repository.IEmpresaActividadRepository;
import com.cona.capacitacion.repository.IEmpresaContactoRepository;
import com.cona.capacitacion.repository.IEmpresaRepository;
import com.cona.capacitacion.service.RucConsultaService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class EmpresaService {

    private final IEmpresaRepository empresaRepo;
    private final IBoletaDatoRepository boletaDatoRepo;
    private final JdbcTemplate jdbc;
    private final AdminSseBus sseBus;
    private final IEmpresaContactoRepository contactoRepo;
    private final IEmpresaActividadRepository actividadRepo;
    private final RucConsultaService rucConsultaService;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // -------------------------------------------------------------------------
    // RESUMEN
    // -------------------------------------------------------------------------

    public EmpresaResumenDto obtenerResumen() {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT " +
                "  COUNT(*) AS total, " +
                "  SUM(CASE WHEN empresa_telefono IS NOT NULL AND empresa_telefono <> '' THEN 1 ELSE 0 END) AS con_telefono, " +
                "  SUM(CASE WHEN empresa_correo IS NOT NULL AND empresa_correo <> '' THEN 1 ELSE 0 END) AS con_correo, " +
                "  SUM(CASE WHEN empresa_representante_legal IS NOT NULL AND empresa_representante_legal <> '' THEN 1 ELSE 0 END) AS con_representante " +
                "FROM tb_empresa"
        );

        long total = toLong(row.get("total"));
        long conTelefono = toLong(row.get("con_telefono"));
        long conCorreo = toLong(row.get("con_correo"));
        long conRepresentante = toLong(row.get("con_representante"));

        Long conMasDiez = jdbc.queryForObject(
                "SELECT COUNT(*) FROM (" +
                "  SELECT bd.empresa_ruc " +
                "  FROM tb_boleta_dato bd " +
                "  INNER JOIN tb_documento doc ON doc.id_documento = bd.id_documento " +
                "    AND doc.estado_revision IN ('SUBIDO','APROBADO') " +
                "  INNER JOIN tb_persona p ON p.id_persona = doc.id_persona " +
                "  INNER JOIN tb_empresa e ON e.ruc = bd.empresa_ruc " +
                "  GROUP BY bd.empresa_ruc " +
                "  HAVING COUNT(DISTINCT p.id_persona) > 10" +
                ") t",
                Long.class
        );

        return new EmpresaResumenDto(
                total,
                conTelefono,
                conCorreo,
                conRepresentante,
                conMasDiez == null ? 0L : conMasDiez
        );
    }

    // -------------------------------------------------------------------------
    // LISTADO PAGINADO
    // -------------------------------------------------------------------------

    public Map<String, Object> obtenerListado(
            int page, int size,
            String q, String ruc,
            String departamento, String provincia, String distrito,
            String estado, String condicion,
            Boolean conCorreo, Boolean conTelefono, Boolean conRepresentante) {

        StringBuilder whereSb = new StringBuilder();
        List<Object> params = new ArrayList<>();

        if (q != null && !q.isBlank()) {
            whereSb.append(" AND (e.ruc LIKE ? OR e.empresa_nombre LIKE ? OR e.empresa_telefono LIKE ? OR e.empresa_correo LIKE ? OR e.empresa_representante_legal LIKE ?)");
            String likeQ = "%" + q.trim() + "%";
            params.add(likeQ);
            params.add(likeQ);
            params.add(likeQ);
            params.add(likeQ);
            params.add(likeQ);
        }
        if (ruc != null && !ruc.isBlank()) {
            whereSb.append(" AND e.ruc LIKE ?");
            params.add(ruc.trim() + "%");
        }
        if (departamento != null && !departamento.isBlank()) {
            whereSb.append(" AND LOWER(e.empresa_departamento) = LOWER(?)");
            params.add(departamento.trim());
        }
        if (provincia != null && !provincia.isBlank()) {
            whereSb.append(" AND LOWER(e.empresa_provincia) = LOWER(?)");
            params.add(provincia.trim());
        }
        if (distrito != null && !distrito.isBlank()) {
            whereSb.append(" AND LOWER(e.empresa_distrito) = LOWER(?)");
            params.add(distrito.trim());
        }
        if (estado != null && !estado.isBlank()) {
            whereSb.append(" AND LOWER(e.empresa_estado) = LOWER(?)");
            params.add(estado.trim());
        }
        if (condicion != null && !condicion.isBlank()) {
            whereSb.append(" AND LOWER(e.empresa_condicion) = LOWER(?)");
            params.add(condicion.trim());
        }
        if (Boolean.TRUE.equals(conCorreo)) {
            whereSb.append(" AND (e.empresa_correo IS NOT NULL AND e.empresa_correo <> '')");
        }
        if (Boolean.TRUE.equals(conTelefono)) {
            whereSb.append(" AND (e.empresa_telefono IS NOT NULL AND e.empresa_telefono <> '')");
        }
        if (Boolean.TRUE.equals(conRepresentante)) {
            whereSb.append(" AND (e.empresa_representante_legal IS NOT NULL AND e.empresa_representante_legal <> '')");
        }

        String whereClause = whereSb.length() > 0 ? "WHERE 1=1" + whereSb : "WHERE 1=1";

        // Count
        String countSql = "SELECT COUNT(*) FROM tb_empresa e " + whereClause;
        Long totalElements = jdbc.queryForObject(countSql, Long.class, params.toArray());
        if (totalElements == null) totalElements = 0L;

        int totalPages = size > 0 ? (int) Math.ceil((double) totalElements / size) : 0;
        int offset = page * size;

        String selectSql =
                "SELECT e.id_empresa, e.ruc, e.empresa_nombre, e.empresa_nombre_comercial, " +
                "e.empresa_estado, e.empresa_condicion, e.empresa_departamento, e.empresa_provincia, " +
                "e.empresa_distrito, e.empresa_telefono, e.empresa_correo, e.empresa_representante_legal, " +
                "e.date_create, " +
                "(" +
                "  SELECT COUNT(DISTINCT p.id_persona) " +
                "  FROM tb_boleta_dato bd " +
                "  INNER JOIN tb_documento doc ON doc.id_documento = bd.id_documento " +
                "    AND doc.estado_revision IN ('SUBIDO','APROBADO') " +
                "  INNER JOIN tb_persona p ON p.id_persona = doc.id_persona " +
                "  WHERE bd.empresa_ruc = e.ruc" +
                ") AS trabajadores_count " +
                "FROM tb_empresa e " +
                whereClause +
                " ORDER BY e.date_create DESC LIMIT ? OFFSET ?";

        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(size);
        pageParams.add(offset);

        List<EmpresaListadoDto> content = jdbc.query(
                selectSql,
                pageParams.toArray(),
                (rs, rowNum) -> {
                    EmpresaListadoDto dto = new EmpresaListadoDto();
                    dto.setIdEmpresa(rs.getInt("id_empresa"));
                    dto.setRuc(rs.getString("ruc"));
                    dto.setEmpresaNombre(rs.getString("empresa_nombre"));
                    dto.setEmpresaNombreComercial(rs.getString("empresa_nombre_comercial"));
                    dto.setEmpresaEstado(rs.getString("empresa_estado"));
                    dto.setEmpresaCondicion(rs.getString("empresa_condicion"));
                    dto.setEmpresaDepartamento(rs.getString("empresa_departamento"));
                    dto.setEmpresaProvincia(rs.getString("empresa_provincia"));
                    dto.setEmpresaDistrito(rs.getString("empresa_distrito"));
                    dto.setEmpresaTelefono(rs.getString("empresa_telefono"));
                    dto.setEmpresaCorreo(rs.getString("empresa_correo"));
                    dto.setEmpresaRepresentanteLegal(rs.getString("empresa_representante_legal"));
                    dto.setTrabajadoresCount(rs.getLong("trabajadores_count"));
                    java.sql.Timestamp ts = rs.getTimestamp("date_create");
                    if (ts != null) {
                        dto.setDateCreate(ts.toLocalDateTime().toLocalDate().format(DATE_FMT));
                    }
                    return dto;
                }
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", content);
        result.put("totalElements", totalElements);
        result.put("totalPages", totalPages);
        result.put("page", page);
        result.put("size", size);
        return result;
    }

    // -------------------------------------------------------------------------
    // DETALLE
    // -------------------------------------------------------------------------

    public EmpresaDetalleDto obtenerDetalle(Integer idEmpresa) {
        Empresa empresa = empresaRepo.findById(idEmpresa)
                .orElse(null);
        if (empresa == null) return null;
        return toDetalleDto(empresa);
    }

    // -------------------------------------------------------------------------
    // TRABAJADORES
    // -------------------------------------------------------------------------

    public List<EmpresaTrabajadorDto> obtenerTrabajadores(Integer idEmpresa) {
        Empresa empresa = empresaRepo.findById(idEmpresa)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada: " + idEmpresa));

        String sql =
                "SELECT p.id_persona, p.dni, p.nombres, p.apellidos, p.telefono, " +
                "COALESCE(ms.total_matriculas, 0) AS total_matriculas, " +
                "COALESCE(ms.total_aprobados, 0) AS total_aprobados, " +
                "COALESCE(ms.total_desaprobados, 0) AS total_desaprobados, " +
                "COALESCE(ms.total_sin_resultado, 0) AS total_sin_resultado " +
                "FROM tb_boleta_dato bd " +
                "INNER JOIN tb_documento doc ON doc.id_documento = bd.id_documento " +
                "  AND doc.estado_revision IN ('SUBIDO','APROBADO') " +
                "INNER JOIN tb_persona p ON p.id_persona = doc.id_persona " +
                "LEFT JOIN (" +
                "  SELECT u.id_persona, " +
                "    COUNT(DISTINCT m.id_matricula) AS total_matriculas, " +
                "    COUNT(DISTINCT CASE WHEN s.estado_academico = 'APROBADO' THEN m.id_matricula END) AS total_aprobados, " +
                "    COUNT(DISTINCT CASE WHEN s.estado_academico = 'DESAPROBADO' THEN m.id_matricula END) AS total_desaprobados, " +
                "    COUNT(DISTINCT CASE WHEN (s.id_registro IS NULL OR s.estado_academico IS NULL " +
                "      OR s.estado_academico NOT IN ('APROBADO','DESAPROBADO')) THEN m.id_matricula END) AS total_sin_resultado " +
                "  FROM tb_usuario u " +
                "  INNER JOIN tb_registro r ON r.id_usuario = u.id_usuario " +
                "  INNER JOIN tb_matricula m ON m.id_registro = r.id_registro " +
                "  LEFT JOIN tb_seguimiento s ON s.id_registro = m.id_registro " +
                "  GROUP BY u.id_persona " +
                ") ms ON ms.id_persona = p.id_persona " +
                "WHERE bd.empresa_ruc = ? " +
                "GROUP BY p.id_persona, p.dni, p.nombres, p.apellidos, p.telefono, " +
                "ms.total_matriculas, ms.total_aprobados, ms.total_desaprobados, ms.total_sin_resultado " +
                "ORDER BY p.apellidos, p.nombres";

        return jdbc.query(sql, new Object[]{empresa.getRuc()}, (rs, rowNum) ->
                new EmpresaTrabajadorDto(
                        rs.getString("dni"),
                        rs.getString("nombres"),
                        rs.getString("apellidos"),
                        rs.getString("telefono"),
                        rs.getLong("total_matriculas"),
                        rs.getLong("total_aprobados"),
                        rs.getLong("total_desaprobados"),
                        rs.getLong("total_sin_resultado")
                )
        );
    }

    // -------------------------------------------------------------------------
    // EDITAR
    // -------------------------------------------------------------------------

    @Transactional
    public EmpresaDetalleDto editarEmpresa(Integer idEmpresa, EmpresaEditRequest req, Integer adminId) {
        Empresa empresa = empresaRepo.findById(idEmpresa)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada: " + idEmpresa));

        empresa.setEmpresaNombre(trimOrNull(req.empresaNombre()));
        empresa.setEmpresaNombreComercial(trimOrNull(req.empresaNombreComercial()));
        empresa.setEmpresaDireccion(trimOrNull(req.empresaDireccion()));
        empresa.setEmpresaEstado(trimOrNull(req.empresaEstado()));
        empresa.setEmpresaCondicion(trimOrNull(req.empresaCondicion()));
        empresa.setEmpresaDepartamento(trimOrNull(req.empresaDepartamento()));
        empresa.setEmpresaProvincia(trimOrNull(req.empresaProvincia()));
        empresa.setEmpresaDistrito(trimOrNull(req.empresaDistrito()));
        empresa.setEmpresaUbigeo(trimOrNull(req.empresaUbigeo()));
        empresa.setEmpresaTelefono(trimOrNull(req.empresaTelefono()));
        empresa.setEmpresaCorreo(trimOrNull(req.empresaCorreo()));
        empresa.setEmpresaRepresentanteLegal(trimOrNull(req.empresaRepresentanteLegal()));
        empresa.setEmpresaPaginaWeb(trimOrNull(req.empresaPaginaWeb()));
        empresa.setObservacion(trimOrNull(req.observacion()));
        empresa.setUserUpdate(adminId);

        Empresa saved = empresaRepo.save(empresa);

        sseBus.publish(new AdminSseEvent(
                "empresa.changed", "EMPRESA", "UPDATED",
                OffsetDateTime.now(), adminId,
                Map.of("idEmpresa", saved.getIdEmpresa())
        ));

        return toDetalleDto(saved);
    }

    // -------------------------------------------------------------------------
    // CHECK DESDE BOLETA DATO
    // -------------------------------------------------------------------------

    public Map<String, Object> checkDesdeBoletaDato(Integer idDocumento) {
        Map<String, Object> result = new LinkedHashMap<>();

        // Fetch boleta_dato by id_documento
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM tb_boleta_dato WHERE id_documento = ?", idDocumento);

        if (rows.isEmpty()) {
            throw new IllegalArgumentException("No existe boleta_dato para el documento: " + idDocumento);
        }

        Map<String, Object> bd = rows.get(0);

        String ruc = (String) bd.get("empresa_ruc");
        boolean rucValido = ruc != null && ruc.matches("^[0-9]{11}$");

        // Count non-blank empresa fields (excluding ruc) from the 12 empresa fields
        String[] camposEmpresa = {
            "empresa_nombre", "empresa_nombre_comercial", "empresa_direccion",
            "empresa_estado", "empresa_condicion", "empresa_departamento",
            "empresa_provincia", "empresa_distrito", "empresa_ubigeo",
            "empresa_telefono", "empresa_correo", "empresa_representante_legal"
        };
        int camposCompletos = 0;
        for (String campo : camposEmpresa) {
            Object val = bd.get(campo);
            if (val != null && !val.toString().isBlank()) {
                camposCompletos++;
            }
        }

        boolean puedeCrear = rucValido && camposCompletos >= 2;

        // Check existing empresa
        boolean tieneEmpresaExistente = false;
        Map<String, Object> empresaExistente = null;
        if (rucValido) {
            Optional<Empresa> opt = empresaRepo.findByRuc(ruc);
            if (opt.isPresent()) {
                tieneEmpresaExistente = true;
                Empresa e = opt.get();
                empresaExistente = new LinkedHashMap<>();
                empresaExistente.put("idEmpresa", e.getIdEmpresa());
                empresaExistente.put("ruc", e.getRuc());
                empresaExistente.put("empresaNombre", e.getEmpresaNombre());
            }
        }

        // Build datosBoletaDato map
        Map<String, Object> datosBoleta = new LinkedHashMap<>();
        datosBoleta.put("empresaRuc", ruc);
        datosBoleta.put("empresaNombre", bd.get("empresa_nombre"));
        datosBoleta.put("empresaNombreComercial", bd.get("empresa_nombre_comercial"));
        datosBoleta.put("empresaDireccion", bd.get("empresa_direccion"));
        datosBoleta.put("empresaEstado", bd.get("empresa_estado"));
        datosBoleta.put("empresaCondicion", bd.get("empresa_condicion"));
        datosBoleta.put("empresaDepartamento", bd.get("empresa_departamento"));
        datosBoleta.put("empresaProvincia", bd.get("empresa_provincia"));
        datosBoleta.put("empresaDistrito", bd.get("empresa_distrito"));
        datosBoleta.put("empresaUbigeo", bd.get("empresa_ubigeo"));
        datosBoleta.put("empresaTelefono", bd.get("empresa_telefono"));
        datosBoleta.put("empresaCorreo", bd.get("empresa_correo"));
        datosBoleta.put("empresaRepresentanteLegal", bd.get("empresa_representante_legal"));

        result.put("rucValido", rucValido);
        result.put("camposCompletos", camposCompletos);
        result.put("puedeCrear", puedeCrear);
        result.put("tieneEmpresaExistente", tieneEmpresaExistente);
        result.put("empresaExistente", empresaExistente);
        result.put("datosBoletaDato", datosBoleta);
        return result;
    }

    // -------------------------------------------------------------------------
    // CREAR DESDE BOLETA DATO
    // -------------------------------------------------------------------------

    @Transactional
    public Empresa crearDesdeBoletaDato(Integer idDocumento, Integer adminId) {
        BoletaDato boleta = boletaDatoRepo.findById(idDocumento)
                .orElseThrow(() -> new IllegalArgumentException("No existe boleta_dato para el documento: " + idDocumento));

        String ruc = boleta.getEmpresaRuc();
        if (ruc == null || !ruc.matches("^[0-9]{11}$")) {
            throw new IllegalArgumentException("RUC inválido en boleta_dato: " + ruc);
        }

        if (empresaRepo.findByRuc(ruc).isPresent()) {
            throw new IllegalStateException("Ya existe una empresa con el RUC: " + ruc);
        }

        Empresa empresa = new Empresa();
        empresa.setRuc(ruc);
        empresa.setEmpresaNombre(trimOrNull(boleta.getEmpresaNombre()));
        empresa.setEmpresaNombreComercial(trimOrNull(boleta.getEmpresaNombreComercial()));
        empresa.setEmpresaDireccion(trimOrNull(boleta.getEmpresaDireccion()));
        empresa.setEmpresaEstado(trimOrNull(boleta.getEmpresaEstado()));
        empresa.setEmpresaCondicion(trimOrNull(boleta.getEmpresaCondicion()));
        empresa.setEmpresaDepartamento(trimOrNull(boleta.getEmpresaDepartamento()));
        empresa.setEmpresaProvincia(trimOrNull(boleta.getEmpresaProvincia()));
        empresa.setEmpresaDistrito(trimOrNull(boleta.getEmpresaDistrito()));
        empresa.setEmpresaUbigeo(trimOrNull(boleta.getEmpresaUbigeo()));
        empresa.setEmpresaTelefono(trimOrNull(boleta.getEmpresaTelefono()));
        empresa.setEmpresaCorreo(trimOrNull(boleta.getEmpresaCorreo()));
        empresa.setEmpresaRepresentanteLegal(trimOrNull(boleta.getEmpresaRepresentanteLegal()));
        empresa.setUserCreate(adminId);

        Empresa saved = empresaRepo.save(empresa);

        // Link idEmpresa back to tb_boleta_dato via raw SQL (field not in entity yet)
        jdbc.update("UPDATE tb_boleta_dato SET id_empresa = ? WHERE id_documento = ?",
                saved.getIdEmpresa(), idDocumento);

        sseBus.publish(new AdminSseEvent(
                "empresa.changed", "EMPRESA", "CREATED",
                OffsetDateTime.now(), adminId,
                Map.of("idEmpresa", saved.getIdEmpresa())
        ));

        return saved;
    }

    // -------------------------------------------------------------------------
    // ACTUALIZAR DESDE BOLETA DATO
    // -------------------------------------------------------------------------

    @Transactional
    public Empresa actualizarDesdeBoletaDato(Integer idDocumento, Integer adminId) {
        BoletaDato boleta = boletaDatoRepo.findById(idDocumento)
                .orElseThrow(() -> new IllegalArgumentException("No existe boleta_dato para el documento: " + idDocumento));

        String ruc = boleta.getEmpresaRuc();
        if (ruc == null || !ruc.matches("^[0-9]{11}$")) {
            throw new IllegalArgumentException("RUC inválido en boleta_dato: " + ruc);
        }

        Empresa empresa = empresaRepo.findByRuc(ruc)
                .orElseThrow(() -> new IllegalArgumentException("No existe empresa con RUC: " + ruc));

        // Update only non-null/non-blank fields from boleta (don't overwrite existing non-null with null)
        if (isNotBlank(boleta.getEmpresaNombre()))
            empresa.setEmpresaNombre(boleta.getEmpresaNombre().trim());
        if (isNotBlank(boleta.getEmpresaNombreComercial()))
            empresa.setEmpresaNombreComercial(boleta.getEmpresaNombreComercial().trim());
        if (isNotBlank(boleta.getEmpresaDireccion()))
            empresa.setEmpresaDireccion(boleta.getEmpresaDireccion().trim());
        if (isNotBlank(boleta.getEmpresaEstado()))
            empresa.setEmpresaEstado(boleta.getEmpresaEstado().trim());
        if (isNotBlank(boleta.getEmpresaCondicion()))
            empresa.setEmpresaCondicion(boleta.getEmpresaCondicion().trim());
        if (isNotBlank(boleta.getEmpresaDepartamento()))
            empresa.setEmpresaDepartamento(boleta.getEmpresaDepartamento().trim());
        if (isNotBlank(boleta.getEmpresaProvincia()))
            empresa.setEmpresaProvincia(boleta.getEmpresaProvincia().trim());
        if (isNotBlank(boleta.getEmpresaDistrito()))
            empresa.setEmpresaDistrito(boleta.getEmpresaDistrito().trim());
        if (isNotBlank(boleta.getEmpresaUbigeo()))
            empresa.setEmpresaUbigeo(boleta.getEmpresaUbigeo().trim());
        if (isNotBlank(boleta.getEmpresaTelefono()))
            empresa.setEmpresaTelefono(boleta.getEmpresaTelefono().trim());
        if (isNotBlank(boleta.getEmpresaCorreo()))
            empresa.setEmpresaCorreo(boleta.getEmpresaCorreo().trim());
        if (isNotBlank(boleta.getEmpresaRepresentanteLegal()))
            empresa.setEmpresaRepresentanteLegal(boleta.getEmpresaRepresentanteLegal().trim());

        empresa.setUserUpdate(adminId);

        Empresa saved = empresaRepo.save(empresa);

        // Link idEmpresa back to tb_boleta_dato via raw SQL
        jdbc.update("UPDATE tb_boleta_dato SET id_empresa = ? WHERE id_documento = ?",
                saved.getIdEmpresa(), idDocumento);

        sseBus.publish(new AdminSseEvent(
                "empresa.changed", "EMPRESA", "UPDATED",
                OffsetDateTime.now(), adminId,
                Map.of("idEmpresa", saved.getIdEmpresa())
        ));

        return saved;
    }

    // -------------------------------------------------------------------------
    // CONTACTOS
    // -------------------------------------------------------------------------

    public List<EmpresaContactoDto> listarContactos(Integer idEmpresa) {
        return contactoRepo.findByEmpresaIdEmpresaOrderByDateCreateAsc(idEmpresa)
                .stream()
                .map(c -> new EmpresaContactoDto(
                        c.getIdContacto(),
                        c.getTipoContacto(),
                        c.getSubtipoContacto(),
                        c.getValor(),
                        c.getObservacion(),
                        c.getDateCreate() != null ? c.getDateCreate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : null
                ))
                .toList();
    }

    @Transactional
    public EmpresaContactoDto agregarContacto(Integer idEmpresa, EmpresaContactoRequest req, Integer adminId) {
        if (req.tipoContacto() == null || req.tipoContacto().isBlank())
            throw new IllegalArgumentException("tipo_contacto es obligatorio");
        if (req.valor() == null || req.valor().isBlank())
            throw new IllegalArgumentException("valor es obligatorio");

        String tipo = req.tipoContacto().trim().toUpperCase();
        String valor = req.valor().trim();

        Empresa empresa = empresaRepo.findById(idEmpresa)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada: " + idEmpresa));

        if (contactoRepo.findByEmpresaIdEmpresaAndTipoContactoAndValor(idEmpresa, tipo, valor).isPresent()) {
            throw new IllegalStateException("Ya existe un contacto con el mismo tipo y valor para esta empresa");
        }

        EmpresaContacto c = new EmpresaContacto();
        c.setEmpresa(empresa);
        c.setTipoContacto(tipo);
        c.setSubtipoContacto(trimOrNull(req.subtipoContacto()) != null ? req.subtipoContacto().trim().toUpperCase() : null);
        c.setValor(valor);
        c.setObservacion(trimOrNull(req.observacion()));
        c.setUserCreate(adminId);
        EmpresaContacto saved = contactoRepo.save(c);

        sseBus.publish(new AdminSseEvent("empresa.changed", "EMPRESA", "CONTACTO_ADDED",
                OffsetDateTime.now(), adminId, Map.of("idEmpresa", idEmpresa)));

        return new EmpresaContactoDto(saved.getIdContacto(), saved.getTipoContacto(), saved.getSubtipoContacto(),
                saved.getValor(), saved.getObservacion(),
                saved.getDateCreate() != null ? saved.getDateCreate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : null);
    }

    @Transactional
    public EmpresaContactoDto editarContacto(Integer idContacto, EmpresaContactoRequest req, Integer adminId) {
        EmpresaContacto c = contactoRepo.findById(idContacto)
                .orElseThrow(() -> new IllegalArgumentException("Contacto no encontrado: " + idContacto));

        if (req.tipoContacto() != null && !req.tipoContacto().isBlank())
            c.setTipoContacto(req.tipoContacto().trim().toUpperCase());
        if (req.subtipoContacto() != null)
            c.setSubtipoContacto(req.subtipoContacto().isBlank() ? null : req.subtipoContacto().trim().toUpperCase());
        if (req.valor() != null && !req.valor().isBlank())
            c.setValor(req.valor().trim());
        c.setObservacion(trimOrNull(req.observacion()));
        c.setUserUpdate(adminId);
        EmpresaContacto saved = contactoRepo.save(c);

        return new EmpresaContactoDto(saved.getIdContacto(), saved.getTipoContacto(), saved.getSubtipoContacto(),
                saved.getValor(), saved.getObservacion(),
                saved.getDateCreate() != null ? saved.getDateCreate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : null);
    }

    @Transactional
    public void eliminarContacto(Integer idContacto) {
        if (!contactoRepo.existsById(idContacto))
            throw new IllegalArgumentException("Contacto no encontrado: " + idContacto);
        contactoRepo.deleteById(idContacto);
    }

    // -------------------------------------------------------------------------
    // ACTIVIDADES ECONÓMICAS
    // -------------------------------------------------------------------------

    public List<EmpresaActividadDto> listarActividades(Integer idEmpresa) {
        return actividadRepo.findByEmpresaIdEmpresaOrderByDateCreateAsc(idEmpresa)
                .stream()
                .map(a -> new EmpresaActividadDto(
                        a.getIdActividad(),
                        a.getActividad(),
                        a.getObservacion(),
                        a.getDateCreate() != null ? a.getDateCreate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : null
                ))
                .toList();
    }

    @Transactional
    public EmpresaActividadDto agregarActividad(Integer idEmpresa, EmpresaActividadRequest req, Integer adminId) {
        if (req.actividad() == null || req.actividad().isBlank())
            throw new IllegalArgumentException("actividad es obligatoria");

        String actividad = req.actividad().trim();

        Empresa empresa = empresaRepo.findById(idEmpresa)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada: " + idEmpresa));

        if (actividadRepo.findByEmpresaIdEmpresaAndActividad(idEmpresa, actividad).isPresent()) {
            throw new IllegalStateException("Ya existe esa actividad para esta empresa");
        }

        EmpresaActividad a = new EmpresaActividad();
        a.setEmpresa(empresa);
        a.setActividad(actividad);
        a.setObservacion(trimOrNull(req.observacion()));
        a.setUserCreate(adminId);
        EmpresaActividad saved = actividadRepo.save(a);

        sseBus.publish(new AdminSseEvent("empresa.changed", "EMPRESA", "ACTIVIDAD_ADDED",
                OffsetDateTime.now(), adminId, Map.of("idEmpresa", idEmpresa)));

        return new EmpresaActividadDto(saved.getIdActividad(), saved.getActividad(), saved.getObservacion(),
                saved.getDateCreate() != null ? saved.getDateCreate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : null);
    }

    @Transactional
    public EmpresaActividadDto editarActividad(Integer idActividad, EmpresaActividadRequest req, Integer adminId) {
        EmpresaActividad a = actividadRepo.findById(idActividad)
                .orElseThrow(() -> new IllegalArgumentException("Actividad no encontrada: " + idActividad));

        if (req.actividad() != null && !req.actividad().isBlank())
            a.setActividad(req.actividad().trim());
        a.setObservacion(trimOrNull(req.observacion()));
        a.setUserUpdate(adminId);
        EmpresaActividad saved = actividadRepo.save(a);

        return new EmpresaActividadDto(saved.getIdActividad(), saved.getActividad(), saved.getObservacion(),
                saved.getDateCreate() != null ? saved.getDateCreate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : null);
    }

    @Transactional
    public void eliminarActividad(Integer idActividad) {
        if (!actividadRepo.existsById(idActividad))
            throw new IllegalArgumentException("Actividad no encontrada: " + idActividad);
        actividadRepo.deleteById(idActividad);
    }

    // -------------------------------------------------------------------------
    // ELIMINAR EMPRESA (física, con limpieza previa)
    // -------------------------------------------------------------------------

    @Transactional
    public void eliminarEmpresa(Integer idEmpresa, Integer adminId) {
        if (!empresaRepo.existsById(idEmpresa))
            throw new IllegalArgumentException("Empresa no encontrada: " + idEmpresa);

        // Limpiar referencias en tb_boleta_dato
        jdbc.update("UPDATE tb_boleta_dato SET id_empresa = NULL WHERE id_empresa = ?", idEmpresa);

        // tb_empresa_contacto y tb_empresa_actividad tienen ON DELETE CASCADE → se eliminan automáticamente

        empresaRepo.deleteById(idEmpresa);

        sseBus.publish(new AdminSseEvent("empresa.changed", "EMPRESA", "DELETED",
                OffsetDateTime.now(), adminId, Map.of("idEmpresa", idEmpresa)));
    }

    // -------------------------------------------------------------------------
    // CONSULTAR RUC PARA EMPRESA (rellena campos vacíos)
    // -------------------------------------------------------------------------

    public Map<String, Object> consultarRucParaEmpresa(Integer idEmpresa) {
        Empresa empresa = empresaRepo.findById(idEmpresa)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada: " + idEmpresa));

        RucConsultaService.RucApiResp resp = rucConsultaService.consultarRuc(empresa.getRuc());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ruc", resp.ruc());
        result.put("razonSocial", resp.razonSocial());
        result.put("nombreComercial", resp.nombreComercial());
        result.put("direccion", resp.direccion());
        result.put("estado", resp.estado());
        result.put("condicion", resp.condicion());
        result.put("departamento", resp.departamento());
        result.put("provincia", resp.provincia());
        result.put("distrito", resp.distrito());
        result.put("ubigeo", resp.ubigeo());
        return result;
    }

    // -------------------------------------------------------------------------
    // HELPERS
    // -------------------------------------------------------------------------

    private EmpresaDetalleDto toDetalleDto(Empresa e) {
        EmpresaDetalleDto dto = new EmpresaDetalleDto();
        dto.setIdEmpresa(e.getIdEmpresa());
        dto.setRuc(e.getRuc());
        dto.setEmpresaNombre(e.getEmpresaNombre());
        dto.setEmpresaNombreComercial(e.getEmpresaNombreComercial());
        dto.setEmpresaDireccion(e.getEmpresaDireccion());
        dto.setEmpresaEstado(e.getEmpresaEstado());
        dto.setEmpresaCondicion(e.getEmpresaCondicion());
        dto.setEmpresaDepartamento(e.getEmpresaDepartamento());
        dto.setEmpresaProvincia(e.getEmpresaProvincia());
        dto.setEmpresaDistrito(e.getEmpresaDistrito());
        dto.setEmpresaUbigeo(e.getEmpresaUbigeo());
        dto.setEmpresaTelefono(e.getEmpresaTelefono());
        dto.setEmpresaCorreo(e.getEmpresaCorreo());
        dto.setEmpresaRepresentanteLegal(e.getEmpresaRepresentanteLegal());
        dto.setEmpresaPaginaWeb(e.getEmpresaPaginaWeb());
        dto.setObservacion(e.getObservacion());
        dto.setDateCreate(e.getDateCreate());
        dto.setDateUpdate(e.getDateUpdate());
        dto.setUserCreate(e.getUserCreate());
        dto.setUserUpdate(e.getUserUpdate());
        dto.setCompletitudPct(completitud(e));
        return dto;
    }

    private int completitud(Empresa e) {
        String[] vals = {
            e.getEmpresaNombre(),
            e.getEmpresaTelefono(),
            e.getEmpresaCorreo(),
            e.getEmpresaRepresentanteLegal(),
            e.getEmpresaEstado(),
            e.getEmpresaCondicion(),
            e.getEmpresaDepartamento(),
            e.getEmpresaProvincia()
        };
        int filled = 0;
        for (String v : vals) {
            if (v != null && !v.isBlank()) filled++;
        }
        return Math.round((filled * 100f) / vals.length);
    }

    private String trimOrNull(String s) {
        if (s == null) return null;
        String trimmed = s.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }

    private long toLong(Object val) {
        if (val == null) return 0L;
        if (val instanceof Number) return ((Number) val).longValue();
        return Long.parseLong(val.toString());
    }
}
