package SkillLinkBackend.SkillLink.messaging.events;

import java.io.Serializable;
import java.time.LocalDateTime;

public record SuscripcionCreadaEvent(
        String email,
        LocalDateTime timestamp
) implements Serializable {}
