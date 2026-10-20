package SkillLinkBackend.Notifications.services;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Service
@Slf4j
public class NotificacionService {

    private final AtomicLong totalPublicaciones = new AtomicLong(0);
    private final AtomicLong totalSuscripciones = new AtomicLong(0);
    private final AtomicLong totalUsuarios = new AtomicLong(0);
    private final AtomicLong totalDlqErrores = new AtomicLong(0);

    private final List<Map<String, Object>> historialNotificaciones = Collections.synchronizedList(new LinkedList<>());
    private final List<Map<String, Object>> historialDlq = Collections.synchronizedList(new LinkedList<>());
    private static final int MAX_HISTORIAL = 50;

    public void registrarNotificacion(String tipo, String descripcion, Object payload) {
        switch (tipo) {
            case "PUBLICACION" -> totalPublicaciones.incrementAndGet();
            case "SUSCRIPCION" -> totalSuscripciones.incrementAndGet();
            case "USUARIO" -> totalUsuarios.incrementAndGet();
        }
        Map<String, Object> registro = Map.of(
                "tipo", tipo,
                "descripcion", descripcion,
                "payload", payload,
                "fecha", LocalDateTime.now().toString()
        );
        agregarHistorial(historialNotificaciones, registro);
    }

    public void registrarDlq(String colaOrigen, String payload, String razon, Map<String, Object> detalles) {
        totalDlqErrores.incrementAndGet();
        Map<String, Object> registro = Map.of(
                "colaOrigen", colaOrigen,
                "razon", razon != null ? razon : "Rechazo de mensaje",
                "payload", payload,
                "detalles", detalles,
                "fecha", LocalDateTime.now().toString()
        );
        agregarHistorial(historialDlq, registro);
    }

    private void agregarHistorial(List<Map<String, Object>> lista, Map<String, Object> item) {
        synchronized (lista) {
            lista.add(0, item);
            if (lista.size() > MAX_HISTORIAL) {
                lista.remove(lista.size() - 1);
            }
        }
    }

    public Map<String, Object> obtenerEstadisticas() {
        return Map.of(
                "totalPublicacionesProcesadas", totalPublicaciones.get(),
                "totalSuscripcionesProcesadas", totalSuscripciones.get(),
                "totalUsuariosProcesados", totalUsuarios.get(),
                "totalMensajesEnDlq", totalDlqErrores.get(),
                "totalProcesados", totalPublicaciones.get() + totalSuscripciones.get() + totalUsuarios.get()
        );
    }

    public List<Map<String, Object>> obtenerHistorialNotificaciones() {
        synchronized (historialNotificaciones) {
            return new LinkedList<>(historialNotificaciones);
        }
    }

    public List<Map<String, Object>> obtenerHistorialDlq() {
        synchronized (historialDlq) {
            return new LinkedList<>(historialDlq);
        }
    }
}
