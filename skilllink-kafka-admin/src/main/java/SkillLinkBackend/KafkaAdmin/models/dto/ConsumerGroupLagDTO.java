package SkillLinkBackend.KafkaAdmin.models.dto;

public record ConsumerGroupLagDTO(
        String groupId,
        String topic,
        int partition,
        long currentOffset,
        long logEndOffset,
        long lag
) {}
