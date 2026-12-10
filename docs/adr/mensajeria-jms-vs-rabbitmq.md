# ADR 01: Selección de Sistema de Mensajería Asíncrona (JMS vs RabbitMQ)

## Estado
* **Aceptado** (2026-10-28)

## Contexto
El sistema `carga.uy` requiere procesar eventos de rastreo y telemetría de forma asíncrona y tolerante a fallos provenientes de dispositivos y nodos periféricos móviles. Necesitamos definir si utilizaremos **Jakarta Messaging (JMS)** integrado nativamente en WildFly o un broker externo como **RabbitMQ (AMQP)**.

## Decisión
Se decide utilizar **JMS (Jakarta Messaging)** mediante **Artemis** embebido en WildFly, aprovechando el MDB (`TrackingConsumerMdb`) existente en el módulo `carga-ejb`.

## Justificación
1. **Ecosistema Java EE / Jakarta EE:** WildFly incluye un broker JMS (ActiveMQ Artemis) out-of-the-box, lo que evita dependencias de infraestructura externas adicionales para el despliegue básico.
2. **Simplicidad de Transacciones:** JMS se integra de forma nativa con JTA (Java Transaction API), permitiendo transacciones distribuidas o gestión de acuses de recibo (ACK) transparentes en los Message-Driven Beans.
3. **Spike Exitoso:** Ya se cuenta con el componente funcional `TrackingConsumerMdb` validando el consumo y procesamiento concurrente de eventos de tracking.

## Alternativas Descartadas
* **RabbitMQ (AMQP):** 
  * *Motivo de descartación:* Aunque ofrece mayor flexibilidad de ruteo (exchanges complejos) y un ecosistema multiplataforma muy robusto, introduce un componente de infraestructura adicional (un contenedor o servicio externo extra) que complica la simplicidad de despliegue y empaquetado EAR requerido para la cátedra, además de requerir drivers y configuraciones de conexión adicionales fuera del contenedor de aplicaciones.
