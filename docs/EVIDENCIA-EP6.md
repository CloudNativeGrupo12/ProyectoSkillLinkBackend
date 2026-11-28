# Evidencias de presentación EP6

## RabbitMQ en Docker local

Prueba realizada el 27 de noviembre de 2026 a las 10:06, hora de Los Ángeles. Ambos contenedores quedaron saludables. Ejecutado desde el segundo nodo, `rabbitmqctl cluster_status` registró `rabbit@f6016b5d7b75` y `rabbit@rabbitmq-2` en `running_nodes` y `disk_nodes`, con RabbitMQ 3.13.7 y sin particiones de red.

| Exchange | Tipo | Colas enrutadas |
| --- | --- | --- |
| `skilllink.events` | `topic` | `skilllink.publicaciones.queue`, `skilllink.suscripciones.queue`, `skilllink.usuarios.queue` |
| `skilllink.dlx` | `direct` | `skilllink.publicaciones.dlq`, `skilllink.suscripciones.dlq`, `skilllink.usuarios.dlq` |

El segundo nodo listó las seis colas clásicas durables y sus seis bindings de negocio y de fallos. El nodo original conservó su nombre y su volumen. Una instalación nueva usa `rabbit@rabbitmq` y `rabbit@rabbitmq-2` con volúmenes separados.

![RabbitMQ Management muestra dos nodos activos y seis colas](evidencias/rabbitmq-nodos.png)

| Demostración | Resultado observado |
| --- | --- |
| Publicación `EP6-Rabbit-local-20261127100614` | Core envió `publicacion.creada` a `skilllink.events` y Notification registró la publicación en su historial. |
| Suscripción y usuario de prueba | Core envió `suscripcion.creada` y `usuario.registrado`. Notification registró ambos eventos en su historial. |
| Fallo controlado de publicación | Notification rechazó el evento de `skilllink.publicaciones.queue`. La auditoría registró su llegada a `skilllink.publicaciones.dlq` con `x-death.reason=rejected` y `x-death.count=1`. |

