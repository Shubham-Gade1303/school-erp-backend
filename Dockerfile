FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /app

COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S spring && adduser -S -G spring spring
COPY --from=build --chown=spring:spring /app/target/*.jar app.jar

USER spring
EXPOSE 8090

ENTRYPOINT ["java", "-jar", "/app/app.jar"]