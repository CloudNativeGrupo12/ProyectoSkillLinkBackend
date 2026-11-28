package SkillLinkBackend.RabbitAdmin.models.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RabbitNodeDto(String name, boolean running) {}
