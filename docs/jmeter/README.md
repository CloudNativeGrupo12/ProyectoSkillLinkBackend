# Guía de Pruebas de Carga y Demostración en Vivo con JMeter (Evaluación 3)

Esta carpeta contiene el plan de pruebas oficial de **Apache JMeter** (`SkillLink_Kafka_Load_Test.jmx`) configurado para demostrar en vivo el comportamiento de Apache Kafka bajo condiciones reales de tráfico, avalanchas, saturación de particiones, *Consumer Lag*, detección de bots y desvío a *Dead Letter Topics* (DLT).

---

## 1. Preparación del Entorno

1. **Levantar la infraestructura completa con Docker:**
   ```bash
   docker compose up -d
   ```
2. **Verificar que todos los servicios estén arriba:**
   * **Kafka UI:** `http://localhost:8085`
   * **Core Service:** `http://localhost:8080/api/v1/test/kafka/estado`
   * **Notification Service:** `http://localhost:8081/api/v1/notifications/health`
   * **Kafka Admin Service:** `http://localhost:8083/api/v1/admin/kafka/health`

---

## 2. Los 3 Escenarios de Prueba en JMeter

El archivo `SkillLink_Kafka_Load_Test.jmx` tiene 3 grupos de hilos listos para ejecutar:

### Escenario 1: Avalancha de Interacciones (Consumer Lag y Anti-Bot)
* **Objetivo:** Simular 50 usuarios concurrentes haciendo clics y cotizaciones para saturar temporalmente las 3 particiones y demostrar:
  1. **Aumento del Consumer Lag** en Kafka UI (`http://localhost:8085` > Consumer Groups).
  2. **Activación de la alerta anti-bot** en la consola de `notification-service`:
     ```text
     🚨 [SECURITY-ALERT] Potencial bot o scraping detectado desde IP: 192.168.1.100
     🚨 [SECURITY-ALERT] Ráfaga: 50 interacciones en menos de 10 segundos.
     ```
  3. **Descenso rápido del Lag a 0** gracias a la concurrencia de 3 hilos consumiendo en paralelo.

### Escenario 2: Automatización de Ranking
* **Objetivo:** 10 hilos disparando eventos de actualización de perfil (`CERTIFICACION_AGREGADA`, `aniosExperiencia: 8`, `nivelMembresia: PREMIUM`).
* **Demostración:**
  * Consultar `http://localhost:8081/api/v1/notifications/ranking`
  * Ver cómo los trabajadores suben automáticamente a **🥇 Top Profesional SkillLink** (Score ≥ 800) en tiempo real.

### Escenario 3: Inyección de Fallos, Retry y DLT
* **Objetivo:** Disparar un evento marcado con `forzarError: true`.
* **Demostración en vivo para el profesor:**
  1. En los logs de `notification-service`, observar los **3 reintentos** del `DefaultErrorHandler` espaciados por 1 segundo:
     ```text
     WARN [KAFKA-RETRY] Intento #1/3 para topic=skilllink.trabajador.eventos...
     WARN [KAFKA-RETRY] Intento #2/3 para topic=skilllink.trabajador.eventos...
     WARN [KAFKA-RETRY] Intento #3/3 para topic=skilllink.trabajador.eventos...
     ERROR [KAFKA-DLT] FALLO DEFINITIVO tras 3 reintentos. Desviando a: skilllink.trabajador.eventos.DLT
     ```
  2. En **Kafka UI** (`http://localhost:8085`), entrar al tópico `skilllink.trabajador.eventos.DLT` y mostrar el mensaje envenenado con sus headers de error intactos.
  3. Consultar `http://localhost:8081/api/v1/notifications/dlq` para ver el registro histórico de auditoría.

---

## 3. Cómo Ejecutar el Plan de Pruebas

### Opción A: Desde la Interfaz Gráfica de JMeter (Recomendada para la defensa)
1. Abrir JMeter:
   ```bash
   jmeter
   ```
2. Menú `File` > `Open` > Seleccionar `docs/jmeter/SkillLink_Kafka_Load_Test.jmx`.
3. Hacer clic en el botón verde **Start** (Play).
4. Abrir los componentes **"Ver Árbol de Resultados"** o **"Reporte Resumen"** para ver las respuestas HTTP 200 en vivo.

### Opción B: Ejecución en modo CLI (Non-GUI)
```bash
jmeter -n -t docs/jmeter/SkillLink_Kafka_Load_Test.jmx -l docs/jmeter/resultados.jtl -e -o docs/jmeter/reporte-html
```

---

## 4. Endpoints de Verificación por API REST

| Operación | Método y URL | Resultado esperado |
|---|---|---|
| **Ver estado de tópicos en Core** | `GET http://localhost:8080/api/v1/test/kafka/estado` | Tópicos, DLTs, 3 particiones y retenciones |
| **Consultar ranking en Notification** | `GET http://localhost:8081/api/v1/notifications/ranking` | Lista ordenada con scores y badges asignados |
| **Métricas de procesamiento** | `GET http://localhost:8081/api/v1/notifications/ranking/metricas` | Total rankeados, procesados y top profesionales |
| **Historial de fallos en DLT** | `GET http://localhost:8081/api/v1/notifications/dlq` | Registro de mensajes desviados con causa de error |
| **Listar tópicos en Admin** | `GET http://localhost:8083/api/v1/admin/kafka/topics` | Lista de tópicos con particiones y réplicas |
| **Inspeccionar Consumer Lag en Admin** | `GET http://localhost:8083/api/v1/admin/kafka/consumer-groups/group-ranking-interacciones/lag` | Particiones, offset actual, log end offset y **lag** |
