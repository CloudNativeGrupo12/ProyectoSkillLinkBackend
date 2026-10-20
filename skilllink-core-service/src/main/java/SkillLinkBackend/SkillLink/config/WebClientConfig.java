package SkillLinkBackend.SkillLink.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Configuración de clientes WebClient y RestClient para comunicación síncrona
 * inter-microservicios (ej: consulta de estado al admin o notification-service).
 */
@Configuration
public class WebClientConfig {

    @Value("${app.services.notification-url:http://localhost:8081}")
    private String notificationServiceUrl;

    @Value("${app.services.rabbitmq-admin-url:http://localhost:8082}")
    private String rabbitAdminServiceUrl;

    @Bean
    public WebClient notificationWebClient() {
        return WebClient.builder()
                .baseUrl(notificationServiceUrl)
                .build();
    }

    @Bean
    public WebClient rabbitAdminWebClient() {
        return WebClient.builder()
                .baseUrl(rabbitAdminServiceUrl)
                .build();
    }

    @Bean
    public RestClient rabbitAdminRestClient() {
        return RestClient.builder()
                .baseUrl(rabbitAdminServiceUrl)
                .build();
    }
}
