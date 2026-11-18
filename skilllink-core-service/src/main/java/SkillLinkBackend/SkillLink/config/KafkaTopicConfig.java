package SkillLinkBackend.SkillLink.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Configuración declarativa de tópicos de Apache Kafka para SkillLink.
 * Define número de particiones, factor de replicación y políticas de retención
 * cumpliendo con los estándares de la Evaluación 3.
 */
@Configuration
public class KafkaTopicConfig {

    public static final String TOPIC_TRABAJADOR_EVENTOS = "skilllink.trabajador.eventos";
    public static final String TOPIC_TRABAJADOR_EVENTOS_DLT = "skilllink.trabajador.eventos.DLT";

    public static final String TOPIC_PUBLICACION_INTERACCIONES = "skilllink.publicacion.interacciones";
    public static final String TOPIC_PUBLICACION_INTERACCIONES_DLT = "skilllink.publicacion.interacciones.DLT";

    @Bean
    public NewTopic trabajadorEventosTopic() {
        return TopicBuilder.name(TOPIC_TRABAJADOR_EVENTOS)
                .partitions(3)
                .replicas(1)
                .config(TopicConfig.RETENTION_MS_CONFIG, "2592000000") // 30 días de retención
                .build();
    }

    @Bean
    public NewTopic trabajadorEventosDltTopic() {
        return TopicBuilder.name(TOPIC_TRABAJADOR_EVENTOS_DLT)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic publicacionInteraccionesTopic() {
        return TopicBuilder.name(TOPIC_PUBLICACION_INTERACCIONES)
                .partitions(3)
                .replicas(1)
                .config(TopicConfig.RETENTION_MS_CONFIG, "604800000") // 7 días de retención
                .build();
    }

    @Bean
    public NewTopic publicacionInteraccionesDltTopic() {
        return TopicBuilder.name(TOPIC_PUBLICACION_INTERACCIONES_DLT)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
