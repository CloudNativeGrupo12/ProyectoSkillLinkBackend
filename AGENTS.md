# AGENTS.md — Contexto para Asistentes de IA

Fuente de contexto sobre reglas de arquitectura, convenciones y estado del backend **SkillLink**.
Los asistentes de IA deben leer este archivo antes de generar o modificar código.
Documentación canónica extendida: [`docs/CONTEXT.md`](docs/CONTEXT.md).

---

## Proyecto

Marketplace chileno "worker-first": conecta trabajadores independientes (técnicos, artesanos, profesionales) con clientes. Prioriza el perfil del oferente (portafolio, certificaciones, comunas de cobertura, tarifas).

Backend basado en **Arquitectura de Microservicios Desacoplados con RabbitMQ y Apache Kafka**:
1. **`skilllink-core-service/`** (puerto `8080`): Catálogo, publicaciones, personas, seguridad OAuth2/JWT y productor de eventos (RabbitMQ + Kafka).
2. **`skilllink-notification-service/`** (puerto `8081`): Consumidor asíncrono de eventos, ranking dinámico automatizado, auditoría de DLQ y receptor de las 2 Dead Letter Topics (DLT).
3. **`skilllink-rabbitmq-admin/`** (puerto `8082`): Microservicio de administración y gestión dinámica de topología RabbitMQ (colas, exchanges, bindings).
4. **`skilllink-kafka-admin/`** (puerto `8083`): Microservicio de administración y gestión dinámica de Apache Kafka (tópicos, particiones, consumer groups y cálculo de Consumer Lag).

## Stack (verificado en `pom.xml`)

- Java 21, Spring Boot **4.1.1**
- Spring Data JPA, Spring Security, Validation, WebMVC, WebFlux, RestClient, Spring AMQP (RabbitMQ), Spring Kafka (Kafka Clients), Lombok
- PostgreSQL (en contenedor Docker)
- RabbitMQ 3.13 con Management UI (`5672` AMQP, `15672` Web UI)
- Apache Kafka 3.7 / Confluent 7.5 con ZooKeeper (`2181`, `9092` Kafka Broker, `8085` Kafka UI)
- Maven Wrapper (`mvnw`) independiente en cada microservicio

## Comandos

```bash
# skilllink-core-service (8080)
cd skilllink-core-service && ./mvnw clean test && ./mvnw spring-boot:run

# skilllink-notification-service (8081)
cd skilllink-notification-service && ./mvnw clean test && ./mvnw spring-boot:run

# skilllink-rabbitmq-admin (8082)
cd skilllink-rabbitmq-admin && ./mvnw clean test && ./mvnw spring-boot:run

# skilllink-kafka-admin (8083)
cd skilllink-kafka-admin && ./mvnw clean test && ./mvnw spring-boot:run

# Levantar infraestructura completa con Docker (Postgres, RabbitMQ, Zookeeper, Kafka, Kafka UI, 4 Microservicios)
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

## Topología de Streaming Apache Kafka (2 Tópicos + 2 DLTs + Particiones)

| Tópico | Particiones | Clave (Key) | Retención | Consumer Group / Propósito |
| :--- | :---: | :--- | :---: | :--- |
| `skilllink.trabajador.eventos` | 3 | `trabajadorId` | 30 días | `group-ranking-trabajador` (Automatización de score y badges) |
| `skilllink.publicacion.interacciones` | 3 | `publicacionId` | 7 días | `group-ranking-interacciones` (Demanda) y `group-security-antibot` (Anti-Scraping) |
| `skilllink.trabajador.eventos.DLT` | 3 | — | 7 días | `group-dlt-audit` (Dead Letter Topic tras 3 reintentos) |
| `skilllink.publicacion.interacciones.DLT` | 3 | — | 7 días | `group-dlt-audit` (Dead Letter Topic tras 3 reintentos) |

## Regla de Oro (DTOs obligatorios)
NUNCA usar entidades JPA en firmas de controladores ni exponerlas al cliente o por mensajes. Los métodos y consumidores reciben y devuelven siempre DTOs o records inmutables (`records`); la conversión con la entidad JPA se hace dentro del servicio.

## Endpoints de Verificación y Demostración

### RabbitMQ (Evaluación 2)
- `GET http://localhost:8080/api/v1/test/rabbitmq/estado`: Estado de topología RabbitMQ en Core.
- `POST http://localhost:8080/api/v1/test/rabbitmq/publicacion`: Emite evento normal a `skilllink.publicaciones.queue`.
- `POST http://localhost:8080/api/v1/test/rabbitmq/disparar-error-dlq`: Emite evento forzado a fallar -> `skilllink.publicaciones.dlq`.
- `GET http://localhost:8081/api/v1/notifications/stats`: Métricas de consumo y DLQ en Notification Service.
- `GET http://localhost:8081/api/v1/notifications/dlq`: Historial de mensajes descartados a DLQ con headers `x-death`.
- `GET http://localhost:8082/api/v1/admin/rabbitmq/queues`: Listado e inspección de colas en RabbitMQ Admin.
- `http://localhost:15672`: Consola RabbitMQ Management UI (`guest` / `guest`).

### Apache Kafka (Evaluación 3)
- `GET http://localhost:8080/api/v1/test/kafka/estado`: Estado de topología Kafka en Core (tópicos, DLTs, particiones).
- `POST http://localhost:8080/api/v1/test/kafka/trabajador/evento`: Emite evento de ciclo de vida del trabajador.
- `POST http://localhost:8080/api/v1/test/kafka/publicacion/interaccion`: Emite interacción sobre publicación.
- `POST http://localhost:8080/api/v1/test/kafka/trabajador/evento?forzarError=true`: Dispara 3 reintentos y desvío a DLT.
- `GET http://localhost:8081/api/v1/notifications/ranking`: Ranking y badges actualizados automáticamente en tiempo real.
- `GET http://localhost:8081/api/v1/notifications/ranking/metricas`: Métricas globales del motor de ranking.
- `GET http://localhost:8083/api/v1/admin/kafka/topics`: Lista e inspección de tópicos y particiones en Kafka Admin.
- `GET http://localhost:8083/api/v1/admin/kafka/consumer-groups/{groupId}/lag`: Inspección y cálculo de **Consumer Lag**.
- `http://localhost:8085`: Consola Kafka UI (Monitoreo visual de Clúster, Tópicos, Mensajes y Lag).
