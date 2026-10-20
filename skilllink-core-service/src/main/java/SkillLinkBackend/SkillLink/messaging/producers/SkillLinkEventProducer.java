package SkillLinkBackend.SkillLink.messaging.producers;

import SkillLinkBackend.SkillLink.config.RabbitMQConfig;
import SkillLinkBackend.SkillLink.messaging.events.PublicacionCreadaEvent;
import SkillLinkBackend.SkillLink.messaging.events.PublicacionEliminadaEvent;
import SkillLinkBackend.SkillLink.messaging.events.SuscripcionCreadaEvent;
import SkillLinkBackend.SkillLink.messaging.events.UsuarioRegistradoEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class SkillLinkEventProducer {

    private final RabbitTemplate rabbitTemplate;

    public void publicarPublicacionCreada(PublicacionCreadaEvent evento) {
        log.info("[PRODUCER] Publicando evento '{}' para publicacionId: {} (titulo: '{}')",
                RabbitMQConfig.RK_PUBLICACION_CREADA, evento.publicacionId(), evento.titulo());
        enviar(RabbitMQConfig.TOPIC_EXCHANGE, RabbitMQConfig.RK_PUBLICACION_CREADA, evento);
    }

    public void publicarPublicacionEliminada(PublicacionEliminadaEvent evento) {
        log.info("[PRODUCER] Publicando evento '{}' para publicacionId: {}",
                RabbitMQConfig.RK_PUBLICACION_ELIMINADA, evento.publicacionId());
        enviar(RabbitMQConfig.TOPIC_EXCHANGE, RabbitMQConfig.RK_PUBLICACION_ELIMINADA, evento);
    }

    public void publicarSuscripcionCreada(SuscripcionCreadaEvent evento) {
        log.info("[PRODUCER] Publicando evento '{}' para email: {}",
                RabbitMQConfig.RK_SUSCRIPCION_CREADA, evento.email());
        enviar(RabbitMQConfig.TOPIC_EXCHANGE, RabbitMQConfig.RK_SUSCRIPCION_CREADA, evento);
    }

    public void publicarUsuarioRegistrado(UsuarioRegistradoEvent evento) {
        log.info("[PRODUCER] Publicando evento '{}' para personaId: {}, email: {}",
                RabbitMQConfig.RK_USUARIO_REGISTRADO, evento.personaId(), evento.email());
        enviar(RabbitMQConfig.TOPIC_EXCHANGE, RabbitMQConfig.RK_USUARIO_REGISTRADO, evento);
    }

    private void enviar(String exchange, String routingKey, Object payload) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, payload);
            log.debug("[PRODUCER] Mensaje enviado exitosamente a exchange '{}' con routing key '{}'", exchange, routingKey);
        } catch (Exception e) {
            log.error("[PRODUCER] Fallo al emitir evento a RabbitMQ [exchange={}, routingKey={}]: {}",
                    exchange, routingKey, e.getMessage());
        }
    }
}
