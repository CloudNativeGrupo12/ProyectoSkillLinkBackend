package SkillLinkBackend.SkillLink.messaging.producers;

import SkillLinkBackend.SkillLink.config.KafkaTopicConfig;
import SkillLinkBackend.SkillLink.messaging.events.PublicacionInteractuadaEvent;
import SkillLinkBackend.SkillLink.messaging.events.TrabajadorEventoEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

/**
 * Productor de eventos de Apache Kafka para SkillLink.
 * Implementa serialización JSON, enrutamiento estricto por clave de particionado
 * y logging contextual no bloqueante con CompletableFuture.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SkillLinkKafkaProducer {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    /**
     * Publica un evento del ciclo de vida del trabajador.
     * Clave: trabajadorId (asegura orden en la misma partición).
     */
    public CompletableFuture<SendResult<String, Object>> publicarEventoTrabajador(TrabajadorEventoEvent evento) {
        String key = String.valueOf(evento.trabajadorId());
        log.info("[KAFKA-PRODUCER] Emitiendo '{}' para trabajadorId: {} (tipo: {})",
                KafkaTopicConfig.TOPIC_TRABAJADOR_EVENTOS, key, evento.tipoEvento());

        return kafkaTemplate.send(KafkaTopicConfig.TOPIC_TRABAJADOR_EVENTOS, key, evento)
                .whenComplete((result, ex) -> {
                    if (ex == null) {
                        log.info("[KAFKA-PRODUCER] Publicado con éxito [topic={}, partition={}, offset={}, key={}]",
                                result.getRecordMetadata().topic(),
                                result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset(),
                                key);
                    } else {
                        log.error("[KAFKA-PRODUCER] Error al emitir evento a Kafka [topic={}, key={}]: {}",
                                KafkaTopicConfig.TOPIC_TRABAJADOR_EVENTOS, key, ex.getMessage());
                    }
                });
    }

    /**
     * Publica un evento de interacción con una publicación.
     * Clave: publicacionId (asegura orden en la misma partición).
     */
    public CompletableFuture<SendResult<String, Object>> publicarInteraccionPublicacion(PublicacionInteractuadaEvent evento) {
        String key = String.valueOf(evento.publicacionId());
        log.info("[KAFKA-PRODUCER] Emitiendo '{}' para publicacionId: {} (tipo: {})",
                KafkaTopicConfig.TOPIC_PUBLICACION_INTERACCIONES, key, evento.tipoInteraccion());

        return kafkaTemplate.send(KafkaTopicConfig.TOPIC_PUBLICACION_INTERACCIONES, key, evento)
                .whenComplete((result, ex) -> {
                    if (ex == null) {
                        log.info("[KAFKA-PRODUCER] Publicado con éxito [topic={}, partition={}, offset={}, key={}]",
                                result.getRecordMetadata().topic(),
                                result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset(),
                                key);
                    } else {
                        log.error("[KAFKA-PRODUCER] Error al emitir evento a Kafka [topic={}, key={}]: {}",
                                KafkaTopicConfig.TOPIC_PUBLICACION_INTERACCIONES, key, ex.getMessage());
                    }
                });
    }
}
