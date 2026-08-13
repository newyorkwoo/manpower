FROM maven:3.9-eclipse-temurin-25 AS build

WORKDIR /build

# Cache dependency resolution as its own layer.
COPY pom.xml .
RUN mvn -q -B dependency:go-offline

COPY src/ src/
# Tests need a Docker socket (Testcontainers) that isn't available at image-build time;
# they run separately via `mvn verify` in CI / local dev, not as part of this build.
RUN mvn -q -B clean package -DskipTests

FROM eclipse-temurin:25-jre-jammy

RUN groupadd --system spring && useradd --system --gid spring spring
USER spring:spring

WORKDIR /app
COPY --from=build /build/target/backend-*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
