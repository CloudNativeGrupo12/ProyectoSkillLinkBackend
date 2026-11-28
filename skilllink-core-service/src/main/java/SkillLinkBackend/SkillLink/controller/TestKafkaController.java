package SkillLinkBackend.SkillLink.controller;

import SkillLinkBackend.SkillLink.config.KafkaTopicConfig;
import SkillLinkBackend.SkillLink.messaging.events.PublicacionInteractuadaEvent;
import SkillLinkBackend.SkillLink.messaging.events.TrabajadorEventoEvent;
import SkillLinkBackend.SkillLink.messaging.producers.SkillLinkKafkaProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.support.SendResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Controlador de prueba y benchmarking para Apache Kafka (Evaluación 3).
 * Provee endpoints para emitir eventos de negocio, simular fallas para DLT
 * y disparar cargas masivas de eventos para pruebas de estrés con JMeter.
 */
@RestController
@RequestMapping("/api/v1/test/kafka")
@RequiredArgsConstructor
@Slf4j
public class TestKafkaController {

    private final SkillLinkKafkaProducer kafkaProducer;

    @Value("${KAFKA_TOPIC_REPLICATION_FACTOR:1}")
    private int factorReplicacion;

    @GetMapping("/estado")
    public ResponseEntity<Map<String, Object>> estado() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("status", "UP");
        status.put("plataforma", "Apache Kafka");
        status.put("topicos_negocio", List.of(
                KafkaTopicConfig.TOPIC_TRABAJADOR_EVENTOS,
                KafkaTopicConfig.TOPIC_PUBLICACION_INTERACCIONES
        ));
        status.put("dead_letter_topics", List.of(
                KafkaTopicConfig.TOPIC_TRABAJADOR_EVENTOS_DLT,
                KafkaTopicConfig.TOPIC_PUBLICACION_INTERACCIONES_DLT
        ));
        status.put("particiones_por_topico", KafkaTopicConfig.PARTICIONES);
        status.put("factor_replicacion", factorReplicacion);
        status.put("retencion_dias", Map.of(
                KafkaTopicConfig.TOPIC_TRABAJADOR_EVENTOS, 30,
                KafkaTopicConfig.TOPIC_PUBLICACION_INTERACCIONES, 7
        ));
        return ResponseEntity.ok(status);
    }

    @PostMapping("/trabajador/evento")
    public CompletableFuture<ResponseEntity<Map<String, Object>>> dispararEventoTrabajador(
            @RequestParam(defaultValue = "1") Long trabajadorId,
            @RequestParam(defaultValue = "CERTIFICACION_AGREGADA") String tipoEvento,
            @RequestParam(defaultValue = "Certificación SEC Clase B") String detalle,
            @RequestParam(defaultValue = "3") int certificacionesVerificadas,
            @RequestParam(defaultValue = "5") int aniosExperiencia,
            @RequestParam(defaultValue = "2") int publicacionesActivas,
            @RequestParam(defaultValue = "PRO") String nivelMembresia,
            @RequestParam(defaultValue = "false") boolean forzarError) {

        var evento = new TrabajadorEventoEvent(
                UUID.randomUUID().toString(),
                trabajadorId,
                tipoEvento,
                detalle,
                certificacionesVerificadas,
                aniosExperiencia,
                publicacionesActivas,
                nivelMembresia,
                forzarError,
                LocalDateTime.now()
        );

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("mensaje", "Evento emitido hacia Kafka exitosamente");
        response.put("topic", KafkaTopicConfig.TOPIC_TRABAJADOR_EVENTOS);
        response.put("key", trabajadorId.toString());
        response.put("eventId", evento.eventId());
        response.put("forzarError", forzarError);
        return confirmarPublicacion(kafkaProducer.publicarEventoTrabajador(evento), response);
    }

    @PostMapping("/publicacion/interaccion")
    public CompletableFuture<ResponseEntity<Map<String, Object>>> dispararInteraccionPublicacion(
            @RequestParam(defaultValue = "101") Long publicacionId,
            @RequestParam(defaultValue = "1") Long trabajadorId,
            @RequestParam(defaultValue = "1") Long categoriaId,
            @RequestParam(defaultValue = "Gasfitería") String categoriaNombre,
            @RequestParam(defaultValue = "10") Long comunaId,
            @RequestParam(defaultValue = "Santiago Centro") String comunaNombre,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(defaultValue = "CLICK_CONTACTO") String tipoInteraccion,
            @RequestParam(defaultValue = "127.0.0.1") String origenIp,
            @RequestParam(defaultValue = "false") boolean forzarError) {

        var evento = new PublicacionInteractuadaEvent(
                UUID.randomUUID().toString(),
                publicacionId,
                trabajadorId,
                categoriaId,
                categoriaNombre,
                comunaId,
                comunaNombre,
                clienteId,
                tipoInteraccion,
                origenIp,
                forzarError,
                LocalDateTime.now()
        );

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("mensaje", "Interacción emitida hacia Kafka exitosamente");
        response.put("topic", KafkaTopicConfig.TOPIC_PUBLICACION_INTERACCIONES);
        response.put("key", publicacionId.toString());
        response.put("eventId", evento.eventId());
        response.put("forzarError", forzarError);
        return confirmarPublicacion(kafkaProducer.publicarInteraccionPublicacion(evento), response);
    }

    private CompletableFuture<ResponseEntity<Map<String, Object>>> confirmarPublicacion(
            CompletableFuture<SendResult<String, Object>> envio, Map<String, Object> response) {
        return envio.orTimeout(15, TimeUnit.SECONDS).handle((result, error) -> {
            if (error != null) {
                return errorPublicacion(error);
            }
            response.put("partition", result.getRecordMetadata().partition());
            response.put("offset", result.getRecordMetadata().offset());
            return ResponseEntity.ok(response);
        });
    }

    @ExceptionHandler(KafkaException.class)
    public ResponseEntity<Map<String, Object>> falloKafka(KafkaException error) {
        return errorPublicacion(error);
    }

    private ResponseEntity<Map<String, Object>> errorPublicacion(Throwable error) {
        log.warn("Kafka no confirmó la publicación", error);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                "title", "Publicación Kafka sin confirmación",
                "detail", "Comprueba el estado de los brokers y consulta el evento antes de volver a enviarlo.",
                "status", HttpStatus.SERVICE_UNAVAILABLE.value()
        ));
    }

    @PostMapping("/trabajador/evento/batch")
    public ResponseEntity<Map<String, Object>> dispararLoteTrabajador(
            @RequestParam(defaultValue = "20") int cantidad,
            @RequestParam(defaultValue = "false") boolean forzarError) {

        List<String> eventIds = new ArrayList<>();
        for (int i = 1; i <= cantidad; i++) {
            long trabajadorId = (i % 5) + 1; // Distribuye entre 5 trabajadores
            var evento = new TrabajadorEventoEvent(
                    UUID.randomUUID().toString(),
                    trabajadorId,
                    "CERTIFICACION_AGREGADA",
                    "Certificación de prueba #" + i,
                    i % 4,
                    i % 10,
                    i % 3,
                    (i % 2 == 0) ? "PRO" : "GRATUITO",
                    forzarError,
                    LocalDateTime.now()
            );
            kafkaProducer.publicarEventoTrabajador(evento);
            eventIds.add(evento.eventId());
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("mensaje", "Lote de " + cantidad + " eventos enviado a Kafka");
        response.put("topic", KafkaTopicConfig.TOPIC_TRABAJADOR_EVENTOS);
        response.put("cantidad", cantidad);
        response.put("eventIds_generados", eventIds.size());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/publicacion/interaccion/batch")
    public ResponseEntity<Map<String, Object>> dispararLotePublicacion(
            @RequestParam(defaultValue = "50") int cantidad,
            @RequestParam(defaultValue = "127.0.0.1") String origenIp,
            @RequestParam(defaultValue = "false") boolean forzarError) {

        List<String> eventIds = new ArrayList<>();
        for (int i = 1; i <= cantidad; i++) {
            long publicacionId = 100L + (i % 10); // Distribuye entre 10 publicaciones
            long trabajadorId = (i % 5) + 1;
            var evento = new PublicacionInteractuadaEvent(
                    UUID.randomUUID().toString(),
                    publicacionId,
                    trabajadorId,
                    1L,
                    "Gasfitería",
                    10L,
                    "Providencia",
                    (long) (i + 1000),
                    (i % 3 == 0) ? "COTIZACION" : "CLICK_CONTACTO",
                    origenIp,
                    forzarError,
                    LocalDateTime.now()
            );
            kafkaProducer.publicarInteraccionPublicacion(evento);
            eventIds.add(evento.eventId());
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("mensaje", "Lote de " + cantidad + " interacciones enviado a Kafka");
        response.put("topic", KafkaTopicConfig.TOPIC_PUBLICACION_INTERACCIONES);
        response.put("cantidad", cantidad);
        response.put("origenIp", origenIp);
        return ResponseEntity.ok(response);
    }
}
