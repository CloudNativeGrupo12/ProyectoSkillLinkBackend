package SkillLinkBackend.SkillLink.messaging.events;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Evento emitido cuando un cliente interactúa con una publicación.
 * Clave de particionado en Kafka: publicacionId (para ordenar interacciones por aviso).
 * Alimenta la señal de demanda del mercado en el score del trabajador.
 */
public record PublicacionInteractuadaEvent(
        String eventId,
        Long publicacionId,
        Long trabajadorId,
        Long categoriaId,
        String categoriaNombre,
        Long comunaId,
        String comunaNombre,
        Long clienteId,
        String tipoInteraccion,
        String origenIp,
        boolean forzarError,
        LocalDateTime timestamp
) implements Serializable {}