Para mostrar los nodos y las colas durante la presentación, abre RabbitMQ Management o consulta el clúster desde el segundo contenedor. [RabbitMQ Management local](http://localhost:15672)

```powershell
docker compose ps rabbitmq rabbitmq-2
docker compose exec -T rabbitmq-2 rabbitmqctl cluster_status
docker compose exec -T rabbitmq-2 rabbitmqctl list_queues name durable type
docker compose exec -T rabbitmq-2 rabbitmqctl list_bindings source_name destination_name routing_key
```

## AWS y API Gateway

CloudShell confirmó el despliegue `lla8ql` de la etapa `$default` de `skilllink-api` el **27 de noviembre de 2026 a las 11:34:48**, hora de Los Ángeles. La región es `us-east-1`. Volví a consultar los endpoints a las **11:37:50** y las siete pruebas coincidieron. [Reporte de CloudShell](aws-ep6-observado.json)

El autorizador `skilllink-entra-jwt` (`b1xjpt`) valida los tokens de Microsoft Entra ID recibidos en el encabezado `Authorization`. Las **ocho rutas** del reporte están asociadas a ese autorizador. `POST /api/v1/auth/write-check` exige `skilllink.write` en API Gateway. Core sigue aplicando permisos de escritura, propiedad de recursos y rol `ADMIN`. [Configuración de autorizadores JWT en AWS](https://docs.aws.amazon.com/apigateway/latest/developerguide/http-api-jwt-authorizer.html)

- [Frontend publicado de SkillLink](https://brls0f6x44.execute-api.us-east-1.amazonaws.com)
- [Salud de Core por API Gateway](https://vya4gflqgj.execute-api.us-east-1.amazonaws.com/api/v1/public/health)

### Resultados observados

| Verificación | CloudShell | Revalidación HTTP |
| --- | --- | --- |
| `GET /api/v1/public/health` | 200 | 200, estado `ok` |
| `GET /api/v1/catalogo/publicaciones?limite=1` | 200 | 200, respuesta JSON |
| `GET /api/v1/auth/me` sin token | 401 | 401 |
| `GET /api/v1/auth/me` con token inválido | 401 | 401 |
| Inicio del frontend | 200 | 200, título `SkillLink — Conecta tu Talento` |
| `config.json` del frontend | 200 | 200, apunta a `skilllink-api` |
| Preflight CORS desde el frontend | 200 | 200, con el origen publicado |

Las pruebas confirman el despliegue web y el rechazo de peticiones con credenciales ausentes o inválidas. La prueba de acceso con un JWT válido y el rechazo por falta del scope de escritura quedan para la demostración autenticada con Entra ID.

En AWS, `GET /api/v1/test/rabbitmq/estado` devolvió 200 y `status=UP`. `GET /api/v1/test/kafka/estado` devolvió 401 sin token. La evidencia de la topología de los brokers corresponde a Docker local.

### Verificar los brokers en el host AWS

El [bloque para CloudShell](../deploy/aws/verificar-brokers-cloudshell.txt) identifica la instancia de Core desde la integración vigente de API Gateway. Si la instancia está en línea en Systems Manager, recoge en modo de solo lectura los contenedores, el estado del clúster RabbitMQ, los brokers Kafka y las réplicas de cada partición. Guarda la salida en `~/aws-ep6-brokers.json`. La topología en AWS sigue pendiente de esa observación. [AWS CLI y Systems Manager Run Command](https://docs.aws.amazon.com/systems-manager/latest/userguide/walkthrough-cli.html)

### Repetir la verificación desde CloudShell

En CloudShell, sube `deploy/aws/configurar-jwt-cloudshell.py` con **Acciones → Cargar archivo** y ejecuta el comando. La sesión del laboratorio autentica AWS CLI. [Guía de AWS CloudShell](https://docs.aws.amazon.com/cloudshell/latest/userguide/getting-started.html)

```bash
python3 ~/configurar-jwt-cloudshell.py --region us-east-1 --output ~/aws-ep6-observado.json
```

Si prefieres evitar la carga, abre [pegar-en-cloudshell.txt](../deploy/aws/pegar-en-cloudshell.txt), copia el bloque completo y pégalo de una vez en el prompt `$` de CloudShell. Incluye la primera línea `python3 -` y la última línea `SKILLLINK_PY`. El bloque ejecuta el mismo script directamente.

El JSON guarda las rutas y el despliegue devueltos por AWS, además de las respuestas HTTP de Core, el catálogo público, el frontend, CORS y el rechazo de peticiones sin JWT o con un token inválido. Descárgalo con **Acciones → Descargar archivo** y guárdalo como `docs/aws-ep6-observado.json`. [Descarga de archivos desde CloudShell](https://docs.aws.amazon.com/cloudshell/latest/userguide/getting-started.html)

### Ejecución con el perfil local

Con el perfil de AWS vigente, este comando aplica la configuración y guarda el resultado del plano de control y las sondas HTTP en JSON.

```powershell
pwsh -File ./deploy/aws/configurar-jwt.ps1 |
    Set-Content -Encoding utf8 ./docs/aws-ep6-observado.json
```

### Orden sugerido para la defensa

1. En API Gateway, abre **Authorization** y **Routes** para mostrar `skilllink-entra-jwt` y las ocho rutas. Destaca el scope de `write-check`.
2. Abre el frontend y muestra el 200 de Core, el catálogo y los 401 registrados. Usa el reporte JSON si necesitas mostrar los identificadores de solicitud.
3. En la pantalla **Seguridad**, inicia sesión con Entra ID para mostrar el 200 de `/api/v1/auth/me`. Con un token que solo tenga `skilllink.read`, el resultado esperado para `write-check` es 403. Mantén el token fuera de las capturas.
4. Muestra RabbitMQ Management y Kafka UI para defender la topología local. Para acreditar la topología en AWS, verifica el estado de Compose en el host y captura los nodos del clúster allí.
