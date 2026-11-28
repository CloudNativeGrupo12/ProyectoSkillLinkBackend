package SkillLinkBackend.Notifications.config;

import SkillLinkBackend.Notifications.events.PublicacionCreadaEvent;
import SkillLinkBackend.Notifications.events.PublicacionEliminadaEvent;
import SkillLinkBackend.Notifications.events.SuscripcionCreadaEvent;
import SkillLinkBackend.Notifications.events.UsuarioRegistradoEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.support.converter.SimpleMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Configuration
public class RabbitMQConsumerConfig {

    public static final String TOPIC_EXCHANGE = "skilllink.events";
    public static final String DLX_EXCHANGE = "skilllink.dlx";

    public static final String QUEUE_PUBLICACIONES = "skilllink.publicaciones.queue";
    public static final String QUEUE_SUSCRIPCIONES = "skilllink.suscripciones.queue";
    public static final String QUEUE_USUARIOS = "skilllink.usuarios.queue";

    public static final String DLQ_PUBLICACIONES = "skilllink.publicaciones.dlq";
    public static final String DLQ_SUSCRIPCIONES = "skilllink.suscripciones.dlq";
    public static final String DLQ_USUARIOS = "skilllink.usuarios.dlq";

    public static final String DLK_PUBLICACIONES = "dlq.skilllink.publicaciones";
    public static final String DLK_SUSCRIPCIONES = "dlq.skilllink.suscripciones";
    public static final String DLK_USUARIOS = "dlq.skilllink.usuarios";

    @Bean
    public TopicExchange topicExchange() {
        return new TopicExchange(TOPIC_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DLX_EXCHANGE, true, false);
    }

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

    @Bean
    public Binding bindingPublicaciones(Queue publicacionesQueue, TopicExchange topicExchange) {
        return BindingBuilder.bind(publicacionesQueue).to(topicExchange).with("publicacion.#");
    }

    @Bean
    public Binding bindingSuscripciones(Queue suscripcionesQueue, TopicExchange topicExchange) {
        return BindingBuilder.bind(suscripcionesQueue).to(topicExchange).with("suscripcion.#");
    }

    @Bean
    public Binding bindingUsuarios(Queue usuariosQueue, TopicExchange topicExchange) {
        return BindingBuilder.bind(usuariosQueue).to(topicExchange).with("usuario.#");
    }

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

    @Bean
    public MessageConverter jsonMessageConverter() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        String producerPackage = "SkillLinkBackend.SkillLink.messaging.events.";
        var typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setIdClassMapping(Map.of(
                producerPackage + "PublicacionCreadaEvent", PublicacionCreadaEvent.class,
                producerPackage + "PublicacionEliminadaEvent", PublicacionEliminadaEvent.class,
                producerPackage + "SuscripcionCreadaEvent", SuscripcionCreadaEvent.class,
                producerPackage + "UsuarioRegistradoEvent", UsuarioRegistradoEvent.class
        ));
        var converter = new Jackson2JsonMessageConverter(objectMapper);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            MessageConverter jsonMessageConverter) {
        return listenerFactory(connectionFactory, jsonMessageConverter);
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitDlqListenerContainerFactory(ConnectionFactory connectionFactory) {
        return listenerFactory(connectionFactory, new SimpleMessageConverter());
    }

    private SimpleRabbitListenerContainerFactory listenerFactory(
            ConnectionFactory connectionFactory,
            MessageConverter messageConverter) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(messageConverter);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }
}
