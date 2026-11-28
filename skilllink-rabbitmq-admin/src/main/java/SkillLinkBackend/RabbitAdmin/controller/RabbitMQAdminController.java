package SkillLinkBackend.RabbitAdmin.controller;

import SkillLinkBackend.RabbitAdmin.models.dto.QueueInfoDto;
import SkillLinkBackend.RabbitAdmin.models.dto.RabbitNodeDto;
import SkillLinkBackend.RabbitAdmin.models.requests.CrearBindingRequest;
import SkillLinkBackend.RabbitAdmin.models.requests.CrearExchangeRequest;
import SkillLinkBackend.RabbitAdmin.models.requests.CrearQueueRequest;
import SkillLinkBackend.RabbitAdmin.services.RabbitMQAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/rabbitmq")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class RabbitMQAdminController {

    private final RabbitMQAdminService adminService;

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "service", "skilllink-rabbitmq-admin",
                "status", "UP",
                "puerto", 8082,
                "timestamp", LocalDateTime.now().toString()
        ));
    }

    @GetMapping("/queues")
    public ResponseEntity<List<QueueInfoDto>> listarColas() {
        return ResponseEntity.ok(adminService.listarColas());
    }

    @GetMapping("/nodes")
    public List<RabbitNodeDto> listarNodos() {
        return adminService.listarNodos();
    }

    @GetMapping("/queues/{name}")
    public ResponseEntity<QueueInfoDto> obtenerCola(@PathVariable String name) {
        return ResponseEntity.ok(adminService.obtenerQueueInfo(name));
    }

    @PostMapping("/queues")
    public ResponseEntity<Map<String, Object>> crearCola(@RequestBody CrearQueueRequest request) {
        QueueInfoDto dto = adminService.crearQueue(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "mensaje", "Cola declarada exitosamente",
                "cola", dto
        ));
    }

    @DeleteMapping("/queues/{name}")
    public ResponseEntity<Map<String, Object>> eliminarCola(@PathVariable String name) {
        boolean eliminada = adminService.eliminarQueue(name);
        return ResponseEntity.ok(Map.of(
                "cola", name,
                "eliminada", eliminada
        ));
    }

    @PostMapping("/queues/{name}/purge")
    public ResponseEntity<Map<String, Object>> purgarCola(@PathVariable String name) {
        int eliminados = adminService.purgarQueue(name);
        return ResponseEntity.ok(Map.of(
                "cola", name,
                "mensajesPurgados", eliminados
        ));
    }

    @PostMapping("/exchanges")
    public ResponseEntity<Map<String, Object>> crearExchange(@RequestBody CrearExchangeRequest request) {
        adminService.crearExchange(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "mensaje", "Exchange declarado exitosamente",
                "exchange", request.name(),
                "tipo", request.type() != null ? request.type() : "topic"
        ));
    }

    @DeleteMapping("/exchanges/{name}")
    public ResponseEntity<Map<String, Object>> eliminarExchange(@PathVariable String name) {
        boolean eliminado = adminService.eliminarExchange(name);
        return ResponseEntity.ok(Map.of(
                "exchange", name,
                "eliminado", eliminado
        ));
    }

    @PostMapping("/bindings")
    public ResponseEntity<Map<String, Object>> crearBinding(@RequestBody CrearBindingRequest request) {
        adminService.crearBinding(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "mensaje", "Binding creado exitosamente",
                "binding", request
        ));
    }

    @DeleteMapping("/bindings")
    public ResponseEntity<Map<String, Object>> eliminarBinding(@RequestBody CrearBindingRequest request) {
        adminService.eliminarBinding(request);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Binding eliminado exitosamente",
                "binding", request
        ));
    }
}
