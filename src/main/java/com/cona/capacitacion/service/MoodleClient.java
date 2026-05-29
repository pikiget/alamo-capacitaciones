package com.cona.capacitacion.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.cona.capacitacion.repository.IUsuarioRepository;
import com.cona.capacitacion.dto.scorm.ScormTrackingSnapshot;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestTemplate;
import com.cona.capacitacion.model.Persona;
import com.cona.capacitacion.model.Usuario;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import java.math.RoundingMode;

@Service
@RequiredArgsConstructor
public class MoodleClient {

	
	@Value("${moodle.base-url}")
	private String moodleBaseUrl;

	@Value("${moodle.token}")
	private String moodleToken;
	
	private final RestTemplate restTemplate = new RestTemplate();
	private final IUsuarioRepository usuarioRepo;
	
	
    public Integer crearUsuarioEnMoodle(Persona perso, Usuario usr) {
        String url = moodleBaseUrl + "/webservice/rest/server.php";

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("wstoken", moodleToken);
        params.add("wsfunction", "core_user_create_users");
        params.add("moodlewsrestformat", "json");

        String username = usr.getUsername();
        String password = usr.getContra(); // revisar luego estrategia de password
        String firstname = perso.getNombres();
        String lastname = perso.getApellidos();
        String email = usr.getCorreo();

        if (username == null || username.isBlank()) {
            throw new IllegalStateException("El usuario no tiene username para crear cuenta Moodle.");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("No se cuenta con contraseña válida para crear cuenta Moodle.");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalStateException("El usuario no tiene correo válido.");
        }

        params.add("users[0][username]", username);
        params.add("users[0][password]", password);
        params.add("users[0][firstname]", firstname != null ? firstname : "Usuario");
        params.add("users[0][lastname]", lastname != null ? lastname : "Plataforma");
        params.add("users[0][email]", email);
        params.add("users[0][idnumber]", perso.getDni() != null ? perso.getDni() : username);
        params.add("users[0][country]", "PE");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<String> response = restTemplate.postForEntity(
                url,
                new HttpEntity<>(params, headers),
                String.class
        );

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new RuntimeException("Error HTTP al crear usuario en Moodle.");
        }

        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());

            if (root.has("exception")) {
                throw new RuntimeException("Moodle error: " + root.path("message").asText());
            }

            Integer newId = root.get(0).get("id").asInt();
            usr.setMoodleUserId(newId);
            usuarioRepo.save(usr);
            return newId;

        } catch (Exception e) {
            throw new RuntimeException("No se pudo procesar la respuesta de creación de usuario Moodle: " + e.getMessage(), e);
        }
    }

	
    
    public void updateUserPassword(Integer moodleUserId, String newPassword) {
        if (moodleUserId == null) {
            throw new IllegalArgumentException("moodleUserId es obligatorio.");
        }
        if (newPassword == null || newPassword.isBlank()) {
            throw new IllegalArgumentException("La nueva contraseña es obligatoria.");
        }

        String url = moodleBaseUrl + "/webservice/rest/server.php";

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("wstoken", moodleToken);
        params.add("wsfunction", "core_user_update_users");
        params.add("moodlewsrestformat", "json");

        params.add("users[0][id]", String.valueOf(moodleUserId));
        params.add("users[0][password]", newPassword);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<String> response = restTemplate.postForEntity(
                url,
                new HttpEntity<>(params, headers),
                String.class
        );

        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new RuntimeException("Error HTTP al actualizar contraseña en Moodle.");
        }

        String body = response.getBody();
        if (body != null && body.contains("\"exception\"")) {
            throw new RuntimeException("Moodle devolvió un error al actualizar contraseña: " + body);
        }
    }
    
    
    public void syncPasswordFromPlataforma(Usuario usr, String newPassword) {
        if (usr == null) {
            throw new IllegalArgumentException("Usuario inválido.");
        }

        Integer moodleUserId = ensureMoodleUser(usr);
        updateUserPassword(moodleUserId, newPassword);
    }
    
    
    public void updateUserProfile(Integer moodleUserId, Usuario usr) {
    	
        if (moodleUserId == null) {
            throw new IllegalArgumentException("moodleUserId es obligatorio.");
        }
        if (usr == null) {
            throw new IllegalArgumentException("Usuario inválido.");
        }
        if (usr.getPersona() == null) {
            throw new IllegalArgumentException("El usuario no tiene persona asociada.");
        }

        Persona perso = usr.getPersona();
        
        String nuevoEmail = safeRequiredEmail(usr.getCorreo());

        Integer existingByEmail = findMoodleUserIdByEmail(nuevoEmail);
        if (existingByEmail != null && !existingByEmail.equals(moodleUserId)) {
            throw new IllegalArgumentException("El correo ya está registrado en otra cuenta de Moodle.");
        }
        
        String url = moodleBaseUrl + "/webservice/rest/server.php";

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("wstoken", moodleToken);
        params.add("wsfunction", "core_user_update_users");
        params.add("moodlewsrestformat", "json");

        params.add("users[0][id]", String.valueOf(moodleUserId));
        params.add("users[0][firstname]", safeMoodleValue(perso.getNombres(), "Usuario"));
        params.add("users[0][lastname]", safeMoodleValue(perso.getApellidos(), "Plataforma"));
        params.add("users[0][email]", safeRequiredEmail(usr.getCorreo()));
        params.add("users[0][idnumber]", safeMoodleValue(perso.getDni(), usr.getUsername()));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<String> response = restTemplate.postForEntity(
                url,
                new HttpEntity<>(params, headers),
                String.class
        );

        String body = response.getBody();
        System.out.println("Moodle update profile HTTP: " + response.getStatusCode());
        System.out.println("Moodle update profile BODY: " + body);

        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new RuntimeException("Error HTTP al actualizar datos del usuario en Moodle.");
        }

        if (body != null && body.contains("\"exception\"")) {
            throw new RuntimeException("Moodle devolvió un error al actualizar datos del usuario: " + body);
        }

        // Verificación inmediata
        JsonNode verificado = getMoodleUserById(moodleUserId);
        System.out.println("Moodle user verificado: " + verificado);

        String first = verificado.path("firstname").asText();
        String last = verificado.path("lastname").asText();
        String email = verificado.path("email").asText();
        String idnumber = verificado.path("idnumber").asText();

        if (!safeMoodleValue(perso.getNombres(), "Usuario").equals(first)
                || !safeMoodleValue(perso.getApellidos(), "Plataforma").equals(last)
                || !safeRequiredEmail(usr.getCorreo()).equalsIgnoreCase(email)
                || !safeMoodleValue(perso.getDni(), usr.getUsername()).equals(idnumber)) {
            throw new RuntimeException("Moodle no reflejó los cambios esperados en el perfil.");
        }
    }

    public JsonNode getMoodleUserById(Integer moodleUserId) {
        if (moodleUserId == null) {
            throw new IllegalArgumentException("moodleUserId es obligatorio.");
        }

        String url = moodleBaseUrl + "/webservice/rest/server.php";

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("wstoken", moodleToken);
        params.add("wsfunction", "core_user_get_users_by_field");
        params.add("moodlewsrestformat", "json");
        params.add("field", "id");
        params.add("values[0]", String.valueOf(moodleUserId));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<String> response = restTemplate.postForEntity(
                url,
                new HttpEntity<>(params, headers),
                String.class
        );

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new RuntimeException("No se pudo consultar el usuario en Moodle.");
        }

        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());

            if (root.has("exception")) {
                throw new RuntimeException("Moodle error al consultar usuario: " + root.path("message").asText());
            }

            if (!root.isArray() || root.isEmpty()) {
                throw new RuntimeException("Moodle no devolvió el usuario esperado.");
            }

            return root.get(0);

        } catch (Exception e) {
            throw new RuntimeException("Error procesando lectura de usuario Moodle: " + e.getMessage(), e);
        }
    }
    
    public void syncProfileFromPlataforma(Usuario usr) {
        if (usr == null) {
            throw new IllegalArgumentException("Usuario inválido.");
        }

        Integer moodleUserId = ensureMoodleUser(usr);
        updateUserProfile(moodleUserId, usr);
    }

    private String safeMoodleValue(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }

    private String safeOptional(String value) {
        return value == null ? "" : value.trim();
    }

    private String safeRequiredEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("El correo es obligatorio para sincronizar con Moodle.");
        }
        return email.trim();
    }
    
    
    public Integer ensureMoodleUser(Usuario usr) {
        if (usr == null) {
            throw new IllegalArgumentException("Usuario inválido.");
        }
        if (usr.getPersona() == null) {
            throw new IllegalStateException("El usuario no tiene persona asociada.");
        }

        Integer moodleUserId = usr.getMoodleUserId();

        if (moodleUserId != null) {
            boolean exists = existsMoodleUserById(moodleUserId);
            if (exists) {
                return moodleUserId;
            }
        }

        Integer foundByUsername = findMoodleUserIdByUsername(usr.getUsername());
        if (foundByUsername != null) {
            usr.setMoodleUserId(foundByUsername);
            usuarioRepo.save(usr);
            return foundByUsername;
        }

        return crearUsuarioEnMoodle(usr.getPersona(), usr);
    }
	
	
    public void enrolUserToCourse(Integer moodleUserId, Integer moodleCourseId) {
        if (moodleUserId == null) {
            throw new IllegalArgumentException("moodleUserId es obligatorio.");
        }
        if (moodleCourseId == null) {
            throw new IllegalArgumentException("moodleCourseId es obligatorio.");
        }

        String url = moodleBaseUrl + "/webservice/rest/server.php";

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("wstoken", moodleToken);
        params.add("wsfunction", "enrol_manual_enrol_users");
        params.add("moodlewsrestformat", "json");
        params.add("enrolments[0][roleid]", "5");
        params.add("enrolments[0][userid]", String.valueOf(moodleUserId));
        params.add("enrolments[0][courseid]", String.valueOf(moodleCourseId));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<String> response = restTemplate.postForEntity(
                url,
                new HttpEntity<>(params, headers),
                String.class
        );

        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new RuntimeException("Error HTTP al matricular usuario en Moodle.");
        }

        String body = response.getBody();
        if (body != null && body.contains("\"exception\"")) {
            throw new RuntimeException("Moodle devolvió un error durante el enrolamiento: " + body);
        }
    }

    public boolean existsMoodleUserById(Integer moodleUserId) {
        if (moodleUserId == null) return false;

        String url = moodleBaseUrl + "/webservice/rest/server.php";

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("wstoken", moodleToken);
        params.add("wsfunction", "core_user_get_users_by_field");
        params.add("moodlewsrestformat", "json");

        params.add("field", "id");
        params.add("values[0]", String.valueOf(moodleUserId));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<String> response = restTemplate.postForEntity(
                url,
                new HttpEntity<>(params, headers),
                String.class
        );

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            return false;
        }

        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());

            if (root.has("exception")) {
                return false;
            }

            return root.isArray() && root.size() > 0;

        } catch (Exception e) {
            return false;
        }
    }

    
    public Integer findMoodleUserIdByEmail(String email) {
        if (email == null || email.isBlank()) return null;

        String url = moodleBaseUrl + "/webservice/rest/server.php";

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("wstoken", moodleToken);
        params.add("wsfunction", "core_user_get_users_by_field");
        params.add("moodlewsrestformat", "json");
        params.add("field", "email");
        params.add("values[0]", email.trim());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<String> response = restTemplate.postForEntity(
                url,
                new HttpEntity<>(params, headers),
                String.class
        );

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new RuntimeException("Error HTTP al buscar email en Moodle.");
        }

        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());

            if (root.has("exception")) {
                throw new RuntimeException("Moodle error: " + root.path("message").asText());
            }

            if (root.isArray() && root.size() > 0) {
                return root.get(0).get("id").asInt();
            }

            return null;

        } catch (Exception e) {
            throw new RuntimeException("Error procesando búsqueda por email en Moodle: " + e.getMessage(), e);
        }
    }
    
    public Integer findMoodleUserIdByUsername(String username) {
        if (username == null || username.isBlank()) return null;

        String url = moodleBaseUrl + "/webservice/rest/server.php";

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("wstoken", moodleToken);
        params.add("wsfunction", "core_user_get_users_by_field");
        params.add("moodlewsrestformat", "json");

        params.add("field", "username");
        params.add("values[0]", username);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<String> response = restTemplate.postForEntity(
                url,
                new HttpEntity<>(params, headers),
                String.class
        );

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new RuntimeException("Error HTTP al buscar usuario en Moodle.");
        }

        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());

            if (root.has("exception")) {
                throw new RuntimeException("Moodle error: " + root.path("message").asText());
            }

            if (root.isArray() && root.size() > 0) {
                return root.get(0).get("id").asInt();
            }

            return null;

        } catch (Exception e) {
            throw new RuntimeException("Error procesando búsqueda de usuario Moodle: " + e.getMessage(), e);
        }
    }
    
    
    
    // Método BASE para seguimiento: actividades completadas
    public JsonNode getActivitiesCompletionStatus(Integer moodleUserId, Integer moodleCourseId) {
        if (moodleUserId == null) {
            throw new IllegalArgumentException("moodleUserId es obligatorio.");
        }
        if (moodleCourseId == null) {
            throw new IllegalArgumentException("moodleCourseId es obligatorio.");
        }

        String url = moodleBaseUrl + "/webservice/rest/server.php";

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("wstoken", moodleToken);
        params.add("wsfunction", "core_completion_get_activities_completion_status");
        params.add("moodlewsrestformat", "json");
        params.add("userid", String.valueOf(moodleUserId));
        params.add("courseid", String.valueOf(moodleCourseId));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<String> response = restTemplate.postForEntity(
                url,
                new HttpEntity<>(params, headers),
                String.class
        );

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new RuntimeException("Error HTTP consultando completion de actividades.");
        }

        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());

            if (root.has("exception")) {
                throw new RuntimeException("Moodle error: " + root.path("message").asText());
            }

            return root;
        } catch (Exception e) {
            throw new RuntimeException("No se pudo procesar completion de actividades: " + e.getMessage(), e);
        }
    }
    
    
    // Método base: completitud del curso
    public JsonNode getCourseCompletionStatus(Integer moodleUserId, Integer moodleCourseId) {
        if (moodleUserId == null) {
            throw new IllegalArgumentException("moodleUserId es obligatorio.");
        }
        if (moodleCourseId == null) {
            throw new IllegalArgumentException("moodleCourseId es obligatorio.");
        }

        String url = moodleBaseUrl + "/webservice/rest/server.php";

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("wstoken", moodleToken);
        params.add("wsfunction", "core_completion_get_course_completion_status");
        params.add("moodlewsrestformat", "json");
        params.add("userid", String.valueOf(moodleUserId));
        params.add("courseid", String.valueOf(moodleCourseId));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<String> response = restTemplate.postForEntity(
                url,
                new HttpEntity<>(params, headers),
                String.class
        );

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new RuntimeException("Error HTTP consultando completion del curso.");
        }

        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());

            if (root.has("exception")) {
                throw new RuntimeException("Moodle error: " + root.path("message").asText());
            }

            return root;
        } catch (Exception e) {
            throw new RuntimeException("No se pudo procesar completion del curso: " + e.getMessage(), e);
        }
    }
    
    
    // Derivados de los anteriores
    
    public BigDecimal calcularProgresoCurso(Integer moodleUserId, Integer moodleCourseId) {
        JsonNode root = getActivitiesCompletionStatus(moodleUserId, moodleCourseId);

        JsonNode statuses = root.path("statuses");
        if (!statuses.isArray() || statuses.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        int total = 0;
        int completadas = 0;

        for (JsonNode item : statuses) {
            total++;

            // Ajustar con respuesta real de Moodle.
            // En muchas instalaciones el estado viene en "state".
            int state = item.path("state").asInt(0);

            // Regla simple:
            // considerar completada cuando state > 0
            if (state > 0) {
                completadas++;
            }
        }

        if (total == 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        return BigDecimal.valueOf((completadas * 100.0) / total)
                .setScale(2, RoundingMode.HALF_UP);
    }
    
    public Boolean estaCursoCompletado(Integer moodleUserId, Integer moodleCourseId) {
        JsonNode root = getCourseCompletionStatus(moodleUserId, moodleCourseId);
        JsonNode completion = root.path("completionstatus");

        if (completion.isMissingNode()) {
            return false;
        }

        return completion.path("completed").asBoolean(false);
    }
    
    public LocalDateTime obtenerFechaFinalizacionCurso(Integer moodleUserId, Integer moodleCourseId) {
        JsonNode root = getCourseCompletionStatus(moodleUserId, moodleCourseId);
        JsonNode completion = root.path("completionstatus");

        long timeCompleted = completion.path("timecompleted").asLong(0);
        if (timeCompleted <= 0) {
            return null;
        }

        return LocalDateTime.ofInstant(
                Instant.ofEpochSecond(timeCompleted),
                ZoneId.systemDefault()
        );
    }
    
    
    public ScormTrackingSnapshot obtenerTrackingBasico(Integer moodleUserId, Integer moodleCourseId) {
        BigDecimal progreso = calcularProgresoCurso(moodleUserId, moodleCourseId);

        Boolean cursoCompletado = false;
        LocalDateTime fechaFinalizacion = null;
        String syncStatus = "SYNC_OK";

        try {
            cursoCompletado = estaCursoCompletado(moodleUserId, moodleCourseId);
            fechaFinalizacion = obtenerFechaFinalizacionCurso(moodleUserId, moodleCourseId);
        } catch (Exception e) {
            // Si Moodle no tiene criterios de finalización, no rompas todo el tracking
            String msg = e.getMessage() != null ? e.getMessage() : "";
            if (msg.contains("No hay criterios establecidos para la terminación de este curso")) {
                syncStatus = "SYNC_OK_SIN_CRITERIOS_FINALIZACION";
            } else {
                throw e;
            }
        }

        // Fallback funcional: aprobado por progreso completo
        Boolean aprobado = progreso != null && progreso.compareTo(new BigDecimal("100.00")) >= 0;

        // Si Moodle no da fecha finalización pero el progreso ya llegó a 100,
        // se deja null aquí y se completa luego en ScormTrackingService si hace falta.
        return ScormTrackingSnapshot.builder()
                .progresoPorcentaje(progreso)
                .fechaFinalizacion(fechaFinalizacion)
                .aprobado(aprobado)
                .cursoCompletado(cursoCompletado != null ? cursoCompletado : false)
                .ultimoEstadoSync(syncStatus)
                .build();
    }
}
