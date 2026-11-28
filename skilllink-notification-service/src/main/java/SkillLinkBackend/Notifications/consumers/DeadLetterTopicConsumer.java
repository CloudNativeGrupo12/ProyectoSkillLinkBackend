package SkillLinkBackend.Notifications.consumers;

import SkillLinkBackend.Notifications.services.NotificacionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Consumidor de Dead Letter Topics (DLT) para auditoría de mensajes fallidos.
 * Consumer Group: 'group-dlt-audit'.
 * Extrae headers de origen de Kafka y registra el incidente en la auditoría del
 * servicio.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DeadLetterTopicConsumer {

        private final NotificacionService notificacionService;

        @KafkaListener(topics = {
                        "skilllink.trabajador.eventos.DLT",
                        "skilllink.publicacion.interacciones.DLT"
        }, groupId = "group-dlt-audit", containerFactory = "dltKafkaListenerContainerFactory")
        public void procesarMensajeEnDlt(
                        @Payload String payloadRaw,
                        @Header(KafkaHeaders.RECEIVED_TOPIC) String dltTopic,
                        @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
                        @Header(KafkaHeaders.OFFSET) long offset,
                        @Header(value = KafkaHeaders.RECEIVED_KEY, required = false) String key,
                        @Header(value = "kafka_dlt-exception-message", required = false) String exceptionMessage,
                        @Header(value = "kafka_dlt-original-topic", required = false) String originalTopic) {

                log.warn("==========================================================================");
                log.warn("[DLT-LISTENER] Mensaje recibido en Dead Letter Topic: {}", dltTopic);
                log.warn("[DLT-LISTENER] Partition: {}, Offset: {}, Key: {}", partition, offset, key);
                log.warn("[DLT-LISTENER] Tópico original: {}", originalTopic != null ? originalTopic : "Desconocido");
                log.warn("[DLT-LISTENER] Causa de la falla: {}",
                                exceptionMessage != null ? exceptionMessage : "Excepción no especificada");
                log.warn("[DLT-LISTENER] Payload crudo: {}", payloadRaw);
                log.warn("==========================================================================");

                Map<String, Object> detalles = new HashMap<>();
                detalles.put("dltTopic", dltTopic);
                detalles.put("partition", partition);
                detalles.put("offset", offset);
                detalles.put("key", key);
                detalles.put("originalTopic", originalTopic);
                detalles.put("exceptionMessage", exceptionMessage);

                notificacionService.registrarDlq(
                                dltTopic,
                                payloadRaw,
                                exceptionMessage != null ? exceptionMessage : "Fallo tras 3 reintentos en Kafka",
                                detalles);
        }
}
