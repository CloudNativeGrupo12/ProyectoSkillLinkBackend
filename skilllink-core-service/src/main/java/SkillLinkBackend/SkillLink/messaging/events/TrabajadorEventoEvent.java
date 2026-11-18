package SkillLinkBackend.SkillLink.messaging.events;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Evento emitido cuando el perfil profesional de un trabajador cambia o se actualiza.
 * Clave de particionado en Kafka: trabajadorId (para ordenar cronológicamente su historial).
 */
public record TrabajadorEventoEvent(
        String eventId,
        Long trabajadorId,
        String tipoEvento,
        String detalle,
        int certificacionesVerificadas,
        int aniosExperiencia,
        int publicacionesActivas,
        String nivelMembresia,
        boolean forzarError,
        LocalDateTime timestamp
) implements Serializable {}
