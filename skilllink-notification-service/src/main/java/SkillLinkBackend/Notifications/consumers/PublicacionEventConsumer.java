package SkillLinkBackend.Notifications.consumers;

import SkillLinkBackend.Notifications.events.PublicacionCreadaEvent;
import SkillLinkBackend.Notifications.events.PublicacionEliminadaEvent;
import SkillLinkBackend.Notifications.services.NotificacionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RabbitListener(queues = "skilllink.publicaciones.queue")
@RequiredArgsConstructor
@Slf4j
public class PublicacionEventConsumer {

    private final NotificacionService notificacionService;

    @RabbitHandler
    public void consumirPublicacionCreada(PublicacionCreadaEvent evento) {
        log.info("[CONSUMER-PUBLICACIONES] Evento recibido: publicacionId={}, titulo='{}'",
                evento.publicacionId(), evento.titulo());

        // Condición para simular fallo y demostrar el envío a Dead Letter Queue (DLQ)
        if ("__FORZAR_FALLO__".equalsIgnoreCase(evento.titulo())) {
            log.warn("==========================================================================");
            log.warn("[CONSUMER-PUBLICACIONES] ATENCIÓN: Detectado payload de prueba forzado a fallar.");
            log.warn("[CONSUMER-PUBLICACIONES] Rechazando mensaje sin requeue -> RabbitMQ lo enviará a DLQ.");
            log.warn("==========================================================================");
            throw new AmqpRejectAndDontRequeueException("Payload forzado a DLQ para demostración de evaluación SkillLink");
        }

        String descripcion = String.format("Notificación enviada a clientes interesados en la categoría '%s'. Publicación de: %s (Precio: %s)",
                evento.categoriaNombre(), evento.trabajadorNombre(), evento.precio());
        notificacionService.registrarNotificacion("PUBLICACION", descripcion, evento);

        log.info("[CONSUMER-PUBLICACIONES] Notificación generada con éxito para publicación #{}", evento.publicacionId());
    }

    @RabbitHandler
    public void consumirPublicacionEliminada(PublicacionEliminadaEvent evento) {
        log.info("[CONSUMER-PUBLICACIONES] Publicación eliminada recibida: publicacionId={}, titulo='{}'",
                evento.publicacionId(), evento.titulo());

        String descripcion = String.format("Publicación #%d ('%s') dada de baja del catálogo.",
                evento.publicacionId(), evento.titulo());
        notificacionService.registrarNotificacion("PUBLICACION", descripcion, evento);
    }
}
