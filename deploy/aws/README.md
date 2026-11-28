# deploy/aws

- `ec2-user-data.sh`: bootstrap de la instancia backend (Java 21 + servicio systemd + sincronización desde S3).
- `deploy-frontend.sh`: build de Angular y publicación en S3 (con `config.json` apuntando al API Gateway).
- `docker-compose.aws.yml` y `mensajeria-gateway.conf`: despliegue de los microservicios y los brokers para EP6 detrás del API Gateway.
- `configurar-jwt.ps1`: aplica el autorizador de Entra ID al HTTP API existente y emite evidencia de rutas, etapa y HTTP.
- `configurar-jwt-cloudshell.py`: ejecuta la configuración y las comprobaciones mediante AWS CLI en CloudShell. Guarda el resultado observado en `aws-ep6-observado.json`.
- Detalle y comandos de API Gateway/CORS: `../../docs/AWS-DESPLIEGUE.md`.

Las credenciales de AWS nunca se versionan: se usan las del laboratorio en `~/.aws/credentials`.

## Despliegue EP6 con mensajería

Usa Docker Compose 2.24.4 o posterior en una EC2 con capacidad para los cuatro servicios Java, tres brokers Kafka, tres ZooKeeper y dos nodos RabbitMQ. El stack usa la base RDS existente. En el archivo privado `/opt/skilllink/skilllink.env` define `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_ISSUER`, `JWT_AUDIENCE`, `CORS_ALLOWED_ORIGINS` con el origen HTTPS del frontend y las credenciales del broker `RABBITMQ_USERNAME` y `RABBITMQ_PASSWORD`. Conserva el `JWT_JWK_SET_URI` del tenant si ya está configurado.

En el host que ejecuta el JAR de Core con systemd, detén `skilllink-sync.timer` y `skilllink.service` antes de sustituir el servicio del puerto 8080. Desde la raíz del repo backend en la EC2, inicia el Compose.

```bash
docker compose --env-file /opt/skilllink/skilllink.env \
  -f docker-compose.yml -f deploy/aws/docker-compose.aws.yml up -d --build
```

La integración de API Gateway sigue apuntando al puerto 8080. Nginx reenvía la API del catálogo a Core y pide a Core que valide el JWT y el rol `ADMIN` para las rutas de mensajería. Los puertos de los brokers y los microservicios internos quedan en la red de Docker. Las consolas RabbitMQ y Kafka quedan disponibles por loopback en la EC2. Configura CORS de API Gateway con el origen HTTPS del frontend, los métodos `GET`, `POST`, `PATCH`, `DELETE`, `OPTIONS` y las cabeceras `Authorization` y `Content-Type`.

Publica el frontend desde `SkillLinkFrontend` con la configuración de Entra ID de la SPA en `SPA_CLIENT_ID`, `TENANT_ID` y `API_SCOPE`.

```bash
SKILLLINK_MENSAJERIA=gateway ../ProyectoSkillLinkBackend/deploy/aws/deploy-frontend.sh \
  "$WEB_BUCKET" "$API_GATEWAY_URL"
```

El menú **Microservicios** abre RabbitMQ y permite pasar al panel de Kafka. En AWS la cuenta de demostración requiere el rol `ADMIN` de SkillLink.

Para la presentación, consulta [las evidencias de EP6](../../docs/EVIDENCIA-EP6.md).
