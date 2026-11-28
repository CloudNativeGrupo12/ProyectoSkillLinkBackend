package SkillLinkBackend.RabbitAdmin.services;

import SkillLinkBackend.RabbitAdmin.models.dto.QueueInfoDto;
import SkillLinkBackend.RabbitAdmin.models.dto.RabbitNodeDto;
import SkillLinkBackend.RabbitAdmin.models.requests.CrearBindingRequest;
import SkillLinkBackend.RabbitAdmin.models.requests.CrearExchangeRequest;
import SkillLinkBackend.RabbitAdmin.models.requests.CrearQueueRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Exchange;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.HeadersExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class RabbitMQAdminService {

    private final RabbitAdmin rabbitAdmin;
    private final RestClient rabbitManagementClient;

    // Registro de colas gestionadas dinámicamente o del sistema
    private final Set<String> colasRegistradas = ConcurrentHashMap.newKeySet();

    {
        colasRegistradas.addAll(List.of(
                "skilllink.publicaciones.queue",
                "skilllink.suscripciones.queue",
                "skilllink.usuarios.queue",
                "skilllink.publicaciones.dlq",
                "skilllink.suscripciones.dlq",
                "skilllink.usuarios.dlq"
        ));
    }

    public List<RabbitNodeDto> listarNodos() {
        try {
            var nodos = rabbitManagementClient.get().uri("/api/nodes").retrieve().body(RabbitNodeDto[].class);
            return nodos == null ? List.of() : List.of(nodos);
        } catch (RestClientException error) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "RabbitMQ Management no está disponible.", error);
        }
    }

    public QueueInfoDto crearQueue(CrearQueueRequest req) {
        log.info("[RABBIT-ADMIN] Creando cola '{}' (durable: {})", req.name(), req.esDurable());
        QueueBuilder builder = req.esDurable()
                ? QueueBuilder.durable(req.name())
                : QueueBuilder.nonDurable(req.name());

        Map<String, Object> args = new HashMap<>();
        if (req.dlxExchange() != null && !req.dlxExchange().isBlank()) {
            builder.deadLetterExchange(req.dlxExchange());
            args.put("x-dead-letter-exchange", req.dlxExchange());
        }
        if (req.dlxRoutingKey() != null && !req.dlxRoutingKey().isBlank()) {
            builder.deadLetterRoutingKey(req.dlxRoutingKey());
            args.put("x-dead-letter-routing-key", req.dlxRoutingKey());
        }
        if (req.ttlMs() != null && req.ttlMs() > 0) {
            builder.ttl(req.ttlMs());
            args.put("x-message-ttl", req.ttlMs());
        }

        Queue queue = builder.build();
        rabbitAdmin.declareQueue(queue);
        colasRegistradas.add(req.name());

        return new QueueInfoDto(req.name(), 0L, 0, args);
    }

    public boolean eliminarQueue(String name) {
        log.info("[RABBIT-ADMIN] Eliminando cola '{}'", name);
        boolean eliminada = rabbitAdmin.deleteQueue(name);
        colasRegistradas.remove(name);
        return eliminada;
    }

    public int purgarQueue(String name) {
        log.info("[RABBIT-ADMIN] Purgando mensajes de cola '{}'", name);
        return rabbitAdmin.purgeQueue(name);
    }

    public QueueInfoDto obtenerQueueInfo(String name) {
        QueueInformation info = rabbitAdmin.getQueueInfo(name);
        Properties props = rabbitAdmin.getQueueProperties(name);

        Long msgCount = info != null ? info.getMessageCount() : 0L;
        Integer consCount = info != null ? info.getConsumerCount() : 0;

        Map<String, Object> args = new HashMap<>();
        if (props != null) {
            props.forEach((k, v) -> args.put(String.valueOf(k), v));
        }
        return new QueueInfoDto(name, msgCount, consCount, args);
    }

    public List<QueueInfoDto> listarColas() {
        List<QueueInfoDto> resultado = new ArrayList<>();
        for (String nombreCola : colasRegistradas) {
            try {
                resultado.add(obtenerQueueInfo(nombreCola));
            } catch (Exception e) {
                log.warn("[RABBIT-ADMIN] No se pudo obtener información de cola '{}': {}", nombreCola, e.getMessage());
                resultado.add(new QueueInfoDto(nombreCola, null, null, Map.of("error", e.getMessage())));
            }
        }
        return resultado;
    }

    public void crearExchange(CrearExchangeRequest req) {
        log.info("[RABBIT-ADMIN] Creando exchange '{}' tipo '{}'", req.name(), req.type());
        String tipo = req.type() != null ? req.type().toLowerCase().trim() : "topic";
        Exchange exchange = switch (tipo) {
            case "direct" -> new DirectExchange(req.name(), req.esDurable(), false);
            case "fanout" -> new FanoutExchange(req.name(), req.esDurable(), false);
            case "headers" -> new HeadersExchange(req.name(), req.esDurable(), false);
            default -> new TopicExchange(req.name(), req.esDurable(), false);
        };
        rabbitAdmin.declareExchange(exchange);
    }

    public boolean eliminarExchange(String name) {
        log.info("[RABBIT-ADMIN] Eliminando exchange '{}'", name);
        return rabbitAdmin.deleteExchange(name);
    }

    public void crearBinding(CrearBindingRequest req) {
        log.info("[RABBIT-ADMIN] Creando binding: cola '{}' <-> exchange '{}' (rk: '{}')",
                req.queue(), req.exchange(), req.routingKey());
        Binding binding = new Binding(
                req.queue(),
                Binding.DestinationType.QUEUE,
                req.exchange(),
                req.routingKey(),
                null
        );
        rabbitAdmin.declareBinding(binding);
    }

    public void eliminarBinding(CrearBindingRequest req) {
        log.info("[RABBIT-ADMIN] Eliminando binding: cola '{}' <-> exchange '{}' (rk: '{}')",
                req.queue(), req.exchange(), req.routingKey());
        Binding binding = new Binding(
                req.queue(),
                Binding.DestinationType.QUEUE,
                req.exchange(),
                req.routingKey(),
                null
        );
        rabbitAdmin.removeBinding(binding);
    }
}
