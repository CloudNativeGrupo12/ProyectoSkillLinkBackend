package SkillLinkBackend.SkillLink.messaging.events;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PublicacionCreadaEvent(
        Long publicacionId,
        String titulo,
        String categoriaNombre,
        Long trabajadorId,
        String trabajadorNombre,
        BigDecimal precio,
        LocalDateTime timestamp
) implements Serializable {}
