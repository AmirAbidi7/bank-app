FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY notification/app.jar app.jar
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "app.jar"]
