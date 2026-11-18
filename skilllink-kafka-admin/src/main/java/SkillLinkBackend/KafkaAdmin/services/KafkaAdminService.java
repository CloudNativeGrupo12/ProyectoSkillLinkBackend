package SkillLinkBackend.KafkaAdmin.services;

import SkillLinkBackend.KafkaAdmin.models.dto.ConsumerGroupLagDTO;
import SkillLinkBackend.KafkaAdmin.models.dto.TopicInfoDTO;
import SkillLinkBackend.KafkaAdmin.models.requests.CrearTopicRequest;

import java.util.List;

public interface KafkaAdminService {

    List<TopicInfoDTO> listarTopicos();

    TopicInfoDTO obtenerDetalleTopico(String nombre);

    void crearTopico(CrearTopicRequest request);

    void eliminarTopico(String nombre);

    List<String> listarConsumerGroups();

    List<ConsumerGroupLagDTO> obtenerLagConsumerGroup(String groupId);
}
