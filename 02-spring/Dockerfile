# syntax=docker/dockerfile:1
FROM maven:3.9.13-eclipse-temurin-21-noble AS build
WORKDIR /workspace
COPY pom.xml ./
COPY src ./src
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -ntp package

FROM eclipse-temurin:21.0.13.1_2-jre-noble
COPY --from=build /workspace/target/coffee-catalog-spring.jar /opt/catalog/app.jar
USER 10001
ENTRYPOINT ["java", "-jar", "/opt/catalog/app.jar"]
