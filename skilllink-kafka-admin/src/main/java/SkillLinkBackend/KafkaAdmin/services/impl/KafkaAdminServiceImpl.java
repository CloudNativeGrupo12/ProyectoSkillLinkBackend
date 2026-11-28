package SkillLinkBackend.KafkaAdmin.services.impl;

import SkillLinkBackend.KafkaAdmin.models.dto.ConsumerGroupLagDTO;
import SkillLinkBackend.KafkaAdmin.models.dto.BrokerInfoDTO;
import SkillLinkBackend.KafkaAdmin.models.dto.TopicInfoDTO;
import SkillLinkBackend.KafkaAdmin.models.requests.CrearTopicRequest;
import SkillLinkBackend.KafkaAdmin.models.requests.ModificarTopicRequest;
import SkillLinkBackend.KafkaAdmin.services.KafkaAdminService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AlterConfigOp;
import org.apache.kafka.clients.admin.AlterConfigsOptions;
import org.apache.kafka.clients.admin.Config;
import org.apache.kafka.clients.admin.ConfigEntry;
import org.apache.kafka.clients.admin.ConsumerGroupListing;
import org.apache.kafka.clients.admin.CreatePartitionsOptions;
import org.apache.kafka.clients.admin.ListOffsetsResult;
import org.apache.kafka.clients.admin.NewPartitionReassignment;
import org.apache.kafka.clients.admin.NewPartitions;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.Node;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.TopicPartitionInfo;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.config.TopicConfig;
import org.apache.kafka.common.errors.InvalidConfigurationException;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
@RequiredArgsConstructor
@Slf4j
public class KafkaAdminServiceImpl implements KafkaAdminService {

    private static final int LIMITE_ESPERA_SEGUNDOS = 5;
    private static final Set<String> POLITICAS_LIMPIEZA = Set.of("delete", "compact", "compact,delete", "delete,compact");
    private final AdminClient adminClient;

    private Collection<Node> consultarBrokers() throws InterruptedException, ExecutionException, TimeoutException {
        return adminClient.describeCluster().nodes().get(LIMITE_ESPERA_SEGUNDOS, TimeUnit.SECONDS);
    }

