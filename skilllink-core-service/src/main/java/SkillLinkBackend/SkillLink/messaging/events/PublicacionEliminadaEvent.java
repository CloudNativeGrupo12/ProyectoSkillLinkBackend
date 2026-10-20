package SkillLinkBackend.SkillLink.messaging.events;

import java.io.Serializable;
import java.time.LocalDateTime;

public record PublicacionEliminadaEvent(
        Long publicacionId,
        String titulo,
        Long trabajadorId,
        LocalDateTime timestamp
) implements Serializable {}
