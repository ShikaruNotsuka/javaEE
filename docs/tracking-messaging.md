# Spike de Mensajería: Comparativa para Tracking en carga.uy

Para resolver el procesamiento asincrónico del alto volumen de geolocalización y eventos de tracking enviados por los vehículos en ruta, se evaluaron tres tecnologías principales: **Jakarta Messaging (JMS / ActiveMQ Artemis)**, **Apache Kafka** y **RabbitMQ**.

## 1. Jakarta Messaging (WildFly Built-in / Artemis)
* **Ventajas:** Viene integrado nativamente en el servidor de aplicaciones WildFly que ya utilizamos en el proyecto. No requiere desplegar infraestructura adicional en contenedores separados, facilitando el desarrollo local y el despliegue del EAR.
* **Desventajas:** Menor rendimiento y escalabilidad horizontal masiva en comparación con sistemas distribuidos especializados en streaming de eventos.

## 2. Apache Kafka
* **Ventajas:** Excelente para volúmenes masivos de datos en tiempo real, persistencia basada en logs distribuidos y retención de mensajes a largo plazo.
* **Desventajas:** Introduce una complejidad operacional muy alta (requiere ZooKeeper o KRaft, gestión de brokers independientes), lo cual excede el alcance y los recursos de infraestructura del laboratorio actual.

## 3. RabbitMQ
* **Ventajas:** Muy sólido como intermediario de mensajes tradicional (AMQP), fácil de configurar en Docker y con gran versatilidad en enrutamiento.
* **Desventajas:** Al igual que Kafka, implicaría mantener un servicio de mensajería externo fuera del ciclo de vida nativo de Java EE / WildFly.

## Conclusión y Selección
Para los requerimientos del proyecto **carga.uy**, se selecciona **Jakarta Messaging (JMS)** integrado en WildFly mediante un Message-Driven Bean (MDB). Al estar acoplado de forma nativa al servidor de aplicaciones, simplifica la arquitectura monorepo, evita dependencias externas complejas y satisface de sobra los volúmenes de prueba previstos para la trazabilidad de los vehículos.
