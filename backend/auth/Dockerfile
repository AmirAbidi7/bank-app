FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY auth/app.jar app.jar
EXPOSE 8084
ENTRYPOINT ["java", "-jar", "app.jar"]
