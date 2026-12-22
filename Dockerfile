# Multi-stage build. Build with: docker build -t paycore:local .
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 paycore
COPY --from=build /workspace/target/paycore-0.1.0-SNAPSHOT.jar /app/paycore.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/paycore.jar"]
