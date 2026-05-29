package com.cona.capacitacion.controller.api.llamadas;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.cona.capacitacion.service.SeguimientoLlamadasService;
import com.cona.capacitacion.service.alamo.AlamoWebhookService;
import com.cona.capacitacion.web.util.WebSessionUtil;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/llamadas")
public class SeguimientoLlamadasController {

    @Autowired private SeguimientoLlamadasService llamadasService;
    @Autowired private AlamoWebhookService        alamoWebhook;
    @Autowired private WebSessionUtil             sessionUtil;

    @GetMapping("/asistencia/{idAsistencia}")
    public List<Map<String, Object>> obtenerLlamadasPorAsistencia(@PathVariable int idAsistencia) {
        return llamadasService.obtenerLlamadasPorAsistencia(idAsistencia);
    }

    @PostMapping("/guardar")
    public void guardarLlamadas(@RequestBody List<Map<String, Object>> data, HttpSession session) {
        llamadasService.guardarLlamadas(data);

        Integer idAdmin = sessionUtil.getUserId(session);
        log.info("[ALAMO-WEBHOOK] guardarLlamadas → idAdmin={} items={}", idAdmin, data.size());

        if (idAdmin != null) {
            for (Map<String, Object> item : data) {
                String resultado = item.containsKey("resultado")   ? String.valueOf(item.get("resultado"))   : null;
                String obs       = item.containsKey("observacion") ? String.valueOf(item.get("observacion")) : null;
                Object idAsist   = item.get("idAsistencia");
                Integer idReg    = idAsist instanceof Number n ? n.intValue() : null;
                log.info("[ALAMO-WEBHOOK] enviando LLAMADA → resultado={} idAsistencia={}", resultado, idReg);
                alamoWebhook.enviarEvento(idAdmin, "LLAMADA", "LLAMADA", resultado, obs, idReg);
            }
        } else {
            log.warn("[ALAMO-WEBHOOK] idAdmin null → no se envía webhook de llamada");
        }
    }
}
