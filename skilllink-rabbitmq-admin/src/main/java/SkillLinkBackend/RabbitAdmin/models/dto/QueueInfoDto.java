package SkillLinkBackend.RabbitAdmin.models.dto;

import java.util.Map;

public record QueueInfoDto(
        String name,
        Long messageCount,
        Integer consumerCount,
        Map<String, Object> arguments
) {}
