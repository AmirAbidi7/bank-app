FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY gateway/app.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
