FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY transaction/app.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
