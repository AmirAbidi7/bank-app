FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /build
COPY pom.xml .
RUN ./mvnw dependency:go-offline -DskipTests
COPY src src/
RUN ./mvnw package -DskipTests && \
    mv target/*.jar target/app.jar

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /build/target/app.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
