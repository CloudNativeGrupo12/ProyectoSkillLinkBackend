package SkillLinkBackend.SkillLink.controller;

import SkillLinkBackend.SkillLink.config.RabbitMQConfig;
import SkillLinkBackend.SkillLink.messaging.events.PublicacionCreadaEvent;
import SkillLinkBackend.SkillLink.messaging.events.PublicacionEliminadaEvent;
import SkillLinkBackend.SkillLink.messaging.events.SuscripcionCreadaEvent;
import SkillLinkBackend.SkillLink.messaging.events.UsuarioRegistradoEvent;
import SkillLinkBackend.SkillLink.messaging.producers.SkillLinkEventProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/test/rabbitmq")
@RequiredArgsConstructor
@Slf4j
public class TestRabbitMQController {

    private final SkillLinkEventProducer eventProducer;

    @GetMapping("/estado")
    public ResponseEntity<Map<String, Object>> estado() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("status", "UP");
        status.put("exchange_principal", RabbitMQConfig.TOPIC_EXCHANGE);
        status.put("exchange_dlx", RabbitMQConfig.DLX_EXCHANGE);
        status.put("colas_negocio", List.of(
                RabbitMQConfig.QUEUE_PUBLICACIONES,
                RabbitMQConfig.QUEUE_SUSCRIPCIONES,
                RabbitMQConfig.QUEUE_USUARIOS
        ));
        status.put("dead_letter_queues", List.of(
                RabbitMQConfig.DLQ_PUBLICACIONES,
                RabbitMQConfig.DLQ_SUSCRIPCIONES,
                RabbitMQConfig.DLQ_USUARIOS
        ));
        return ResponseEntity.ok(status);
    }

    @PostMapping("/publicacion")
    public ResponseEntity<Map<String, Object>> dispararPublicacion(
            @RequestParam(defaultValue = "1001") Long id,
            @RequestParam(defaultValue = "Instalacion electrica certificada") String titulo) {
        var evento = new PublicacionCreadaEvent(
                id,
                titulo,
                "Electricidad",
                10L,
                "Demo Profesional",
                new BigDecimal("25000.00"),
                LocalDateTime.now()
        );
        eventProducer.publicarPublicacionCreada(evento);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Evento PublicacionCreada emitido a RabbitMQ",
                "exchange", RabbitMQConfig.TOPIC_EXCHANGE,
                "routingKey", RabbitMQConfig.RK_PUBLICACION_CREADA,
                "payload", evento
        ));
    }

    @PostMapping("/disparar-error-dlq")
    public ResponseEntity<Map<String, Object>> dispararErrorDlq() {
        var evento = new PublicacionCreadaEvent(
                9999L,
                "__FORZAR_FALLO__",
                "CategoriaInvalida",
                0L,
                "Usuario DLQ Test",
                BigDecimal.ZERO,
                LocalDateTime.now()
        );
        eventProducer.publicarPublicacionCreada(evento);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Evento con payload forzado a fallar enviado a RabbitMQ. El consumidor lo rechazará y será derivado a DLQ (skilllink.publicaciones.dlq).",
                "cola_origen", RabbitMQConfig.QUEUE_PUBLICACIONES,
                "cola_destino_dlq", RabbitMQConfig.DLQ_PUBLICACIONES,
                "evento", evento
        ));
    }

    @PostMapping("/suscripcion")
    public ResponseEntity<Map<String, Object>> dispararSuscripcion(
            @RequestParam(defaultValue = "evaluacion.test@skilllink.cl") String email) {
        var evento = new SuscripcionCreadaEvent(email, LocalDateTime.now());
        eventProducer.publicarSuscripcionCreada(evento);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Evento SuscripcionCreada emitido a RabbitMQ",
                "exchange", RabbitMQConfig.TOPIC_EXCHANGE,
                "routingKey", RabbitMQConfig.RK_SUSCRIPCION_CREADA,
                "payload", evento
        ));
    }

    @PostMapping("/usuario")
    public ResponseEntity<Map<String, Object>> dispararUsuario(
            @RequestParam(defaultValue = "500") Long id,
            @RequestParam(defaultValue = "juan.perez@skilllink.cl") String email,
            @RequestParam(defaultValue = "Juan") String nombre,
            @RequestParam(defaultValue = "Perez") String apellido) {
        var evento = new UsuarioRegistradoEvent(id, email, nombre, apellido, LocalDateTime.now());
        eventProducer.publicarUsuarioRegistrado(evento);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Evento UsuarioRegistrado emitido a RabbitMQ",
                "exchange", RabbitMQConfig.TOPIC_EXCHANGE,
                "routingKey", RabbitMQConfig.RK_USUARIO_REGISTRADO,
                "payload", evento
        ));
    }
}
