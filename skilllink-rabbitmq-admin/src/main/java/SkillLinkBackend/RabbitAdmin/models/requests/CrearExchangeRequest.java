package SkillLinkBackend.RabbitAdmin.models.requests;

public record CrearExchangeRequest(
        String name,
        String type, // direct, topic, fanout, headers
        Boolean durable
) {
    public boolean esDurable() {
        return durable == null || durable;
    }
}
