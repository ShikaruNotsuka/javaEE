# ==============================================================================
# Stage 1: Compilación de la aplicación con Maven y JDK 21
# ==============================================================================
FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

# Descargar driver JDBC de PostgreSQL 42.7.7
RUN wget -q https://repo1.maven.org/maven2/org/postgresql/postgresql/42.7.7/postgresql-42.7.7.jar -O /build/postgresql-42.7.7.jar

# Copiar descriptores de dependencias primero para cachear layers
COPY pom.xml ./
COPY carga-common/pom.xml carga-common/
COPY carga-ejb/pom.xml carga-ejb/
COPY carga-web/pom.xml carga-web/
COPY carga-ear/pom.xml carga-ear/

# Descargar dependencias para aprovechar la caché de Docker
RUN mvn dependency:go-offline -B || true

# Copiar el código fuente completo
COPY carga-common carga-common
COPY carga-ejb carga-ejb
COPY carga-web carga-web
COPY carga-ear carga-ear

# Compilar y empaquetar el EAR
RUN mvn clean package -DskipTests -B

# ==============================================================================
# Stage 2: Servidor de Aplicaciones WildFly 41 (distribución Jakarta EE 10,
# la misma que usa el grupo en desarrollo local)
# ==============================================================================

# Base Ubuntu 22.04: Elastic Cloud (Jelastic) no acepta imágenes basadas en Red Hat UBI
FROM eclipse-temurin:21-jdk-jammy

ENV WILDFLY_VERSION=41.0.0.Final \
    JBOSS_HOME=/opt/jboss/wildfly \
    LAUNCH_JBOSS_IN_BACKGROUND=true

USER root

# Usuario jboss y WildFly 41 EE10 desde el release oficial
RUN apt-get update && apt-get install -y --no-install-recommends curl ca-certificates && \
    rm -rf /var/lib/apt/lists/* && \
    groupadd -r jboss && useradd -r -g jboss -m -d /opt/jboss -s /usr/sbin/nologin jboss && \
    curl -fsSL "https://github.com/wildfly/wildfly/releases/download/${WILDFLY_VERSION}/wildfly-ee-10-${WILDFLY_VERSION}.tar.gz" \
      | tar -xz -C /opt/jboss && \
    mv "/opt/jboss/wildfly-ee-10-${WILDFLY_VERSION}" "${JBOSS_HOME}" && \
    chown -R jboss:jboss /opt/jboss

# Directorio del módulo PostgreSQL en WildFly
ENV MODULE_DIR=/opt/jboss/wildfly/modules/system/layers/base/org/postgresql/main

RUN mkdir -p ${MODULE_DIR}

# Copiar el driver JDBC de PostgreSQL y module.xml
COPY --from=builder /build/postgresql-42.7.7.jar ${MODULE_DIR}/postgresql-42.7.7.jar
COPY wildfly/module-postgresql.xml ${MODULE_DIR}/module.xml

# Habilitar perfil Full EE (incluye Jakarta Messaging / ActiveMQ Artemis para MDBs)
# y ejecutar script CLI para configurar el Datasource CargaDS
COPY wildfly/docker-configure-datasource.cli /opt/jboss/wildfly/docker-configure-datasource.cli
RUN cp /opt/jboss/wildfly/standalone/configuration/standalone-full.xml /opt/jboss/wildfly/standalone/configuration/standalone.xml && \
    /opt/jboss/wildfly/bin/jboss-cli.sh --file=/opt/jboss/wildfly/docker-configure-datasource.cli && \
    rm -rf /opt/jboss/wildfly/standalone/configuration/standalone_xml_history/current && \
    rm -f /opt/jboss/wildfly/docker-configure-datasource.cli

# Copiar el EAR compilado al directorio de despliegues
COPY --from=builder /build/carga-ear/target/carga-ear.ear /opt/jboss/wildfly/standalone/deployments/carga-ear.ear

# Asignar permisos al usuario jboss sobre todo el directorio standalone y modulos
RUN chown -R jboss:root /opt/jboss/wildfly/standalone \
                       /opt/jboss/wildfly/modules/system/layers/base/org/postgresql && \
    chmod -R ug+rwX /opt/jboss/wildfly/standalone \
                    /opt/jboss/wildfly/modules/system/layers/base/org/postgresql

USER jboss

EXPOSE 8080 9990

CMD ["/opt/jboss/wildfly/bin/standalone.sh", "-b", "0.0.0.0", "-bmanagement", "0.0.0.0"]
