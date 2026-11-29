# Imagen de produccion de Spring Boot. Se construye desde la RAIZ del repo (necesita db/migration):
#   docker build -f backend-spring-boot/Dockerfile .
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY backend-spring-boot/pom.xml .
RUN mvn -q -B dependency:go-offline
COPY backend-spring-boot/src ./src
RUN mvn -q -B package -DskipTests && cp target/*.jar /app.jar

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app.jar app.jar
COPY db/migration ./db/migration
ENV FLYWAY_LOCATIONS=filesystem:/app/db/migration \
    STORAGE_IMAGES_DIR=/data/images \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
