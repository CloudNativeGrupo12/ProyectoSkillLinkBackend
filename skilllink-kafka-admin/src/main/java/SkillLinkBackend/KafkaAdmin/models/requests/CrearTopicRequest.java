package SkillLinkBackend.KafkaAdmin.models.requests;

public record CrearTopicRequest(
        String nombre,
        int particiones,
        short factorReplicacion
) {}
