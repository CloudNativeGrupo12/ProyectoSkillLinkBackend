package SkillLinkBackend.Notifications.consumers;

import SkillLinkBackend.Notifications.events.SuscripcionCreadaEvent;
import SkillLinkBackend.Notifications.services.NotificacionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RabbitListener(queues = "skilllink.suscripciones.queue")
@RequiredArgsConstructor
@Slf4j
public class SuscripcionEventConsumer {

    private final NotificacionService notificacionService;

    @RabbitHandler
    public void consumirSuscripcion(SuscripcionCreadaEvent evento) {
        log.info("[CONSUMER-SUSCRIPCIONES] Nueva suscripción registrada para email: {}", evento.email());

        String descripcion = String.format("Email de confirmación y bienvenida a novedades enviado a %s", evento.email());
        notificacionService.registrarNotificacion("SUSCRIPCION", descripcion, evento);

        log.info("[CONSUMER-SUSCRIPCIONES] Correo informativo enviado exitosamente a {}", evento.email());
    }
}
