package SkillLinkBackend.KafkaAdmin.services;

import SkillLinkBackend.KafkaAdmin.models.dto.ConsumerGroupLagDTO;
import SkillLinkBackend.KafkaAdmin.models.dto.BrokerInfoDTO;
import SkillLinkBackend.KafkaAdmin.models.dto.TopicInfoDTO;
import SkillLinkBackend.KafkaAdmin.models.requests.CrearTopicRequest;
import SkillLinkBackend.KafkaAdmin.models.requests.ModificarTopicRequest;

import java.util.List;

public interface KafkaAdminService {

    List<TopicInfoDTO> listarTopicos();
    List<BrokerInfoDTO> listarBrokers();

    TopicInfoDTO obtenerDetalleTopico(String nombre);

    void crearTopico(CrearTopicRequest request);
    boolean modificarTopico(String nombre, ModificarTopicRequest request);

    void eliminarTopico(String nombre);

    List<String> listarConsumerGroups();

    List<ConsumerGroupLagDTO> obtenerLagConsumerGroup(String groupId);
}
