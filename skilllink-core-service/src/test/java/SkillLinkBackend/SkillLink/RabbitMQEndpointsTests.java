package SkillLinkBackend.SkillLink;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RabbitMQEndpointsTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    @DisplayName("Estado de RabbitMQ -> 200 con topología de 3 colas de negocio y 3 DLQs")
    void estadoTopologia() throws Exception {
        mockMvc.perform(get("/api/v1/test/rabbitmq/estado"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("UP")))
                .andExpect(jsonPath("$.exchange_principal", is("skilllink.events")))
                .andExpect(jsonPath("$.exchange_dlx", is("skilllink.dlx")))
                .andExpect(jsonPath("$.colas_negocio", hasItems(
                        "skilllink.publicaciones.queue",
                        "skilllink.suscripciones.queue",
                        "skilllink.usuarios.queue"
                )))
                .andExpect(jsonPath("$.dead_letter_queues", hasItems(
                        "skilllink.publicaciones.dlq",
                        "skilllink.suscripciones.dlq",
                        "skilllink.usuarios.dlq"
                )));
    }

    @Test
    @DisplayName("Disparar evento normal de publicación -> 200")
    void dispararPublicacion() throws Exception {
        mockMvc.perform(post("/api/v1/test/rabbitmq/publicacion")
                        .param("id", "555")
                        .param("titulo", "Pintura de Fachadas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.routingKey", is("publicacion.creada")))
                .andExpect(jsonPath("$.payload.publicacionId", is(555)));
    }

    @Test
    @DisplayName("Disparar error forzado hacia Dead Letter Queue (DLQ) -> 200")
    void dispararErrorDlq() throws Exception {
        mockMvc.perform(post("/api/v1/test/rabbitmq/disparar-error-dlq"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cola_origen", is("skilllink.publicaciones.queue")))
                .andExpect(jsonPath("$.cola_destino_dlq", is("skilllink.publicaciones.dlq")))
                .andExpect(jsonPath("$.evento.titulo", is("__FORZAR_FALLO__")));
    }

    @Test
    @DisplayName("Disparar evento de suscripción -> 200")
    void dispararSuscripcion() throws Exception {
        mockMvc.perform(post("/api/v1/test/rabbitmq/suscripcion")
                        .param("email", "eval.test@skilllink.cl"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.routingKey", is("suscripcion.creada")))
                .andExpect(jsonPath("$.payload.email", is("eval.test@skilllink.cl")));
    }

    @Test
    @DisplayName("Disparar evento de usuario registrado -> 200")
    void dispararUsuario() throws Exception {
        mockMvc.perform(post("/api/v1/test/rabbitmq/usuario")
                        .param("id", "888")
                        .param("email", "maria.lopez@skilllink.cl")
                        .param("nombre", "Maria")
                        .param("apellido", "Lopez"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.routingKey", is("usuario.registrado")))
                .andExpect(jsonPath("$.payload.personaId", is(888)));
    }
}
