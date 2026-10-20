package SkillLinkBackend.Notifications.consumers;

import SkillLinkBackend.Notifications.events.UsuarioRegistradoEvent;
import SkillLinkBackend.Notifications.services.NotificacionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RabbitListener(queues = "skilllink.usuarios.queue")
@RequiredArgsConstructor
@Slf4j
public class UsuarioEventConsumer {

    private final NotificacionService notificacionService;

    @RabbitHandler
    public void consumirUsuarioRegistrado(UsuarioRegistradoEvent evento) {
        log.info("[CONSUMER-USUARIOS] Evento de nuevo usuario recibido: id={}, email='{}', nombre='{} {}'",
                evento.personaId(), evento.email(), evento.nombre(), evento.apellido());

        String descripcion = String.format("Pack de bienvenida y guía de inicio enviado a %s %s (%s)",
                evento.nombre(), evento.apellido() != null ? evento.apellido() : "", evento.email());
        notificacionService.registrarNotificacion("USUARIO", descripcion, evento);

        log.info("[CONSUMER-USUARIOS] Notificación de bienvenida enviada exitosamente para usuario {}", evento.email());
    }
}
