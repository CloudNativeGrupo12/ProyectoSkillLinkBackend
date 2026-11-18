package SkillLinkBackend.Notifications.services.impl;

import SkillLinkBackend.Notifications.events.PublicacionInteractuadaEvent;
import SkillLinkBackend.Notifications.events.TrabajadorEventoEvent;
import SkillLinkBackend.Notifications.services.RankingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@Slf4j
public class RankingServiceImpl implements RankingService {

    // Almacenamiento en memoria para scores y telemetría de trabajadores
    private final Map<Long, RankingInfo> tablaRanking = new ConcurrentHashMap<>();
    private final Map<Long, AtomicInteger> interaccionesPorTrabajador = new ConcurrentHashMap<>();

    // Contadores para métricas globales
    private final AtomicInteger totalEventosTrabajadorProcesados = new AtomicInteger(0);
    private final AtomicInteger totalInteraccionesProcesadas = new AtomicInteger(0);

    @Override
    public RankingInfo recalcularScoreTrabajador(TrabajadorEventoEvent evento) {
        totalEventosTrabajadorProcesados.incrementAndGet();
        Long trabajadorId = evento.trabajadorId();

        int interacciones = interaccionesPorTrabajador
                .computeIfAbsent(trabajadorId, k -> new AtomicInteger(0))
                .get();

        int score = calcularFormula(
                evento.certificacionesVerificadas(),
                evento.aniosExperiencia(),
                evento.publicacionesActivas(),
                evento.nivelMembresia(),
                interacciones
        );

        String badge = asignarBadge(score);

        RankingInfo info = new RankingInfo(
                trabajadorId,
                score,
                badge,
                interacciones,
                evento.tipoEvento() + ": " + evento.detalle(),
                LocalDateTime.now()
        );

        tablaRanking.put(trabajadorId, info);

        log.info("[AUTOMATIZACION-RANKING] Trabajador #{} actualizado -> Score: {} | Badge: '{}' | Razón: {}",
                trabajadorId, score, badge, info.ultimaAccion());

        return info;
    }

    @Override
    public RankingInfo registrarInteraccion(PublicacionInteractuadaEvent evento) {
        totalInteraccionesProcesadas.incrementAndGet();
        Long trabajadorId = evento.trabajadorId();

        int nuevasInteracciones = interaccionesPorTrabajador
                .computeIfAbsent(trabajadorId, k -> new AtomicInteger(0))
                .incrementAndGet();

        // Si el trabajador ya tenía un registro, actualizamos su score con la nueva interacción
        RankingInfo anterior = tablaRanking.get(trabajadorId);
        int score = (anterior != null)
                ? anterior.score() + 15 // +15 puntos por cada interacción directa
                : nuevasInteracciones * 15;

        String badge = asignarBadge(score);

        RankingInfo info = new RankingInfo(
                trabajadorId,
                score,
                badge,
                nuevasInteracciones,
                "Interacción de demanda: " + evento.tipoInteraccion(),
                LocalDateTime.now()
        );

        tablaRanking.put(trabajadorId, info);

        log.info("[DEMANDA-RANKING] Publicación #{} de Trabajador #{} recibió '{}' -> Nuevas interacciones: {}, Score: {}",
                evento.publicacionId(), trabajadorId, evento.tipoInteraccion(), nuevasInteracciones, score);

        return info;
    }

    @Override
    public List<RankingInfo> obtenerRankingTop() {
        return tablaRanking.values().stream()
                .sorted(Comparator.comparingInt(RankingInfo::score).reversed())
                .toList();
    }

    @Override
    public RankingInfo obtenerScoreTrabajador(Long trabajadorId) {
        return tablaRanking.getOrDefault(trabajadorId,
                new RankingInfo(trabajadorId, 0, "Sin Calificación", 0, "Sin eventos registrados", LocalDateTime.now()));
    }

    @Override
    public Map<String, Object> obtenerMetricasRanking() {
        return Map.of(
                "totalTrabajadoresRankeados", tablaRanking.size(),
                "totalEventosTrabajadorProcesados", totalEventosTrabajadorProcesados.get(),
                "totalInteraccionesProcesadas", totalInteraccionesProcesadas.get(),
                "topProfesionalesCount", tablaRanking.values().stream().filter(r -> r.score() >= 800).count(),
                "destacadosCount", tablaRanking.values().stream().filter(r -> r.score() >= 500 && r.score() < 800).count()
        );
    }

    private int calcularFormula(int certs, int experiencia, int pubs, String membresia, int interacciones) {
        int puntosCerts = certs * 40;
        int puntosExp = experiencia * 30;
        int puntosPubs = pubs * 10;
        int puntosMembresia = switch (membresia != null ? membresia.toUpperCase() : "GRATUITO") {
            case "PREMIUM" -> 200;
            case "PRO" -> 100;
            default -> 0;
        };
        int puntosInteracciones = interacciones * 15;

        return puntosCerts + puntosExp + puntosPubs + puntosMembresia + puntosInteracciones;
    }

    private String asignarBadge(int score) {
        if (score >= 800) {
            return "🥇 Top Profesional SkillLink";
        } else if (score >= 500) {
            return "⭐ Profesional Destacado";
        } else {
            return "Profesional Verificado";
        }
    }
}
