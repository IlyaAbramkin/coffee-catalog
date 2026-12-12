# syntax=docker/dockerfile:1
FROM maven:3.9.13-eclipse-temurin-21-noble AS build
WORKDIR /workspace
COPY pom.xml ./
COPY src ./src
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -ntp package

FROM maven:3.9.13-eclipse-temurin-21-noble AS glassfish
ARG GLASSFISH_VERSION=7.1.1
ARG PGJDBC_VERSION=42.7.15
WORKDIR /opt
RUN curl -fsSL --retry 3 "https://repo.maven.apache.org/maven2/org/glassfish/main/distributions/glassfish/${GLASSFISH_VERSION}/glassfish-${GLASSFISH_VERSION}.zip" -o /tmp/glassfish.zip \
    && jar xf /tmp/glassfish.zip \
    && chmod +x glassfish7/glassfish/bin/asadmin \
    && curl -fsSL --retry 3 "https://repo.maven.apache.org/maven2/org/postgresql/postgresql/${PGJDBC_VERSION}/postgresql-${PGJDBC_VERSION}.jar" -o /opt/postgresql.jar

FROM eclipse-temurin:21.0.13.1_2-jdk-noble
ENV PATH="/opt/glassfish7/glassfish/bin:${PATH}" \
    APP_CONTEXT=coffee-catalog-rest \
    AUTO_DEPLOY=true
RUN useradd --system --create-home glassfish \
    && install -d -o glassfish /opt/catalog/domains
COPY --from=glassfish /opt/glassfish7 /opt/glassfish7
COPY --from=glassfish /opt/postgresql.jar /opt/catalog/postgresql.jar
COPY --from=build /workspace/target/*.war /opt/catalog/app.war
COPY --from=glassfish-bootstrap --chmod=755 /start-catalog.sh /usr/local/bin/start-catalog
USER glassfish
ENTRYPOINT ["/usr/local/bin/start-catalog"]
