package SkillLinkBackend.Notifications.consumers;

import SkillLinkBackend.Notifications.events.PublicacionInteractuadaEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Consumidor de seguridad y telemetría conductual.
 * Consumer Group: 'group-security-antibot'.
 * Lee el tópico de interacciones de forma desacoplada para detectar anomalías,
 * bots o scraping masivo de perfiles por ventanas deslizantes de tiempo.
 */
@Component
@Slf4j
public class AntiBotSecurityConsumer {

    // Ventana deslizante en memoria: IP -> Cola de timestamps de peticiones
    // (milisegundos)
    private final Map<String, Queue<Long>> historialPorIp = new ConcurrentHashMap<>();
    private static final int UMBRAL_PETICIONES = 20; // Más de 20 peticiones en 10 segundos = sospechoso
    private static final long VENTANA_TIEMPO_MS = 10_000;

    @KafkaListener(topics = "skilllink.publicacion.interacciones", groupId = "group-security-antibot", containerFactory = "kafkaListenerContainerFactory")
    public void auditarComportamiento(@Payload PublicacionInteractuadaEvent evento) {
        String ip = (evento.origenIp() != null && !evento.origenIp().isBlank())
                ? evento.origenIp()
                : "DESCONOCIDA";

        long ahora = System.currentTimeMillis();
        Queue<Long> colaTiempos = historialPorIp.computeIfAbsent(ip, k -> new ConcurrentLinkedQueue<>());

        colaTiempos.add(ahora);

        // Limpiar eventos fuera de la ventana de tiempo (últimos 10 segundos)
        while (!colaTiempos.isEmpty() && (ahora - colaTiempos.peek() > VENTANA_TIEMPO_MS)) {
            colaTiempos.poll();
        }

        // Evaluar umbral de ráfaga
        if (colaTiempos.size() > UMBRAL_PETICIONES) {
            log.warn("==========================================================================");
            log.warn("[SECURITY-ALERT] Potencial bot o scraping detectado desde IP: {}", ip);
            log.warn("[SECURITY-ALERT] Ráfaga: {} interacciones en menos de {} segundos.",
                    colaTiempos.size(), VENTANA_TIEMPO_MS / 1000);
            log.warn("[SECURITY-ALERT] Publicación consultada: #{} | Trabajador: #{} | Acción: '{}'",
                    evento.publicacionId(), evento.trabajadorId(), evento.tipoInteraccion());
            log.warn("==========================================================================");
        }
    }
}