    @Override
    public List<BrokerInfoDTO> listarBrokers() {
        try {
            return consultarBrokers().stream()
                    .sorted(Comparator.comparingInt(Node::id))
                    .map(node -> new BrokerInfoDTO(node.id(), node.host(), node.port()))
                    .toList();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No se pudo consultar el clúster Kafka.", error);
        } catch (ExecutionException | TimeoutException error) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No se pudo consultar el clúster Kafka.", error);
        }
    }

    @Override
    public List<TopicInfoDTO> listarTopicos() {
        try {
            var topicNames = adminClient.listTopics().names().get(5, TimeUnit.SECONDS);
            var descriptions = adminClient.describeTopics(topicNames).allTopicNames().get(5, TimeUnit.SECONDS);

            return descriptions.values().stream().map(descripcion -> convertirTopico(descripcion, null)).toList();
        } catch (Exception e) {
            log.error("[KAFKA-ADMIN] Error al listar tópicos: {}", e.getMessage());
            throw new RuntimeException("Fallo al consultar tópicos de Kafka: " + e.getMessage(), e);
        }
    }

    @Override
    public TopicInfoDTO obtenerDetalleTopico(String nombre) {
        try {
            var descripcion = describirTopico(nombre);
            var recurso = new ConfigResource(ConfigResource.Type.TOPIC, nombre);
            var configuracion = adminClient.describeConfigs(List.of(recurso)).all()
                    .get(LIMITE_ESPERA_SEGUNDOS, TimeUnit.SECONDS).get(recurso);
            return convertirTopico(descripcion, configuracion);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw errorOperacion(nombre, e);
        } catch (ExecutionException | TimeoutException e) {
            throw errorOperacion(nombre, e);
        }
    }

    private TopicDescription describirTopico(String nombre) throws InterruptedException, ExecutionException, TimeoutException {
        return adminClient.describeTopics(List.of(nombre)).allTopicNames()
                .get(LIMITE_ESPERA_SEGUNDOS, TimeUnit.SECONDS).get(nombre);
    }

    private TopicInfoDTO convertirTopico(TopicDescription descripcion, Config configuracion) {
        List<Integer> particiones = descripcion.partitions().stream().map(TopicPartitionInfo::partition).toList();
        int replicas = descripcion.partitions().stream().mapToInt(particion -> particion.replicas().size()).min().orElse(0);
        var retencion = configuracion == null ? null : configuracion.get(TopicConfig.RETENTION_MS_CONFIG);
        var limpieza = configuracion == null ? null : configuracion.get(TopicConfig.CLEANUP_POLICY_CONFIG);
        return new TopicInfoDTO(descripcion.name(), particiones.size(), replicas, descripcion.isInternal(), particiones,
                retencion == null || retencion.value() == null ? null : Long.valueOf(retencion.value()),
                limpieza == null ? null : limpieza.value());
    }

    @Override
    public boolean modificarTopico(String nombre, ModificarTopicRequest request) {
        List<AlterConfigOp> cambios = cambiosConfiguracion(request);
        if (request.particiones() == null && request.factorReplicacion() == null && cambios.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica al menos un cambio para el tópico.");
        }
        try {
            var descripcion = describirTopico(nombre);
            if (descripcion.isInternal()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El tópico es interno de Kafka.");
            }
            int cantidadActual = descripcion.partitions().size();
            Integer cantidadSolicitada = request.particiones();
            if (cantidadSolicitada != null && cantidadSolicitada < cantidadActual) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kafka solo permite aumentar las particiones.");
            }

            Integer factor = request.factorReplicacion();
            List<Integer> brokers = factor == null ? List.of() : brokersParaReplicacion(factor);
            var recurso = new ConfigResource(ConfigResource.Type.TOPIC, nombre);
            if (!cambios.isEmpty()) {
                actualizarConfiguracion(recurso, cambios, true);
            }
            if (cantidadSolicitada != null && cantidadSolicitada > cantidadActual) {
                var expansion = Map.of(nombre, NewPartitions.increaseTo(cantidadSolicitada));
                adminClient.createPartitions(expansion, new CreatePartitionsOptions().validateOnly(true)).all()
                        .get(LIMITE_ESPERA_SEGUNDOS, TimeUnit.SECONDS);
                adminClient.createPartitions(expansion).all().get(LIMITE_ESPERA_SEGUNDOS, TimeUnit.SECONDS);
                if (factor != null) {
                    descripcion = esperarExpansion(nombre, cantidadSolicitada);
                }
            }
            boolean reasignacionSolicitada = factor != null && reasignarReplicas(descripcion, brokers, factor);
            if (!cambios.isEmpty()) {
                actualizarConfiguracion(recurso, cambios, false);
            }
            return reasignacionSolicitada;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw errorOperacion(nombre, e);
        } catch (ExecutionException | TimeoutException e) {
            throw errorOperacion(nombre, e);
        }
    }

    private TopicDescription esperarExpansion(String nombre, int cantidad)
            throws InterruptedException, ExecutionException, TimeoutException {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(LIMITE_ESPERA_SEGUNDOS);
        do {
            TopicDescription descripcion = describirTopico(nombre);
            if (descripcion.partitions().size() >= cantidad) {
                return descripcion;
            }
            Thread.sleep(100);
        } while (System.nanoTime() < limite);
        throw new TimeoutException("Kafka aún no refleja la ampliación de particiones.");
    }

    private List<AlterConfigOp> cambiosConfiguracion(ModificarTopicRequest request) {
        List<AlterConfigOp> cambios = new ArrayList<>();
        if (request.retencionMs() != null) {
            if (request.retencionMs() < -1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La retención debe ser -1 o un valor en milisegundos desde cero.");
            }
            cambios.add(new AlterConfigOp(new ConfigEntry(TopicConfig.RETENTION_MS_CONFIG, request.retencionMs().toString()), AlterConfigOp.OpType.SET));
        }
        if (request.politicaLimpieza() != null) {
            String politica = request.politicaLimpieza().replace(" ", "");
            if (!POLITICAS_LIMPIEZA.contains(politica)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Usa delete, compact o compact,delete como política de limpieza.");
            }
            cambios.add(new AlterConfigOp(new ConfigEntry(TopicConfig.CLEANUP_POLICY_CONFIG, politica), AlterConfigOp.OpType.SET));
        }
        return cambios;
    }

    private void actualizarConfiguracion(ConfigResource recurso, List<AlterConfigOp> cambios, boolean soloValidar)
            throws InterruptedException, ExecutionException, TimeoutException {
        adminClient.incrementalAlterConfigs(Map.of(recurso, cambios), new AlterConfigsOptions().validateOnly(soloValidar))
                .all().get(LIMITE_ESPERA_SEGUNDOS, TimeUnit.SECONDS);
    }

    private List<Integer> brokersParaReplicacion(int factor) throws InterruptedException, ExecutionException, TimeoutException {
        if (factor < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El factor de replicación debe ser al menos 1.");
        }
        var brokers = consultarBrokers()
                .stream().map(Node::id).sorted().toList();
        if (factor > brokers.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El factor de replicación supera los brokers disponibles.");
        }
        return brokers;
    }

    private boolean reasignarReplicas(TopicDescription descripcion, List<Integer> brokers, int factor)
            throws InterruptedException, ExecutionException, TimeoutException {
        Map<TopicPartition, Optional<NewPartitionReassignment>> reasignaciones = new HashMap<>();
        for (TopicPartitionInfo particion : descripcion.partitions()) {
            if (particion.replicas().size() == factor) {
                continue;
            }
            List<Integer> destino = new ArrayList<>(particion.replicas().stream()
                    .map(Node::id).filter(brokers::contains).limit(factor).toList());
            for (int i = 0; destino.size() < factor; i++) {
                int broker = brokers.get((particion.partition() + i) % brokers.size());
                if (!destino.contains(broker)) {
                    destino.add(broker);
                }
            }
            reasignaciones.put(new TopicPartition(descripcion.name(), particion.partition()),
                    Optional.of(new NewPartitionReassignment(destino)));
        }
        if (reasignaciones.isEmpty()) {
            return false;
        }
        adminClient.alterPartitionReassignments(reasignaciones).all().get(LIMITE_ESPERA_SEGUNDOS, TimeUnit.SECONDS);
        return true;
    }

    private ResponseStatusException errorOperacion(String nombre, Exception error) {
        Throwable causa = error instanceof ExecutionException ? error.getCause() : error;
        log.warn("[KAFKA-ADMIN] Operación sin confirmar para tópico '{}': {}", nombre, causa.toString());
        if (causa instanceof UnknownTopicOrPartitionException) {
            return new ResponseStatusException(HttpStatus.NOT_FOUND, "Kafka no reconoce el tópico indicado.", error);
        }
        if (causa instanceof InvalidConfigurationException) {
            return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kafka rechazó la configuración del tópico.", error);
        }
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Kafka no confirmó la operación. Consulta el estado actual del tópico antes de reintentar.", error);
    }

    @Override
    public void crearTopico(CrearTopicRequest request) {
        try {
            int particiones = request.particiones() > 0 ? request.particiones() : 3;
            short replicas = request.factorReplicacion() > 0 ? request.factorReplicacion() : 1;

            NewTopic nuevoTopico = new NewTopic(request.nombre(), particiones, replicas);
            adminClient.createTopics(Collections.singletonList(nuevoTopico)).all().get(5, TimeUnit.SECONDS);
            log.info("[KAFKA-ADMIN] Tópico '{}' creado exitosamente con {} particiones y RF={}",
                    request.nombre(), particiones, replicas);
        } catch (Exception e) {
            log.error("[KAFKA-ADMIN] Error al crear tópico '{}': {}", request.nombre(), e.getMessage());
            throw new RuntimeException("Error al crear tópico: " + e.getMessage(), e);
        }
    }

    @Override
    public void eliminarTopico(String nombre) {
        try {
            adminClient.deleteTopics(Collections.singletonList(nombre)).all().get(5, TimeUnit.SECONDS);
            log.info("[KAFKA-ADMIN] Tópico '{}' eliminado exitosamente del clúster", nombre);
        } catch (Exception e) {
            log.error("[KAFKA-ADMIN] Error al eliminar tópico '{}': {}", nombre, e.getMessage());
            throw new RuntimeException("Error al eliminar tópico: " + e.getMessage(), e);
        }
    }

    @Override
    public List<String> listarConsumerGroups() {
        try {
            return adminClient.listConsumerGroups().all().get(5, TimeUnit.SECONDS).stream()
                    .map(ConsumerGroupListing::groupId)
                    .toList();
        } catch (Exception e) {
            log.error("[KAFKA-ADMIN] Error al listar grupos de consumidores: {}", e.getMessage());
            throw new RuntimeException("Error consultando consumer groups: " + e.getMessage(), e);
        }
    }

    @Override
    public List<ConsumerGroupLagDTO> obtenerLagConsumerGroup(String groupId) {
        try {
            // 1. Obtener los offsets confirmados del grupo
            Map<TopicPartition, OffsetAndMetadata> groupOffsets =
                    adminClient.listConsumerGroupOffsets(groupId).partitionsToOffsetAndMetadata().get(5, TimeUnit.SECONDS);

            if (groupOffsets == null || groupOffsets.isEmpty()) {
                return Collections.emptyList();
            }

            // 2. Preparar consulta del último offset producido (Log End Offset) para esas particiones
            Map<TopicPartition, OffsetSpec> requestLatestOffsets = new HashMap<>();
            for (TopicPartition tp : groupOffsets.keySet()) {
                requestLatestOffsets.put(tp, OffsetSpec.latest());
            }

            Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> endOffsets =
                    adminClient.listOffsets(requestLatestOffsets).all().get(5, TimeUnit.SECONDS);

            // 3. Calcular el Lag = LogEndOffset - CurrentOffset
            List<ConsumerGroupLagDTO> lagList = new ArrayList<>();
            for (var entry : groupOffsets.entrySet()) {
                TopicPartition tp = entry.getKey();
                long currentOffset = entry.getValue() != null ? entry.getValue().offset() : 0L;
                long endOffset = endOffsets.containsKey(tp) ? endOffsets.get(tp).offset() : currentOffset;
                long lag = Math.max(0, endOffset - currentOffset);

                lagList.add(new ConsumerGroupLagDTO(
                        groupId,
                        tp.topic(),
                        tp.partition(),
                        currentOffset,
                        endOffset,
                        lag
                ));
            }
            return lagList;
        } catch (Exception e) {
            log.error("[KAFKA-ADMIN] Error al calcular Lag para el grupo '{}': {}", groupId, e.getMessage());
            throw new RuntimeException("Error calculando Consumer Lag para " + groupId + ": " + e.getMessage(), e);
        }
    }
}
