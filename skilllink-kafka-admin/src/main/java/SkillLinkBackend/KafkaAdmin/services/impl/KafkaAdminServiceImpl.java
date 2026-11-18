package SkillLinkBackend.KafkaAdmin.services.impl;

import SkillLinkBackend.KafkaAdmin.models.dto.ConsumerGroupLagDTO;
import SkillLinkBackend.KafkaAdmin.models.dto.TopicInfoDTO;
import SkillLinkBackend.KafkaAdmin.models.requests.CrearTopicRequest;
import SkillLinkBackend.KafkaAdmin.services.KafkaAdminService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.ConsumerGroupListing;
import org.apache.kafka.clients.admin.ListOffsetsResult;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.TopicPartitionInfo;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class KafkaAdminServiceImpl implements KafkaAdminService {

    private final AdminClient adminClient;

    @Override
    public List<TopicInfoDTO> listarTopicos() {
        try {
            var topicNames = adminClient.listTopics().names().get(5, TimeUnit.SECONDS);
            var descriptions = adminClient.describeTopics(topicNames).allTopicNames().get(5, TimeUnit.SECONDS);

            List<TopicInfoDTO> resultado = new ArrayList<>();
            for (var entry : descriptions.entrySet()) {
                TopicDescription desc = entry.getValue();
                List<Integer> partitionIds = desc.partitions().stream()
                        .map(TopicPartitionInfo::partition)
                        .toList();
                int replicas = desc.partitions().isEmpty() ? 0 : desc.partitions().get(0).replicas().size();

                resultado.add(new TopicInfoDTO(
                        desc.name(),
                        desc.partitions().size(),
                        replicas,
                        desc.isInternal(),
                        partitionIds
                ));
            }
            return resultado;
        } catch (Exception e) {
            log.error("[KAFKA-ADMIN] Error al listar tópicos: {}", e.getMessage());
            throw new RuntimeException("Fallo al consultar tópicos de Kafka: " + e.getMessage(), e);
        }
    }

    @Override
    public TopicInfoDTO obtenerDetalleTopico(String nombre) {
        try {
            var descriptions = adminClient.describeTopics(Collections.singletonList(nombre))
                    .allTopicNames().get(5, TimeUnit.SECONDS);

            TopicDescription desc = descriptions.get(nombre);
            if (desc == null) {
                throw new RuntimeException("Tópico '" + nombre + "' no encontrado en el clúster.");
            }

            List<Integer> partitionIds = desc.partitions().stream()
                    .map(TopicPartitionInfo::partition)
                    .toList();
            int replicas = desc.partitions().isEmpty() ? 0 : desc.partitions().get(0).replicas().size();

            return new TopicInfoDTO(desc.name(), desc.partitions().size(), replicas, desc.isInternal(), partitionIds);
        } catch (Exception e) {
            log.error("[KAFKA-ADMIN] Error al obtener detalle de tópico '{}': {}", nombre, e.getMessage());
            throw new RuntimeException("Error consultando tópico " + nombre + ": " + e.getMessage(), e);
        }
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
