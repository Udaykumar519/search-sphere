# Stage 1: build the jar with Maven and the full JDK.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Copied before the source so dependencies are only downloaded again when pom.xml changes.
COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
# Tests run separately with "mvn test".
RUN mvn -B package -DskipTests

# Stage 2: run the jar on a smaller, Java-runtime-only image.
FROM eclipse-temurin:21-jre
WORKDIR /app

# Run as an unprivileged user instead of root.
RUN useradd --system --no-create-home appuser
USER appuser

COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
