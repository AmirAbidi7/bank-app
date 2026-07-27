FROM eclipse-temurin:26-jdk-jammy AS builder
WORKDIR /build
COPY auth/mvnw auth/.mvn auth/pom.xml auth/
RUN cd auth && ./mvnw dependency:go-offline -B
COPY auth/src auth/src
RUN cd auth && ./mvnw package -DskipTests -B

FROM eclipse-temurin:26-jre-jammy
WORKDIR /app
COPY --from=builder /build/auth/target/*.jar app.jar
EXPOSE 8084
ENTRYPOINT ["java", "-jar", "app.jar"]
