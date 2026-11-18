package SkillLinkBackend.Notifications.controller;

import SkillLinkBackend.Notifications.services.NotificacionService;
import SkillLinkBackend.Notifications.services.RankingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class NotificationHealthController {

    private final NotificacionService notificacionService;
    private final RankingService rankingService;

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "service", "skilllink-notification-service",
                "status", "UP",
                "puerto", 8081,
                "timestamp", LocalDateTime.now().toString()
        ));
    }

    @GetMapping("/ranking")
    public ResponseEntity<List<RankingService.RankingInfo>> ranking() {
        return ResponseEntity.ok(rankingService.obtenerRankingTop());
    }

    @GetMapping("/ranking/{trabajadorId}")
    public ResponseEntity<RankingService.RankingInfo> rankingPorTrabajador(@PathVariable Long trabajadorId) {
        return ResponseEntity.ok(rankingService.obtenerScoreTrabajador(trabajadorId));
    }

    @GetMapping("/ranking/metricas")
    public ResponseEntity<Map<String, Object>> metricasRanking() {
        return ResponseEntity.ok(rankingService.obtenerMetricasRanking());
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats() {
        return ResponseEntity.ok(notificacionService.obtenerEstadisticas());
    }

    @GetMapping("/historial")
    public ResponseEntity<List<Map<String, Object>>> historial() {
        return ResponseEntity.ok(notificacionService.obtenerHistorialNotificaciones());
    }

    @GetMapping("/dlq")
    public ResponseEntity<List<Map<String, Object>>> dlq() {
        return ResponseEntity.ok(notificacionService.obtenerHistorialDlq());
    }
}
