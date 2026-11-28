package SkillLinkBackend.KafkaAdmin.controller;

import SkillLinkBackend.KafkaAdmin.models.dto.ConsumerGroupLagDTO;
import SkillLinkBackend.KafkaAdmin.models.dto.BrokerInfoDTO;
import SkillLinkBackend.KafkaAdmin.models.dto.TopicInfoDTO;
import SkillLinkBackend.KafkaAdmin.models.requests.CrearTopicRequest;
import SkillLinkBackend.KafkaAdmin.models.requests.ModificarTopicRequest;
import SkillLinkBackend.KafkaAdmin.services.KafkaAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/kafka")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class KafkaAdminController {

    private final KafkaAdminService kafkaAdminService;

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "service", "skilllink-kafka-admin",
                "status", "UP",
                "puerto", 8083,
                "timestamp", LocalDateTime.now().toString()
        ));
    }

    @GetMapping("/topics")
    public ResponseEntity<List<TopicInfoDTO>> listarTopicos() {
        return ResponseEntity.ok(kafkaAdminService.listarTopicos());
    }

    @GetMapping("/brokers")
    public List<BrokerInfoDTO> listarBrokers() {
        return kafkaAdminService.listarBrokers();
    }

    @GetMapping("/topics/{nombre}")
    public ResponseEntity<TopicInfoDTO> obtenerDetalleTopico(@PathVariable String nombre) {
        return ResponseEntity.ok(kafkaAdminService.obtenerDetalleTopico(nombre));
    }

    @PostMapping("/topics")
    public ResponseEntity<Map<String, Object>> crearTopico(@RequestBody CrearTopicRequest request) {
        kafkaAdminService.crearTopico(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "mensaje", "Tópico creado exitosamente en el clúster de Kafka",
                "nombre", request.nombre(),
                "particiones", request.particiones(),
                "replicas", request.factorReplicacion()
        ));
    }

    @DeleteMapping("/topics/{nombre}")
    public ResponseEntity<Map<String, String>> eliminarTopico(@PathVariable String nombre) {
        kafkaAdminService.eliminarTopico(nombre);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Tópico '" + nombre + "' eliminado exitosamente del clúster."
        ));
    }

    @PatchMapping("/topics/{nombre}")
    public ResponseEntity<Map<String, Object>> modificarTopico(@PathVariable String nombre,
            @RequestBody ModificarTopicRequest request) {
        boolean reasignacionSolicitada = kafkaAdminService.modificarTopico(nombre, request);
        return ResponseEntity.ok(Map.of(
                "mensaje", reasignacionSolicitada
                        ? "Cambios recibidos. Kafka está reasignando las réplicas."
                        : "Cambios aplicados al tópico.",
                "nombre", nombre,
                "reasignacionReplicasSolicitada", reasignacionSolicitada
        ));
    }

    @GetMapping("/consumer-groups")
    public ResponseEntity<List<String>> listarConsumerGroups() {
        return ResponseEntity.ok(kafkaAdminService.listarConsumerGroups());
    }

    @GetMapping("/consumer-groups/{groupId}/lag")
    public ResponseEntity<List<ConsumerGroupLagDTO>> obtenerLag(@PathVariable String groupId) {
        return ResponseEntity.ok(kafkaAdminService.obtenerLagConsumerGroup(groupId));
    }
}
