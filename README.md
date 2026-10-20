# SkillLink — Backend Cloud Native

Plataforma de servicios y empleabilidad que conecta a trabajadores independientes y profesionales en Chile con clientes y reclutadores, priorizando la visibilidad del talento individual.

---

## Documentación Principal

- **[AGENTS.md](AGENTS.md)** — Contexto operativo para asistentes de IA: arquitectura en capas, regla de oro DTO, convenciones y estado actual.
- **[docs/CONTEXT.md](docs/CONTEXT.md)** — Documentación canónica: arquitectura, modelo de datos, reglas de negocio, flujos y roadmap.

Contenido clave disponible en la documentación:

- **Arquitectura Cloud Native:** Angular + AWS API Gateway + Spring Boot + PostgreSQL + Azure Entra ID (MSAL).
- **Modelo de Datos:** Diagramas Mermaid ER, descripción de tablas y script DDL de referencia en [docs/bd-ejemplo.sql](docs/bd-ejemplo.sql).
- **Reglas de Negocio:** Manejo de doble rol (Persona como Cliente y/o Trabajador), matriz de permisos y flujos críticos de usuario.
- **Directrices para IA:** Estructura en capas, convenciones JPA/Lombok, manejo de DTOs y validaciones.
- **Roadmap de Desarrollo:** Fases de implementación del backend.

---

## Documentación EV1 (DSY1107)

- [docs/EV1-MAPA-EVALUACION.md](docs/EV1-MAPA-EVALUACION.md) — mapa requisito → implementación y matriz de evidencia 200/401/403.
- [docs/AZURE-ENTRA-ID.md](docs/AZURE-ENTRA-ID.md) — App Registrations (API + SPA), scopes `skilllink.read/write`, App Role `ADMIN`.
- [docs/AWS-DESPLIEGUE.md](docs/AWS-DESPLIEGUE.md) — RDS + EC2 + S3 + API Gateway (CORS) y ciclo de despliegue.
- [docs/requests.http](docs/requests.http) — requests reutilizables para la evidencia.
- [docs/EVIDENCIA-E2E.md](docs/EVIDENCIA-E2E.md) — matriz observada con tokens reales de Entra ID.
- [docs/PRUEBA-EN-OTRA-MAQUINA.md](docs/PRUEBA-EN-OTRA-MAQUINA.md) — cómo clonar y probar todo en otra máquina (`run-local.sh`).

## Inicio Rápido (Microservicios)

El backend está compuesto por 3 microservicios independientes con mensajería asíncrona via RabbitMQ:

1. **`skilllink-core-service/`** (puerto `8080`): API REST central, catálogo, seguridad OAuth2 y productor de eventos.
2. **`skilllink-notification-service/`** (puerto `8081`): Consumidor de eventos y Dead Letter Queues (DLQ).
3. **`skilllink-rabbitmq-admin/`** (puerto `8082`): API de administración dinámica de topología RabbitMQ.

```bash
# Ejecutar pruebas de los 3 microservicios
cd skilllink-core-service && ./mvnw test
cd ../skilllink-notification-service && ./mvnw test
cd ../skilllink-rabbitmq-admin && ./mvnw test

# Levantar todos los servicios e infraestructura con Docker Compose
docker compose up -d
```

Consola de gestión de RabbitMQ: [http://localhost:15672](http://localhost:15672) (`guest` / `guest`).

### Tecnologías Principales

- **Java 21**
- **Spring Boot** (Spring Data JPA, Spring Security, Spring Web, Validation, WebFlux)
- **PostgreSQL** (en contenedor Docker)
- **Lombok**
- **Maven**
