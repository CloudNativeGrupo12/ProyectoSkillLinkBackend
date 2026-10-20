package SkillLinkBackend.RabbitAdmin.models.requests;

public record CrearBindingRequest(
        String queue,
        String exchange,
        String routingKey
) {}
