# AGENTS.md — Contexto para Asistentes de IA

Fuente de contexto sobre reglas de arquitectura, convenciones y estado del backend **SkillLink**.
Los asistentes de IA deben leer este archivo antes de generar o modificar código.
Documentación canónica extendida: [`docs/CONTEXT.md`](docs/CONTEXT.md).

---

## Proyecto

Marketplace chileno "worker-first": conecta trabajadores independientes (técnicos, artesanos, profesionales) con clientes. Prioriza el perfil del oferente (portafolio, certificaciones, comunas de cobertura, tarifas).

Backend basado en **Arquitectura de Microservicios Desacoplados con RabbitMQ**:
1. **`skilllink-core-service/`** (puerto `8080`): Catálogo, publicaciones, personas, seguridad OAuth2/JWT y productor de eventos.
2. **`skilllink-notification-service/`** (puerto `8081`): Consumidor asíncrono de eventos, simulador de notificaciones y receptor de las 3 Dead Letter Queues (DLQ).
3. **`skilllink-rabbitmq-admin/`** (puerto `8082`): Microservicio de administración y gestión dinámica de topología RabbitMQ (colas, exchanges, bindings).

## Stack (verificado en `pom.xml`)

- Java 21, Spring Boot **4.1.1**
- Spring Data JPA, Spring Security, Validation, WebMVC, WebFlux, RestClient, Spring AMQP (RabbitMQ), Lombok
- PostgreSQL (en contenedor Docker)
- RabbitMQ 3.13 con Management UI (`5672` AMQP, `15672` Web UI)
- Maven Wrapper (`mvnw`) independiente en cada microservicio

## Comandos

```bash
# skilllink-core-service (8080)
cd skilllink-core-service && ./mvnw clean test && ./mvnw spring-boot:run

# skilllink-notification-service (8081)
cd skilllink-notification-service && ./mvnw clean test && ./mvnw spring-boot:run

# skilllink-rabbitmq-admin (8082)
cd skilllink-rabbitmq-admin && ./mvnw clean test && ./mvnw spring-boot:run

# Levantar infraestructura completa con Docker
docker compose up -d
```

## Topología de Mensajería RabbitMQ (3 Colas + 3 DLQs)

| Recurso | Nombre | Tipo | Destino / Enrutamiento |
| :--- | :--- | :--- | :--- |
| Exchange Negocio | `skilllink.events` | `TopicExchange` | Durable |
| Exchange Fallos | `skilllink.dlx` | `DirectExchange` | Durable |
| **Cola 1 (Publicaciones)** | `skilllink.publicaciones.queue` | `Queue` | R.K: `publicacion.#` -> DLQ: `dlq.skilllink.publicaciones` |
| **Cola 2 (Suscripciones)** | `skilllink.suscripciones.queue` | `Queue` | R.K: `suscripcion.#` -> DLQ: `dlq.skilllink.suscripciones` |
| **Cola 3 (Usuarios)** | `skilllink.usuarios.queue` | `Queue` | R.K: `usuario.#` -> DLQ: `dlq.skilllink.usuarios` |
| **DLQ 1** | `skilllink.publicaciones.dlq` | `Queue` | R.K: `dlq.skilllink.publicaciones` en `skilllink.dlx` |
| **DLQ 2** | `skilllink.suscripciones.dlq` | `Queue` | R.K: `dlq.skilllink.suscripciones` en `skilllink.dlx` |
| **DLQ 3** | `skilllink.usuarios.dlq` | `Queue` | R.K: `dlq.skilllink.usuarios` en `skilllink.dlx` |

## Regla de Oro (DTOs obligatorios)
NUNCA usar entidades JPA en firmas de controladores ni exponerlas al cliente o por mensajes. Los métodos y consumidores reciben y devuelven siempre DTOs o records inmutables (`records`); la conversión con la entidad JPA se hace dentro del servicio.

## Endpoints de Verificación y Demostración

- `GET http://localhost:8080/api/v1/test/rabbitmq/estado`: Estado de topología en Core.
- `POST http://localhost:8080/api/v1/test/rabbitmq/publicacion`: Emite evento normal a `skilllink.publicaciones.queue`.
- `POST http://localhost:8080/api/v1/test/rabbitmq/disparar-error-dlq`: Emite evento forzado a fallar -> `skilllink.publicaciones.dlq`.
- `GET http://localhost:8081/api/v1/notifications/stats`: Métricas de consumo y DLQ en Notification Service.
- `GET http://localhost:8081/api/v1/notifications/dlq`: Historial de mensajes descartados a DLQ con headers `x-death`.
- `GET http://localhost:8082/api/v1/admin/rabbitmq/queues`: Listado e inspección de colas en RabbitMQ Admin.
- `http://localhost:15672`: Consola RabbitMQ Management UI (`guest` / `guest`).
