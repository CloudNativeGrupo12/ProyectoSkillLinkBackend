package SkillLinkBackend.SkillLink.messaging.events;

import java.io.Serializable;
import java.time.LocalDateTime;

public record UsuarioRegistradoEvent(
        Long personaId,
        String email,
        String nombre,
        String apellido,
        LocalDateTime timestamp
) implements Serializable {}
