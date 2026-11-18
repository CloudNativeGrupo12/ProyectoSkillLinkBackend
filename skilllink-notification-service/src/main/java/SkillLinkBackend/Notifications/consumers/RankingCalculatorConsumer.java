package SkillLinkBackend.Notifications.consumers;

import SkillLinkBackend.Notifications.events.TrabajadorEventoEvent;
import SkillLinkBackend.Notifications.services.RankingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Consumidor de eventos de trabajador para automatización de ranking.
 * Consumer Group: 'group-ranking-trabajador'.
 * Implementa idempotencia por eventId y separación entre mensajería y dominio.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RankingCalculatorConsumer {

    private final RankingService rankingService;
    private final Set<String> eventosProcesados = ConcurrentHashMap.newKeySet();

    @KafkaListener(
            topics = "skilllink.trabajador.eventos",
            groupId = "group-ranking-trabajador",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumirEventoTrabajador(
            @Payload TrabajadorEventoEvent evento,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            @Header(value = KafkaHeaders.RECEIVED_KEY, required = false) String key) {

        log.info("[KAFKA-CONSUMER-RANKING] Evento recibido: topic={}, partition={}, offset={}, key={}, eventId={}",
                topic, partition, offset, key, evento.eventId());

        // Control de Idempotencia: si ya procesamos este UUID, lo ignoramos para evitar duplicados
        if (eventosProcesados.contains(evento.eventId())) {
            log.warn("[IDEMPOTENCIA] Evento duplicado detectado y omitido: eventId={}", evento.eventId());
            return;
        }

        // Simulación controlada de fallos para demostrar reintentos y desvío a DLT
        if (evento.forzarError()) {
            log.error("==========================================================================");
            log.error("[ERROR-INDUCIDO] Detectado payload forzado a fallar en trabajadorId={}", evento.trabajadorId());
            log.error("[ERROR-INDUCIDO] Lanzando excepción para activar DefaultErrorHandler y reintentos...");
            log.error("==========================================================================");
            throw new RuntimeException("Fallo inducido para demostración de Retry y DLT en SkillLink");
        }

        // Delegación limpia a la capa de dominio
        rankingService.recalcularScoreTrabajador(evento);
        eventosProcesados.add(evento.eventId());

        log.info("[KAFKA-CONSUMER-RANKING] Procesamiento completado exitosamente para trabajadorId={}", evento.trabajadorId());
    }
}
