package SkillLinkBackend.KafkaAdmin.models.dto;

import java.util.List;

public record TopicInfoDTO(
        String nombre,
        int particiones,
        int factorReplicacion,
        boolean esInterno,
        List<Integer> particionIds,
        Long retencionMs,
        String politicaLimpieza
) {}
