package SkillLinkBackend.Notifications.consumers;

import SkillLinkBackend.Notifications.services.NotificacionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class DlqConsumer {

    private final NotificacionService notificacionService;

    @RabbitListener(queues = {
            "skilllink.publicaciones.dlq",
            "skilllink.suscripciones.dlq",
            "skilllink.usuarios.dlq"
    }, containerFactory = "rabbitDlqListenerContainerFactory")
    public void procesarMensajeFallido(Message message) {
        String payload = new String(message.getBody(), StandardCharsets.UTF_8);
        Map<String, Object> headers = message.getMessageProperties().getHeaders();

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> xDeathList = (List<Map<String, Object>>) headers.get("x-death");

        String colaOrigen = "Desconocida";
        String razon = "N/A";
        String exchangeOrigen = "N/A";
        Object reintentos = 0;

        Map<String, Object> detalles = new HashMap<>();
        detalles.put("colaDlq", message.getMessageProperties().getConsumerQueue());

        if (xDeathList != null && !xDeathList.isEmpty()) {
            Map<String, Object> deathHeader = xDeathList.get(0);
            colaOrigen = String.valueOf(deathHeader.get("queue"));
            razon = String.valueOf(deathHeader.get("reason"));
            exchangeOrigen = String.valueOf(deathHeader.get("exchange"));
            reintentos = deathHeader.get("count");
            detalles.put("routingKeys", deathHeader.get("routing-keys"));
            detalles.put("time", String.valueOf(deathHeader.get("time")));
            detalles.put("exchange", exchangeOrigen);
            detalles.put("reintentos", reintentos);
        }

        log.error("╔════════════════════════════════════════════════════════════════════════╗");
        log.error("║ [DLQ-ALERT] MENSAJE EN DEAD LETTER QUEUE DETECTADO                    ║");
        log.error("╠════════════════════════════════════════════════════════════════════════╣");
        log.error("║ Cola origen        : {}", colaOrigen);
        log.error("║ Razón del descarte : {}", razon);
        log.error("║ Intentos / Conteo  : {}", reintentos);
        log.error("║ Exchange original  : {}", exchangeOrigen);
        log.error("║ Contenido (Payload): {}", payload);
        log.error("╚════════════════════════════════════════════════════════════════════════╝");

        notificacionService.registrarDlq(colaOrigen, payload, razon, detalles);
    }
}
