package SkillLinkBackend.SkillLink.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    // Exchanges
    public static final String TOPIC_EXCHANGE = "skilllink.events";
    public static final String DLX_EXCHANGE = "skilllink.dlx";

    // Colas de negocio (3 colas requeridas)
    public static final String QUEUE_PUBLICACIONES = "skilllink.publicaciones.queue";
    public static final String QUEUE_SUSCRIPCIONES = "skilllink.suscripciones.queue";
    public static final String QUEUE_USUARIOS = "skilllink.usuarios.queue";

    // Dead Letter Queues (3 DLQs independientes)
    public static final String DLQ_PUBLICACIONES = "skilllink.publicaciones.dlq";
    public static final String DLQ_SUSCRIPCIONES = "skilllink.suscripciones.dlq";
    public static final String DLQ_USUARIOS = "skilllink.usuarios.dlq";

    // Routing keys DLQ
    public static final String DLK_PUBLICACIONES = "dlq.skilllink.publicaciones";
    public static final String DLK_SUSCRIPCIONES = "dlq.skilllink.suscripciones";
    public static final String DLK_USUARIOS = "dlq.skilllink.usuarios";

    // Routing keys eventos principales
    public static final String RK_PUBLICACIONES_PATTERN = "publicacion.#";
    public static final String RK_SUSCRIPCIONES_PATTERN = "suscripcion.#";
    public static final String RK_USUARIOS_PATTERN = "usuario.#";

    public static final String RK_PUBLICACION_CREADA = "publicacion.creada";
    public static final String RK_PUBLICACION_ELIMINADA = "publicacion.eliminada";
    public static final String RK_SUSCRIPCION_CREADA = "suscripcion.creada";
    public static final String RK_USUARIO_REGISTRADO = "usuario.registrado";

    @Bean
    public TopicExchange topicExchange() {
        return new TopicExchange(TOPIC_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DLX_EXCHANGE, true, false);
    }

    // --- Definición de Colas de Negocio con DLQ configurada ---
    @Bean
    public Queue publicacionesQueue() {
        return QueueBuilder.durable(QUEUE_PUBLICACIONES)
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", DLK_PUBLICACIONES)
                .build();
    }

    @Bean
    public Queue suscripcionesQueue() {
        return QueueBuilder.durable(QUEUE_SUSCRIPCIONES)
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", DLK_SUSCRIPCIONES)
                .build();
    }

    @Bean
    public Queue usuariosQueue() {
        return QueueBuilder.durable(QUEUE_USUARIOS)
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", DLK_USUARIOS)
                .build();
    }

    // --- Definición de las 3 Dead Letter Queues (DLQ) ---
    @Bean
    public Queue publicacionesDlq() {
        return QueueBuilder.durable(DLQ_PUBLICACIONES).build();
    }

    @Bean
    public Queue suscripcionesDlq() {
        return QueueBuilder.durable(DLQ_SUSCRIPCIONES).build();
    }

    @Bean
    public Queue usuariosDlq() {
        return QueueBuilder.durable(DLQ_USUARIOS).build();
    }

    // --- Bindings colas de negocio <-> TopicExchange ---
    @Bean
    public Binding bindingPublicaciones(Queue publicacionesQueue, TopicExchange topicExchange) {
        return BindingBuilder.bind(publicacionesQueue).to(topicExchange).with(RK_PUBLICACIONES_PATTERN);
    }

    @Bean
    public Binding bindingSuscripciones(Queue suscripcionesQueue, TopicExchange topicExchange) {
        return BindingBuilder.bind(suscripcionesQueue).to(topicExchange).with(RK_SUSCRIPCIONES_PATTERN);
    }

    @Bean
    public Binding bindingUsuarios(Queue usuariosQueue, TopicExchange topicExchange) {
        return BindingBuilder.bind(usuariosQueue).to(topicExchange).with(RK_USUARIOS_PATTERN);
    }

    // --- Bindings DLQs <-> DirectExchange (DLX) ---
    @Bean
    public Binding bindingPublicacionesDlq(Queue publicacionesDlq, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(publicacionesDlq).to(deadLetterExchange).with(DLK_PUBLICACIONES);
    }

    @Bean
    public Binding bindingSuscripcionesDlq(Queue suscripcionesDlq, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(suscripcionesDlq).to(deadLetterExchange).with(DLK_SUSCRIPCIONES);
    }

    @Bean
    public Binding bindingUsuariosDlq(Queue usuariosDlq, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(usuariosDlq).to(deadLetterExchange).with(DLK_USUARIOS);
    }

    // --- Serialización JSON con soporte para Java Time (LocalDateTime) ---
    @Bean
    public MessageConverter jsonMessageConverter() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter jsonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter);
        return template;
    }
}
