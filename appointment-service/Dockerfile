FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/appointment-service-2.0.0.jar app.jar
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "app.jar"]
