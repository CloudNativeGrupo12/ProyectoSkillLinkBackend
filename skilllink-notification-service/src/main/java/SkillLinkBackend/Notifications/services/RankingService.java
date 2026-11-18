package SkillLinkBackend.Notifications.services;

import SkillLinkBackend.Notifications.events.PublicacionInteractuadaEvent;
import SkillLinkBackend.Notifications.events.TrabajadorEventoEvent;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Servicio de dominio para el cálculo de ranking dinámico y asignación automática de badges.
 * Completamente desacoplado de la infraestructura de mensajería Kafka.
 */
public interface RankingService {

    record RankingInfo(
            Long trabajadorId,
            int score,
            String badge,
            int totalInteracciones,
            String ultimaAccion,
            LocalDateTime ultimaActualizacion
    ) {}

    RankingInfo recalcularScoreTrabajador(TrabajadorEventoEvent evento);

    RankingInfo registrarInteraccion(PublicacionInteractuadaEvent evento);

    List<RankingInfo> obtenerRankingTop();

    RankingInfo obtenerScoreTrabajador(Long trabajadorId);

    Map<String, Object> obtenerMetricasRanking();
}
