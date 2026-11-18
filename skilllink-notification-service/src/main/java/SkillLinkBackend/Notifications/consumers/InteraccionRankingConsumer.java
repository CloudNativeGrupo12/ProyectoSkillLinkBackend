package SkillLinkBackend.Notifications.consumers;

import SkillLinkBackend.Notifications.events.PublicacionInteractuadaEvent;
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
 * Consumidor de interacciones sobre publicaciones para alimentar la demanda del mercado en el score.
 * Consumer Group: 'group-ranking-interacciones'.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InteraccionRankingConsumer {

    private final RankingService rankingService;
    private final Set<String> eventosProcesados = ConcurrentHashMap.newKeySet();

    @KafkaListener(
            topics = "skilllink.publicacion.interacciones",
            groupId = "group-ranking-interacciones",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumirInteraccionPublicacion(
            @Payload PublicacionInteractuadaEvent evento,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            @Header(value = KafkaHeaders.RECEIVED_KEY, required = false) String key) {

        log.info("[KAFKA-CONSUMER-DEMANDA] Interacción recibida: topic={}, partition={}, offset={}, key={}, eventId={}",
                topic, partition, offset, key, evento.eventId());

        if (eventosProcesados.contains(evento.eventId())) {
            log.warn("[IDEMPOTENCIA] Interacción duplicada ignorada: eventId={}", evento.eventId());
            return;
        }

        if (evento.forzarError()) {
            log.error("[ERROR-INDUCIDO] Fallo provocado en interacción de publicacionId={}", evento.publicacionId());
            throw new RuntimeException("Error inducido en PublicacionInteractuadaEvent para DLT");
        }

        rankingService.registrarInteraccion(evento);
        eventosProcesados.add(evento.eventId());

        log.info("[KAFKA-CONSUMER-DEMANDA] Demanda acumulada con éxito para trabajadorId={} en publicación #{}",
                evento.trabajadorId(), evento.publicacionId());
    }
}
