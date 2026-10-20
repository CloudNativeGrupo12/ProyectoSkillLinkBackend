package SkillLinkBackend.RabbitAdmin.models.requests;

public record CrearQueueRequest(
        String name,
        Boolean durable,
        String dlxExchange,
        String dlxRoutingKey,
        Integer ttlMs
) {
    public boolean esDurable() {
        return durable == null || durable;
    }
}
