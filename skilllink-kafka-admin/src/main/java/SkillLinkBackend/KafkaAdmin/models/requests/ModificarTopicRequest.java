package SkillLinkBackend.KafkaAdmin.models.requests;

public record ModificarTopicRequest(
        Integer particiones,
        Long retencionMs,
        String politicaLimpieza,
        Integer factorReplicacion
) {}
